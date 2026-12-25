#!/usr/bin/env python3
"""Validate TrainSammler shared data files, schemas, assets, and integrity invariants.

Zero external dependencies (Python 3.10+ standard library only).
"""

from __future__ import annotations

import argparse
import base64
import binascii
from datetime import datetime
from decimal import Decimal, InvalidOperation
import hashlib
import json
import math
from pathlib import Path
import re
import sys
from typing import Any
from urllib.parse import urlparse


FORBIDDEN_LICENSE_RE = re.compile(
    r"(?<![a-z0-9])(?:nc|nd|non[\s_-]?commercial|no[\s_-]?deriv(?:ative|atives|s)?)(?![a-z0-9])",
    re.IGNORECASE,
)
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
UUID_RE = re.compile(
    r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$",
    re.IGNORECASE,
)
RFC3339_RE = re.compile(
    r"^\d{4}-\d{2}-\d{2}[Tt]\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:[Zz]|[+-]\d{2}:\d{2})$"
)

DEFAULT_BINGO_ICON_MAP: dict[str, str] = {
    "observation": "binoculars",
    "time": "clock",
    "bistro": "cup.and.saucer",
    "tech": "gearshape",
    "passengers": "person.2",
    "announcement": "speaker.wave.2",
    "luggage": "suitcase",
    "train": "tram",
}

ALLOWED_BINGO_RARITIES = ("everyday", "common", "uncommon", "rare")
ALLOWED_SOURCE_KINDS = ("Bericht", "Anekdote")
JPEG_MAGIC = b"\xff\xd8\xff"
MIN_JPEG_BYTES = 1024
IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".heic"}
MAX_SCHEMA_ERRORS = 50
MAX_REF_DEPTH = 64


# ---------------------------------------------------------------------------
# Strict JSON helpers (distinguishing bool from int/float)
# ---------------------------------------------------------------------------


def is_strict_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def is_strict_number(value: Any) -> bool:
    if isinstance(value, bool):
        return False
    if isinstance(value, (int, float)):
        return math.isfinite(float(value))
    return False


def json_equal(a: Any, b: Any) -> bool:
    if isinstance(a, bool) or isinstance(b, bool):
        return type(a) is type(b) and a == b
    if isinstance(a, (int, float)) and isinstance(b, (int, float)):
        if not (math.isfinite(float(a)) and math.isfinite(float(b))):
            return False
        return a == b
    if type(a) is not type(b):
        return False
    if isinstance(a, list):
        return len(a) == len(b) and all(json_equal(x, y) for x, y in zip(a, b))
    if isinstance(a, dict):
        if a.keys() != b.keys():
            return False
        return all(json_equal(a[k], b[k]) for k in a)
    return a == b


def _canonical_json_key(value: Any) -> str:
    """Stable hashable representation preserving bool vs int/float distinction."""
    if value is None:
        return "null"
    if isinstance(value, bool):
        return f"bool:{value}"
    if isinstance(value, (int, float)):
        d = Decimal(str(value)).normalize()
        if d == 0:
            d = Decimal(0)
        return f"num:{d:f}"
    if isinstance(value, str):
        return f"str:{json.dumps(value, ensure_ascii=False)}"
    if isinstance(value, list):
        return "arr:[" + ",".join(_canonical_json_key(v) for v in value) + "]"
    if isinstance(value, dict):
        items = ",".join(
            f"{json.dumps(k, ensure_ascii=False)}:{_canonical_json_key(v)}"
            for k, v in sorted(value.items())
        )
        return "obj:{" + items + "}"
    return f"other:{value!r}"


def _matches_type(value: Any, expected_type: str) -> bool:
    if expected_type == "null":
        return value is None
    if expected_type == "boolean":
        return isinstance(value, bool)
    if expected_type == "integer":
        if is_strict_int(value):
            return True
        if isinstance(value, float) and math.isfinite(value) and value.is_integer():
            return True
        return False
    if expected_type == "number":
        return is_strict_number(value)
    if expected_type == "string":
        return isinstance(value, str)
    if expected_type == "array":
        return isinstance(value, list)
    if expected_type == "object":
        return isinstance(value, dict)
    return False


def _type_name(value: Any) -> str:
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "boolean"
    if isinstance(value, int):
        return "integer"
    if isinstance(value, float):
        return "number"
    if isinstance(value, str):
        return "string"
    if isinstance(value, list):
        return "array"
    if isinstance(value, dict):
        return "object"
    return type(value).__name__


def _check_format(value: str, fmt: str) -> bool:
    if fmt == "uuid":
        return bool(UUID_RE.match(value))
    if fmt == "date-time":
        if not RFC3339_RE.match(value):
            return False
        candidate = value[:-1] + "+00:00" if value.endswith(("Z", "z")) else value
        try:
            datetime.fromisoformat(candidate)
            return True
        except ValueError:
            return False
    if fmt == "uri":
        if not value or any(ch.isspace() for ch in value):
            return False
        parsed = urlparse(value)
        if not parsed.scheme:
            return False
        if parsed.scheme.lower() in ("http", "https"):
            return bool(parsed.netloc)
        return bool(parsed.netloc or parsed.path)
    return True


def _resolve_json_pointer(root: Any, ref: str) -> Any:
    if ref == "#":
        return root
    if not ref.startswith("#/"):
        raise ValueError(f"Unsupported $ref (only local '#/' pointers supported): {ref}")
    parts = ref[2:].split("/")
    current = root
    for raw_part in parts:
        part = raw_part.replace("~1", "/").replace("~0", "~")
        if isinstance(current, dict) and part in current:
            current = current[part]
        elif isinstance(current, list):
            try:
                idx = int(part)
            except ValueError as exc:
                raise ValueError(f"Invalid array index in $ref '{ref}': {part}") from exc
            if 0 <= idx < len(current):
                current = current[idx]
            else:
                raise ValueError(f"Array index out of range in $ref '{ref}': {part}")
        else:
            raise ValueError(f"Could not resolve $ref '{ref}' at segment '{part}'")
    return current


# ---------------------------------------------------------------------------
# Built-in JSON Schema Draft 2020-12 validator
# ---------------------------------------------------------------------------


def validate_against_schema(
    instance: Any,
    schema: Any,
    *,
    root_schema: Any | None = None,
    path: str = "$",
    _depth: int = 0,
) -> list[str]:
    """Validate a JSON instance against a Draft 2020-12 schema subset."""
    if root_schema is None:
        root_schema = schema
    if _depth > MAX_REF_DEPTH:
        return [f"{path}: exceeded maximum schema recursion depth ({MAX_REF_DEPTH})"]

    if isinstance(schema, bool):
        return [] if schema else [f"{path}: value is disallowed by false schema"]
    if not isinstance(schema, dict):
        return [f"{path}: invalid schema definition (expected object or bool)"]

    errors: list[str] = []

    def add_error(msg: str) -> None:
        if len(errors) < MAX_SCHEMA_ERRORS:
            errors.append(msg)

    # $ref (in Draft 2020-12 sibling keywords are also evaluated)
    if "$ref" in schema:
        ref = schema["$ref"]
        try:
            target = _resolve_json_pointer(root_schema, ref)
        except ValueError as exc:
            add_error(f"{path}: {exc}")
        else:
            for err in validate_against_schema(
                instance, target, root_schema=root_schema, path=path, _depth=_depth + 1
            ):
                add_error(err)

    # Combinators
    if "allOf" in schema and isinstance(schema["allOf"], list):
        for idx, sub in enumerate(schema["allOf"]):
            for err in validate_against_schema(
                instance, sub, root_schema=root_schema, path=path, _depth=_depth + 1
            ):
                add_error(err)

    if "anyOf" in schema and isinstance(schema["anyOf"], list):
        sub_errors: list[str] = []
        matched = False
        for idx, sub in enumerate(schema["anyOf"]):
            errs = validate_against_schema(
                instance, sub, root_schema=root_schema, path=path, _depth=_depth + 1
            )
            if not errs:
                matched = True
                break
            sub_errors.append(f"option {idx}: {errs[0]}")
        if not matched:
            detail = "; ".join(sub_errors[:4])
            add_error(f"{path}: did not match any schema in anyOf ({detail})")

    if "oneOf" in schema and isinstance(schema["oneOf"], list):
        matches = 0
        sub_errors = []
        for idx, sub in enumerate(schema["oneOf"]):
            errs = validate_against_schema(
                instance, sub, root_schema=root_schema, path=path, _depth=_depth + 1
            )
            if not errs:
                matches += 1
            else:
                sub_errors.append(f"option {idx}: {errs[0]}")
        if matches != 1:
            if matches == 0:
                detail = "; ".join(sub_errors[:4])
                add_error(f"{path}: did not match any schema in oneOf ({detail})")
            else:
                add_error(f"{path}: matched {matches} schemas in oneOf (expected exactly 1)")

    if "not" in schema:
        if not validate_against_schema(
            instance, schema["not"], root_schema=root_schema, path=path, _depth=_depth + 1
        ):
            add_error(f"{path}: value must not match 'not' schema")

    if "if" in schema:
        if_errs = validate_against_schema(
            instance, schema["if"], root_schema=root_schema, path=path, _depth=_depth + 1
        )
        branch = schema.get("then") if not if_errs else schema.get("else")
        if branch is not None:
            for err in validate_against_schema(
                instance, branch, root_schema=root_schema, path=path, _depth=_depth + 1
            ):
                add_error(err)

    # type
    if "type" in schema:
        expected = schema["type"]
        expected_list = expected if isinstance(expected, list) else [expected]
        if not any(_matches_type(instance, t) for t in expected_list):
            add_error(
                f"{path}: expected type {' | '.join(expected_list)}, got {_type_name(instance)} ({instance!r})"
            )
            # Don't spam type-dependent keyword errors when type already failed
            return errors

    # const / enum
    if "const" in schema:
        if not json_equal(instance, schema["const"]):
            add_error(f"{path}: expected const {schema['const']!r}, got {instance!r}")

    if "enum" in schema and isinstance(schema["enum"], list):
        if not any(json_equal(instance, opt) for opt in schema["enum"]):
            preview = schema["enum"][:10]
            suffix = f" ... (+{len(schema['enum']) - 10} more)" if len(schema["enum"]) > 10 else ""
            add_error(f"{path}: value {instance!r} not in enum {preview}{suffix}")

    # numeric keywords
    if is_strict_number(instance):
        if "minimum" in schema and instance < schema["minimum"]:
            add_error(f"{path}: value {instance!r} < minimum {schema['minimum']!r}")
        if "maximum" in schema and instance > schema["maximum"]:
            add_error(f"{path}: value {instance!r} > maximum {schema['maximum']!r}")
        if "exclusiveMinimum" in schema:
            ex_min = schema["exclusiveMinimum"]
            if is_strict_number(ex_min) and instance <= ex_min:
                add_error(f"{path}: value {instance!r} <= exclusiveMinimum {ex_min!r}")
        if "exclusiveMaximum" in schema:
            ex_max = schema["exclusiveMaximum"]
            if is_strict_number(ex_max) and instance >= ex_max:
                add_error(f"{path}: value {instance!r} >= exclusiveMaximum {ex_max!r}")
        if "multipleOf" in schema and is_strict_number(schema["multipleOf"]):
            step = Decimal(str(schema["multipleOf"]))
            if step > 0:
                try:
                    rem = Decimal(str(instance)) % step
                except InvalidOperation:
                    rem = Decimal(1)
                if rem != 0:
                    add_error(f"{path}: value {instance!r} is not a multipleOf {schema['multipleOf']!r}")

    # string keywords
    if isinstance(instance, str):
        if "minLength" in schema and len(instance) < schema["minLength"]:
            add_error(f"{path}: string length {len(instance)} < minLength {schema['minLength']}")
        if "maxLength" in schema and len(instance) > schema["maxLength"]:
            add_error(f"{path}: string length {len(instance)} > maxLength {schema['maxLength']}")
        if "pattern" in schema:
            if not re.search(schema["pattern"], instance):
                add_error(f"{path}: string {instance!r} does not match pattern {schema['pattern']!r}")
        if "format" in schema:
            fmt = schema["format"]
            if not _check_format(instance, fmt):
                add_error(f"{path}: string {instance!r} is not a valid '{fmt}'")

    # array keywords
    if isinstance(instance, list):
        if "minItems" in schema and len(instance) < schema["minItems"]:
            add_error(f"{path}: array length {len(instance)} < minItems {schema['minItems']}")
        if "maxItems" in schema and len(instance) > schema["maxItems"]:
            add_error(f"{path}: array length {len(instance)} > maxItems {schema['maxItems']}")
        if schema.get("uniqueItems") is True:
            seen: set[str] = set()
            for idx, item in enumerate(instance):
                key = _canonical_json_key(item)
                if key in seen:
                    add_error(f"{path}[{idx}]: duplicate item {item!r} (uniqueItems=true)")
                else:
                    seen.add(key)

        prefix_items = schema.get("prefixItems")
        prefix_len = 0
        if isinstance(prefix_items, list):
            prefix_len = len(prefix_items)
            for idx, sub in enumerate(prefix_items):
                if idx < len(instance):
                    for err in validate_against_schema(
                        instance[idx],
                        sub,
                        root_schema=root_schema,
                        path=f"{path}[{idx}]",
                        _depth=_depth + 1,
                    ):
                        add_error(err)

        if "items" in schema:
            items_schema = schema["items"]
            if isinstance(items_schema, (dict, bool)):
                for idx in range(prefix_len, len(instance)):
                    for err in validate_against_schema(
                        instance[idx],
                        items_schema,
                        root_schema=root_schema,
                        path=f"{path}[{idx}]",
                        _depth=_depth + 1,
                    ):
                        add_error(err)
            elif isinstance(items_schema, list):
                for idx, sub in enumerate(items_schema):
                    if idx < len(instance):
                        for err in validate_against_schema(
                            instance[idx],
                            sub,
                            root_schema=root_schema,
                            path=f"{path}[{idx}]",
                            _depth=_depth + 1,
                        ):
                            add_error(err)

    # object keywords
    if isinstance(instance, dict):
        if "minProperties" in schema and len(instance) < schema["minProperties"]:
            add_error(f"{path}: object has {len(instance)} properties < minProperties {schema['minProperties']}")
        if "maxProperties" in schema and len(instance) > schema["maxProperties"]:
            add_error(f"{path}: object has {len(instance)} properties > maxProperties {schema['maxProperties']}")

        for req_key in schema.get("required", []):
            if req_key not in instance:
                add_error(f"{path}: missing required property '{req_key}'")

        prop_names_schema = schema.get("propertyNames")
        if prop_names_schema is not None:
            for key in instance:
                for err in validate_against_schema(
                    key,
                    prop_names_schema,
                    root_schema=root_schema,
                    path=f"{path}.<key:{key}>",
                    _depth=_depth + 1,
                ):
                    add_error(err)

        properties = schema.get("properties", {})
        pattern_properties = schema.get("patternProperties", {})
        additional_properties = schema.get("additionalProperties", True)

        for key, val in instance.items():
            matched_prop = False
            key_path = f"{path}.{key}"
            if isinstance(properties, dict) and key in properties:
                matched_prop = True
                for err in validate_against_schema(
                    val, properties[key], root_schema=root_schema, path=key_path, _depth=_depth + 1
                ):
                    add_error(err)
            if isinstance(pattern_properties, dict):
                for pat, sub in pattern_properties.items():
                    if re.search(pat, key):
                        matched_prop = True
                        for err in validate_against_schema(
                            val, sub, root_schema=root_schema, path=key_path, _depth=_depth + 1
                        ):
                            add_error(err)
            if not matched_prop:
                if additional_properties is False:
                    add_error(f"{path}: unexpected additional property '{key}'")
                elif isinstance(additional_properties, dict):
                    for err in validate_against_schema(
                        val,
                        additional_properties,
                        root_schema=root_schema,
                        path=key_path,
                        _depth=_depth + 1,
                    ):
                        add_error(err)

    return errors


# ---------------------------------------------------------------------------
# Schema introspection helpers
# ---------------------------------------------------------------------------


def find_sf_symbol_maps(node: Any) -> list[dict[str, str]]:
    """Collect all 'x-sf-symbol-map' objects within a schema document."""
    found: list[dict[str, str]] = []
    if isinstance(node, dict):
        if isinstance(node.get("x-sf-symbol-map"), dict):
            mapping = {
                str(k): str(v) for k, v in node["x-sf-symbol-map"].items()
            }
            found.append(mapping)
        for v in node.values():
            found.extend(find_sf_symbol_maps(v))
    elif isinstance(node, list):
        for item in node:
            found.extend(find_sf_symbol_maps(item))
    return found


def find_icon_key_enums(node: Any) -> set[str]:
    """Collect all enum values attached to properties named 'iconKey'."""
    keys: set[str] = set()
    if isinstance(node, dict):
        icon_prop = node.get("iconKey")
        if isinstance(icon_prop, dict) and isinstance(icon_prop.get("enum"), list):
            for item in icon_prop["enum"]:
                if isinstance(item, str):
                    keys.add(item)
        for v in node.values():
            keys.update(find_icon_key_enums(v))
    elif isinstance(node, list):
        for item in node:
            keys.update(find_icon_key_enums(item))
    return keys


def load_json_file(path: Path, errors: list[str]) -> Any | None:
    if not path.is_file():
        errors.append(f"Missing required file: {path}")
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as exc:
        errors.append(f"Invalid JSON in {path}: {exc}")
        return None


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def check_forbidden_license(text: str) -> str | None:
    match = FORBIDDEN_LICENSE_RE.search(text)
    return match.group(0) if match else None


def check_focal_point(fp: Any, label: str, errors: list[str]) -> None:
    if not isinstance(fp, dict):
        errors.append(f"{label}: focalPoint must be an object with numeric x and y")
        return
    for axis in ("x", "y"):
        val = fp.get(axis)
        if not is_strict_number(val):
            errors.append(f"{label}: focalPoint.{axis} must be a finite number, got {val!r}")
        elif val < 0.0 or val > 1.0:
            errors.append(f"{label}: focalPoint.{axis}={val!r} out of range [0.0, 1.0]")


def check_https_url(url: Any, label: str, errors: list[str]) -> None:
    if not isinstance(url, str) or not url.strip():
        errors.append(f"{label}: expected non-empty https:// URL")
        return
    if any(ch.isspace() for ch in url):
        errors.append(f"{label}: URL contains whitespace: {url!r}")
        return
    parsed = urlparse(url)
    if parsed.scheme.lower() != "https" or not parsed.netloc:
        errors.append(f"{label}: URL must use https:// with valid host, got {url!r}")


# ---------------------------------------------------------------------------
# Semantic validation routines
# ---------------------------------------------------------------------------


def validate_schema_version(doc: Any, label: str, errors: list[str]) -> None:
    if not isinstance(doc, dict):
        return
    ver = doc.get("schemaVersion")
    if not is_strict_int(ver) or ver != 1:
        errors.append(f"{label}: expected schemaVersion == 1, got {ver!r}")


def validate_photos(
    photos_doc: dict[str, Any],
    photo_schema: dict[str, Any] | None,
    assets_dir: Path,
    errors: list[str],
) -> tuple[set[str], set[str]]:
    valid_asset_names: set[str] = set()
    legacy_asset_names: set[str] = set()
    validate_schema_version(photos_doc, "catalog/photos.json", errors)

    if photo_schema is not None:
        for err in validate_against_schema(photos_doc, photo_schema, path="photos.json"):
            errors.append(f"schema(photo): {err}")

    default_fp = photos_doc.get("defaultFocalPoint")
    check_focal_point(default_fp, "photos.json defaultFocalPoint", errors)

    allowed_licenses = photos_doc.get("allowedLicenses")
    if not isinstance(allowed_licenses, dict) or not allowed_licenses:
        errors.append("photos.json: allowedLicenses must be a non-empty object")
        allowed_licenses = {}
    else:
        for lic_name, lic_url in allowed_licenses.items():
            if not isinstance(lic_name, str) or not lic_name.strip():
                errors.append(f"photos.json: allowedLicenses has empty key {lic_name!r}")
            else:
                bad = check_forbidden_license(lic_name)
                if bad:
                    errors.append(
                        f"photos.json: allowedLicenses key {lic_name!r} contains forbidden license token {bad!r}"
                    )
            if not isinstance(lic_url, str) or not _check_format(lic_url, "uri"):
                errors.append(
                    f"photos.json: allowedLicenses[{lic_name!r}] has invalid URI {lic_url!r}"
                )
            else:
                bad_url = check_forbidden_license(lic_url)
                if bad_url:
                    errors.append(
                        f"photos.json: allowedLicenses[{lic_name!r}] URL {lic_url!r} contains forbidden license token {bad_url!r}"
                    )

    photos = photos_doc.get("photos")
    if not isinstance(photos, list) or len(photos) < 1:
        errors.append("photos.json: 'photos' must be a non-empty array")
        return valid_asset_names, legacy_asset_names

    seen_assets: set[str] = set()
    seen_filenames: set[str] = set()
    referenced_filenames: set[str] = set()

    for idx, photo in enumerate(photos):
        label = f"photos.json photos[{idx}]"
        if not isinstance(photo, dict):
            errors.append(f"{label}: expected object")
            continue

        asset_name = photo.get("assetName")
        if not isinstance(asset_name, str) or not asset_name.strip():
            errors.append(f"{label}: missing/empty assetName")
            continue
        label = f"photos.json photo '{asset_name}'"

        if asset_name in seen_assets:
            errors.append(f"{label}: duplicate assetName '{asset_name}'")
        seen_assets.add(asset_name)
        valid_asset_names.add(asset_name)
        if photo.get("isLegacyAsset") is True:
            legacy_asset_names.add(asset_name)

        filename = photo.get("filename")
        if not isinstance(filename, str) or not filename.strip():
            errors.append(f"{label}: missing/empty filename")
            filename = ""
        else:
            if "/" in filename or "\\" in filename or ".." in filename or Path(filename).name != filename:
                errors.append(f"{label}: unsafe filename '{filename}'")
            if filename in seen_filenames:
                errors.append(f"{label}: duplicate filename '{filename}'")
            seen_filenames.add(filename)
            referenced_filenames.add(filename)

            img_path = assets_dir / filename
            if not img_path.is_file():
                errors.append(f"{label}: image file not found at {img_path}")
            else:
                data = img_path.read_bytes()
                if len(data) < MIN_JPEG_BYTES:
                    errors.append(
                        f"{label}: image file too small ({len(data)} bytes < {MIN_JPEG_BYTES})"
                    )
                if not data.startswith(JPEG_MAGIC):
                    errors.append(
                        f"{label}: invalid JPEG magic header (expected FF D8 FF, got {data[:3].hex().upper()})"
                    )
                expected_sha = photo.get("sha256")
                actual_sha = hashlib.sha256(data).hexdigest()
                if not isinstance(expected_sha, str) or not SHA256_RE.match(expected_sha):
                    errors.append(f"{label}: invalid sha256 value {expected_sha!r}")
                elif actual_sha != expected_sha:
                    errors.append(
                        f"{label}: SHA-256 mismatch (expected {expected_sha}, got {actual_sha})"
                    )

        # Complete non-empty metadata
        for field in (
            "label",
            "characteristicDescription",
            "photographer",
            "license",
            "licenseUrl",
            "commonsUrl",
        ):
            val = photo.get(field)
            if not isinstance(val, str) or not val.strip():
                errors.append(f"{label}: missing or empty metadata field '{field}'")

        # License checks
        lic = photo.get("license")
        lic_url = photo.get("licenseUrl")
        if isinstance(lic, str) and lic.strip():
            bad_lic = check_forbidden_license(lic)
            if bad_lic:
                errors.append(
                    f"{label}: forbidden NC/ND license token {bad_lic!r} in license {lic!r}"
                )
            if allowed_licenses:
                if lic not in allowed_licenses:
                    errors.append(
                        f"{label}: license {lic!r} is not listed in allowedLicenses"
                    )
                elif isinstance(lic_url, str) and allowed_licenses[lic] != lic_url:
                    errors.append(
                        f"{label}: licenseUrl {lic_url!r} does not match allowedLicenses[{lic!r}] ({allowed_licenses[lic]!r})"
                    )
        if isinstance(lic_url, str) and lic_url.strip():
            bad_url = check_forbidden_license(lic_url)
            if bad_url:
                errors.append(
                    f"{label}: forbidden NC/ND license token {bad_url!r} in licenseUrl {lic_url!r}"
                )
            if not _check_format(lic_url, "uri"):
                errors.append(f"{label}: invalid licenseUrl URI {lic_url!r}")

        commons_url = photo.get("commonsUrl")
        if isinstance(commons_url, str) and commons_url.strip():
            if not _check_format(commons_url, "uri"):
                errors.append(f"{label}: invalid commonsUrl URI {commons_url!r}")

        # focalPoint
        check_focal_point(photo.get("focalPoint"), label, errors)

    # Check for unreferenced image files in shared/assets/trains/
    if assets_dir.is_dir():
        for entry in sorted(assets_dir.iterdir()):
            if not entry.is_file() or entry.name.startswith("."):
                continue
            if entry.suffix.lower() in IMAGE_EXTENSIONS and entry.name not in referenced_filenames:
                errors.append(
                    f"shared/assets/trains/{entry.name}: unreferenced image file not listed in photos.json"
                )

    return valid_asset_names, legacy_asset_names


def validate_trains(
    trains_doc: dict[str, Any],
    train_schema: dict[str, Any] | None,
    valid_asset_names: set[str],
    errors: list[str],
    legacy_asset_names: set[str] | None = None,
) -> set[str]:
    active_catalog_ids: set[str] = set()
    legacy_assets = legacy_asset_names or set()
    validate_schema_version(trains_doc, "catalog/trains.json", errors)

    if train_schema is not None:
        for err in validate_against_schema(trains_doc, train_schema, path="trains.json"):
            errors.append(f"schema(train): {err}")

    allowed_icon_keys: set[str] = set()
    if train_schema is not None:
        for mapping in find_sf_symbol_maps(train_schema):
            allowed_icon_keys.update(mapping.keys())
        allowed_icon_keys.update(find_icon_key_enums(train_schema))

    legacy_id = trains_doc.get("legacy423430CatalogID")
    if not isinstance(legacy_id, str) or not legacy_id.strip():
        errors.append("trains.json: missing/empty legacy423430CatalogID")
        legacy_id = "legacy_s_bahn_423_430"

    def check_spotter_icons(features: Any, owner_label: str) -> None:
        if not isinstance(features, list):
            return
        for f_idx, feat in enumerate(features):
            if not isinstance(feat, dict):
                continue
            icon_key = feat.get("iconKey")
            if not isinstance(icon_key, str) or not icon_key.strip():
                errors.append(f"{owner_label} spotterFeatures[{f_idx}]: missing/empty iconKey")
            elif allowed_icon_keys and icon_key not in allowed_icon_keys:
                errors.append(
                    f"{owner_label} spotterFeatures[{f_idx}]: unknown iconKey {icon_key!r} (not in train.schema.json canonical set)"
                )

    def check_assets(asset_name: Any, gallery: Any, owner_label: str, *, allow_legacy: bool = False) -> None:
        if not isinstance(asset_name, str) or not asset_name.strip():
            errors.append(f"{owner_label}: missing/empty assetName")
        elif valid_asset_names and asset_name not in valid_asset_names:
            errors.append(f"{owner_label}: assetName {asset_name!r} not found in photos.json")
        elif not allow_legacy and asset_name in legacy_assets:
            errors.append(
                f"{owner_label}: assetName {asset_name!r} is marked isLegacyAsset=true and must not be used by active trains"
            )
        if isinstance(gallery, list):
            for g_idx, g_name in enumerate(gallery):
                if not isinstance(g_name, str) or not g_name.strip():
                    errors.append(f"{owner_label}: galleryAssetNames[{g_idx}] must be non-empty string")
                elif valid_asset_names and g_name not in valid_asset_names:
                    errors.append(
                        f"{owner_label}: galleryAssetNames[{g_idx}] {g_name!r} not found in photos.json"
                    )
                elif not allow_legacy and g_name in legacy_assets:
                    errors.append(
                        f"{owner_label}: galleryAssetNames[{g_idx}] {g_name!r} is marked isLegacyAsset=true and must not be used by active trains"
                    )

    # Check legacyPlaceholder
    placeholder = trains_doc.get("legacyPlaceholder")
    if isinstance(placeholder, dict):
        p_id = placeholder.get("id")
        if p_id != legacy_id:
            errors.append(
                f"trains.json legacyPlaceholder.id ({p_id!r}) != legacy423430CatalogID ({legacy_id!r})"
            )
        check_assets(
            placeholder.get("assetName"),
            placeholder.get("galleryAssetNames"),
            "trains.json legacyPlaceholder",
            allow_legacy=True,
        )
        check_spotter_icons(placeholder.get("spotterFeatures"), "trains.json legacyPlaceholder")
    else:
        errors.append("trains.json: missing legacyPlaceholder object")

    # Check active trains (flexible count: >= 1, no upper cap!)
    trains = trains_doc.get("trains")
    if not isinstance(trains, list) or len(trains) < 1:
        errors.append("trains.json: 'trains' must be a non-empty array")
        return active_catalog_ids

    seen_ids: set[str] = set()
    for idx, train in enumerate(trains):
        label = f"trains.json trains[{idx}]"
        if not isinstance(train, dict):
            errors.append(f"{label}: expected object")
            continue

        cid = train.get("catalogID")
        if not isinstance(cid, str) or not cid.strip():
            errors.append(f"{label}: missing/empty catalogID")
            continue
        label = f"trains.json train '{cid}'"

        if cid == legacy_id or cid == "legacy_s_bahn_423_430":
            errors.append(f"{label}: legacy placeholder ID must NEVER appear in active trains")
        if cid in seen_ids:
            errors.append(f"{label}: duplicate catalogID '{cid}'")
        seen_ids.add(cid)
        active_catalog_ids.add(cid)

        check_assets(train.get("assetName"), train.get("galleryAssetNames"), label)
        check_spotter_icons(train.get("spotterFeatures"), label)

    # Check legacySeriesCodeToCatalogID
    legacy_map = trains_doc.get("legacySeriesCodeToCatalogID")
    if not isinstance(legacy_map, dict):
        errors.append("trains.json: legacySeriesCodeToCatalogID must be an object")
    else:
        for series_code, target_cid in legacy_map.items():
            if not isinstance(target_cid, str) or target_cid not in active_catalog_ids:
                errors.append(
                    f"trains.json legacySeriesCodeToCatalogID[{series_code!r}] points to unknown/inactive catalogID {target_cid!r}"
                )

    return active_catalog_ids


def validate_bingo(
    bingo_doc: dict[str, Any],
    bingo_schema: dict[str, Any] | None,
    errors: list[str],
) -> tuple[dict[str, int], set[str]]:
    rarity_counts: dict[str, int] = {r: 0 for r in ALLOWED_BINGO_RARITIES}
    categories: set[str] = set()

    validate_schema_version(bingo_doc, "bingo/incidents.json", errors)

    if bingo_schema is not None:
        for err in validate_against_schema(bingo_doc, bingo_schema, path="incidents.json"):
            errors.append(f"schema(bingo): {err}")

    if bingo_doc.get("eligibleTrainScope") != "ICE_IC_ONLY":
        errors.append(
            f"incidents.json: eligibleTrainScope must be 'ICE_IC_ONLY', got {bingo_doc.get('eligibleTrainScope')!r}"
        )

    canonical_icon_map = dict(DEFAULT_BINGO_ICON_MAP)
    if bingo_schema is not None:
        schema_maps = find_sf_symbol_maps(bingo_schema)
        if schema_maps:
            canonical_icon_map = schema_maps[0]
    canonical_rev_map = {v: k for k, v in canonical_icon_map.items()}

    incidents = bingo_doc.get("incidents")
    if not isinstance(incidents, list) or len(incidents) < 1:
        errors.append("incidents.json: 'incidents' must be a non-empty array")
        return rarity_counts, categories

    seen_ids: set[str] = set()
    seen_texts: set[str] = set()
    observed_fwd: dict[str, str] = {}
    observed_rev: dict[str, str] = {}

    for idx, item in enumerate(incidents):
        label = f"incidents.json incidents[{idx}]"
        if not isinstance(item, dict):
            errors.append(f"{label}: expected object")
            continue

        item_id = item.get("id")
        if not isinstance(item_id, str) or not item_id.strip():
            errors.append(f"{label}: missing/empty id")
        else:
            label = f"incidents.json incident '{item_id}'"
            if item_id in seen_ids:
                errors.append(f"{label}: duplicate bingo id '{item_id}'")
            seen_ids.add(item_id)

        text = item.get("text")
        if not isinstance(text, str) or not text.strip():
            errors.append(f"{label}: missing/empty text")
        else:
            if text in seen_texts:
                errors.append(f"{label}: duplicate bingo text {text!r}")
            seen_texts.add(text)

        rule = item.get("rule")
        if not isinstance(rule, str) or not rule.strip():
            errors.append(f"{label}: missing/empty rule")

        category = item.get("category")
        if not isinstance(category, str) or not category.strip():
            errors.append(f"{label}: missing/empty category")
        else:
            categories.add(category)

        rarity = item.get("rarity")
        if rarity not in ALLOWED_BINGO_RARITIES:
            errors.append(
                f"{label}: invalid rarity {rarity!r} (expected one of {ALLOWED_BINGO_RARITIES})"
            )
        else:
            rarity_counts[rarity] += 1

        icon_key = item.get("iconKey")
        legacy_sf = item.get("legacySfSymbol")
        if not isinstance(icon_key, str) or icon_key not in canonical_icon_map:
            errors.append(
                f"{label}: unknown iconKey {icon_key!r} (expected one of {sorted(canonical_icon_map)})"
            )
        if not isinstance(legacy_sf, str) or legacy_sf not in canonical_rev_map:
            errors.append(
                f"{label}: unknown legacySfSymbol {legacy_sf!r} (expected one of {sorted(canonical_rev_map)})"
            )
        if isinstance(icon_key, str) and isinstance(legacy_sf, str):
            expected_sf = canonical_icon_map.get(icon_key)
            if expected_sf is not None and legacy_sf != expected_sf:
                errors.append(
                    f"{label}: iconKey {icon_key!r} does not match legacySfSymbol {legacy_sf!r} (expected {expected_sf!r})"
                )
            if icon_key in observed_fwd and observed_fwd[icon_key] != legacy_sf:
                errors.append(f"{label}: non-bijective iconKey mapping for {icon_key!r}")
            if legacy_sf in observed_rev and observed_rev[legacy_sf] != icon_key:
                errors.append(f"{label}: non-bijective legacySfSymbol mapping for {legacy_sf!r}")
            observed_fwd[icon_key] = legacy_sf
            observed_rev[legacy_sf] = icon_key

        source = item.get("source")
        if rarity == "rare":
            if not isinstance(source, dict):
                errors.append(f"{label}: rare incident must include a 'source' object")
            else:
                if source.get("kind") not in ALLOWED_SOURCE_KINDS:
                    errors.append(
                        f"{label}: rare source.kind must be in {ALLOWED_SOURCE_KINDS}, got {source.get('kind')!r}"
                    )
                check_https_url(source.get("url"), f"{label} source.url", errors)
        elif source is not None:
            if not isinstance(source, dict):
                errors.append(f"{label}: source must be an object when present")
            else:
                if source.get("kind") not in ALLOWED_SOURCE_KINDS:
                    errors.append(
                        f"{label}: source.kind must be in {ALLOWED_SOURCE_KINDS}, got {source.get('kind')!r}"
                    )
                check_https_url(source.get("url"), f"{label} source.url", errors)

    if len(categories) < 1:
        errors.append("incidents.json: must contain at least 1 category")

    return rarity_counts, categories


def validate_gamification(
    gam_doc: dict[str, Any],
    gam_schema: dict[str, Any] | None,
    rarity_counts: dict[str, int],
    categories: set[str],
    errors: list[str],
) -> None:
    validate_schema_version(gam_doc, "rules/gamification.json", errors)

    if gam_schema is not None:
        for err in validate_against_schema(gam_doc, gam_schema, path="gamification.json"):
            errors.append(f"schema(gamification): {err}")

    allowed_icon_keys: set[str] = set()
    if gam_schema is not None:
        for mapping in find_sf_symbol_maps(gam_schema):
            allowed_icon_keys.update(mapping.keys())
        allowed_icon_keys.update(find_icon_key_enums(gam_schema))

    # Ranks
    progression = gam_doc.get("progression")
    if isinstance(progression, dict):
        ranks = progression.get("ranks")
        if isinstance(ranks, list):
            seen_ranks: set[str] = set()
            prev_score = -1
            for idx, rank in enumerate(ranks):
                if not isinstance(rank, dict):
                    continue
                rid = rank.get("id")
                if isinstance(rid, str):
                    if rid in seen_ranks:
                        errors.append(f"gamification.json ranks[{idx}]: duplicate rank id '{rid}'")
                    seen_ranks.add(rid)
                score = rank.get("minScore")
                if is_strict_int(score):
                    if score < prev_score:
                        errors.append(
                            f"gamification.json ranks[{idx}] ({rid!r}): minScore {score} is not sorted ascending"
                        )
                    prev_score = score
                ik = rank.get("iconKey")
                if allowed_icon_keys and isinstance(ik, str) and ik not in allowed_icon_keys:
                    errors.append(
                        f"gamification.json ranks[{idx}] ({rid!r}): unknown iconKey {ik!r}"
                    )

    # Achievements
    achievements = gam_doc.get("achievements")
    if isinstance(achievements, list):
        seen_ach: set[str] = set()
        for idx, ach in enumerate(achievements):
            if not isinstance(ach, dict):
                continue
            aid = ach.get("id")
            if isinstance(aid, str):
                if aid in seen_ach:
                    errors.append(
                        f"gamification.json achievements[{idx}]: duplicate achievement id '{aid}'"
                    )
                seen_ach.add(aid)
            ik = ach.get("iconKey")
            if allowed_icon_keys and isinstance(ik, str) and ik not in allowed_icon_keys:
                errors.append(
                    f"gamification.json achievements[{idx}] ({aid!r}): unknown iconKey {ik!r}"
                )

    # Bingo rules & quota sums
    bingo = gam_doc.get("bingo")
    if isinstance(bingo, dict):
        if bingo.get("eligibleTrainScope") != "ICE_IC_ONLY":
            errors.append(
                f"gamification.json bingo.eligibleTrainScope must be 'ICE_IC_ONLY', got {bingo.get('eligibleTrainScope')!r}"
            )
        joker_map = bingo.get("jokerPositionByGridSize", {})
        if not isinstance(joker_map, dict):
            joker_map = {}
        quotas = bingo.get("quotas")
        if isinstance(quotas, dict):
            for size_str, modes in quotas.items():
                try:
                    size = int(size_str)
                except ValueError:
                    errors.append(f"gamification.json bingo.quotas: invalid grid size key {size_str!r}")
                    continue
                expected_total = size * size - (1 if size_str in joker_map else 0)
                if categories and len(categories) < size + int(bingo.get("minDistinctThemesOffset", 1)):
                    errors.append(
                        f"incidents.json: only {len(categories)} categories available, insufficient for {size}x{size} board"
                    )
                if not isinstance(modes, dict):
                    errors.append(f"gamification.json bingo.quotas[{size_str!r}]: expected object")
                    continue
                for mode_name, vals in modes.items():
                    if not isinstance(vals, list) or len(vals) != len(ALLOWED_BINGO_RARITIES):
                        errors.append(
                            f"gamification.json bingo.quotas[{size_str!r}].{mode_name}: expected {len(ALLOWED_BINGO_RARITIES)} integers"
                        )
                        continue
                    if not all(is_strict_int(v) and v >= 0 for v in vals):
                        errors.append(
                            f"gamification.json bingo.quotas[{size_str!r}].{mode_name}: quotas must be non-negative integers"
                        )
                        continue
                    actual_total = sum(vals)
                    if actual_total != expected_total:
                        errors.append(
                            f"gamification.json bingo.quotas[{size_str!r}].{mode_name}: sum is {actual_total}, expected {expected_total}"
                        )
                    if any(rarity_counts.values()):
                        for rarity, needed in zip(ALLOWED_BINGO_RARITIES, vals):
                            available = rarity_counts.get(rarity, 0)
                            if available < needed:
                                errors.append(
                                    f"incidents.json: only {available} '{rarity}' incidents, need >= {needed} for {size}x{size} {mode_name}"
                                )


def validate_tokens(
    tokens_doc: dict[str, Any],
    tokens_schema: dict[str, Any] | None,
    errors: list[str],
) -> None:
    validate_schema_version(tokens_doc, "design/tokens.json", errors)
    if tokens_schema is not None:
        for err in validate_against_schema(tokens_doc, tokens_schema, path="tokens.json"):
            errors.append(f"schema(tokens): {err}")


REQUIRED_FIXTURE_SUBDIRS = ("backups", "bingo", "catalog", "gamification", "search")

REQUIRED_GOLDEN_IO_FIXTURES: tuple[tuple[str, str], ...] = (
    ("fixtures/gamification/g01_first_catch_tz_bonus.json", "G01"),
    ("fixtures/gamification/g02_repeat_and_tz_normalization.json", "G02"),
    ("fixtures/gamification/g03_same_timestamp_tiebreak.json", "G03"),
    ("fixtures/gamification/g04_unidentified_zero_xp.json", "G04"),
    ("fixtures/gamification/g05_delayed_identification.json", "G05"),
    ("fixtures/gamification/g06_unassign_spotting.json", "G06"),
    ("fixtures/gamification/g07_legacy_v20_orphan.json", "G07"),
    ("fixtures/gamification/g09_br605_dmu_classification.json", "G09"),
)

REQUIRED_BACKUP_FILES = (
    "g12_v1_backup_sample.json",
    "g12_v2_backup_roundtrip.json",
    "g12_dangling_cover_and_duplicates.json",
    "g12_corrupt_base64_rollback.json",
)


def _decode_strict_base64(raw: str) -> bytes | None:
    trimmed = raw.strip()
    if not trimmed:
        return b""
    try:
        return base64.b64decode(trimmed.encode("ascii"), validate=True)
    except (ValueError, UnicodeEncodeError, binascii.Error):
        return None


def validate_fixtures(
    shared_dir: Path,
    backup_schema: dict[str, Any] | None,
    errors: list[str],
    bingo_icon_map: dict[str, str] | None = None,
) -> int:
    fixtures_dir = shared_dir / "fixtures"
    if not fixtures_dir.is_dir():
        errors.append(f"Missing required directory: {fixtures_dir}")
        return 0

    for sub in REQUIRED_FIXTURE_SUBDIRS:
        sub_dir = fixtures_dir / sub
        if not sub_dir.is_dir():
            errors.append(f"Missing required fixture subdirectory: {sub_dir}")
        elif not any(p.is_file() and p.suffix == ".json" for p in sub_dir.iterdir()):
            errors.append(f"Fixture subdirectory is empty (no .json files): {sub_dir}")

    loaded_by_rel: dict[str, Any] = {}
    checked = 0
    for json_path in sorted(fixtures_dir.rglob("*.json")):
        checked += 1
        data = load_json_file(json_path, errors)
        if data is None:
            continue
        rel = json_path.relative_to(shared_dir).as_posix()
        if not isinstance(data, dict):
            errors.append(f"{rel}: fixture root must be a JSON object")
            continue
        loaded_by_rel[rel] = data

    # 1. Standard input/expected golden fixtures (G01-G07, G09)
    for rel, expected_id in REQUIRED_GOLDEN_IO_FIXTURES:
        if not (shared_dir / rel).is_file():
            errors.append(f"Missing required golden fixture: {shared_dir / rel}")
            continue
        doc = loaded_by_rel.get(rel)
        if not isinstance(doc, dict):
            continue
        if doc.get("fixtureId") != expected_id:
            errors.append(f"{rel}: expected fixtureId {expected_id!r}, got {doc.get('fixtureId')!r}")
        if not isinstance(doc.get("input"), dict):
            errors.append(f"{rel}: missing or invalid 'input' object")
        if not isinstance(doc.get("expected"), dict):
            errors.append(f"{rel}: missing or invalid 'expected' object")

    # 2. G08 legacy BR 423 / 430 migration
    g08_rel = "fixtures/catalog/g08_legacy_423_430_migration.json"
    if not (shared_dir / g08_rel).is_file():
        errors.append(f"Missing required golden fixture: {shared_dir / g08_rel}")
    elif g08_rel in loaded_by_rel:
        doc = loaded_by_rel[g08_rel]
        if doc.get("fixtureId") != "G08":
            errors.append(f"{g08_rel}: expected fixtureId 'G08', got {doc.get('fixtureId')!r}")
        setup = doc.get("setup")
        if not isinstance(setup, dict):
            errors.append(f"{g08_rel}: missing or invalid 'setup' object")
        else:
            for key in ("legacyTrain", "otherSpottedLocalTransit", "legacySpottings"):
                if key not in setup:
                    errors.append(f"{g08_rel}: setup missing required key '{key}'")
        steps = doc.get("steps")
        if not isinstance(steps, list) or len(steps) < 1:
            errors.append(f"{g08_rel}: 'steps' must be a non-empty array")

    # 3. G10 achievements, ranks & level formula
    g10_rel = "fixtures/gamification/g10_achievements_and_ranks.json"
    if not (shared_dir / g10_rel).is_file():
        errors.append(f"Missing required golden fixture: {shared_dir / g10_rel}")
    elif g10_rel in loaded_by_rel:
        doc = loaded_by_rel[g10_rel]
        if doc.get("fixtureId") != "G10":
            errors.append(f"{g10_rel}: expected fixtureId 'G10', got {doc.get('fixtureId')!r}")
        if not isinstance(doc.get("levelFormula"), dict):
            errors.append(f"{g10_rel}: missing or invalid 'levelFormula' object")
        for key in ("rankBoundaries", "ranks", "achievements"):
            val = doc.get(key)
            if not isinstance(val, list) or len(val) < 1:
                errors.append(f"{g10_rel}: '{key}' must be a non-empty array")

    # 4. G11 tokenized search
    g11_rel = "fixtures/search/g11_tokenized_search.json"
    if not (shared_dir / g11_rel).is_file():
        errors.append(f"Missing required golden fixture: {shared_dir / g11_rel}")
    elif g11_rel in loaded_by_rel:
        doc = loaded_by_rel[g11_rel]
        if doc.get("fixtureId") != "G11":
            errors.append(f"{g11_rel}: expected fixtureId 'G11', got {doc.get('fixtureId')!r}")
        if doc.get("locale") != "de_DE":
            errors.append(f"{g11_rel}: expected locale 'de_DE', got {doc.get('locale')!r}")
        cases = doc.get("cases")
        if not isinstance(cases, list) or len(cases) < 1:
            errors.append(f"{g11_rel}: 'cases' must be a non-empty array")

    # 5. Bingo invariants
    bingo_rel = "fixtures/bingo/bingo_invariants.json"
    if not (shared_dir / bingo_rel).is_file():
        errors.append(f"Missing required golden fixture: {shared_dir / bingo_rel}")
    elif bingo_rel in loaded_by_rel:
        doc = loaded_by_rel[bingo_rel]
        if doc.get("fixtureId") != "BINGO_INVARIANTS":
            errors.append(f"{bingo_rel}: expected fixtureId 'BINGO_INVARIANTS', got {doc.get('fixtureId')!r}")
        if doc.get("eligibleTrainScope") != "ICE_IC_ONLY":
            errors.append(f"{bingo_rel}: expected eligibleTrainScope 'ICE_IC_ONLY', got {doc.get('eligibleTrainScope')!r}")
        if not isinstance(doc.get("catalogCounts"), dict):
            errors.append(f"{bingo_rel}: missing or invalid 'catalogCounts' object")
        board_configs = doc.get("boardConfigs")
        if not isinstance(board_configs, list) or len(board_configs) < 1:
            errors.append(f"{bingo_rel}: 'boardConfigs' must be a non-empty array")
        if bingo_icon_map and doc.get("iconBijectiveMap") != bingo_icon_map:
            errors.append(f"{bingo_rel}: iconBijectiveMap does not match canonical bingo.schema.json map")

    # 6. G12 expected summary & backup fixtures
    g12_expected_rel = "fixtures/backups/g12_expected.json"
    if not (shared_dir / g12_expected_rel).is_file():
        errors.append(f"Missing required golden fixture: {shared_dir / g12_expected_rel}")
    elif g12_expected_rel in loaded_by_rel:
        doc = loaded_by_rel[g12_expected_rel]
        if doc.get("fixtureId") != "G12":
            errors.append(f"{g12_expected_rel}: expected fixtureId 'G12', got {doc.get('fixtureId')!r}")
        files_map = doc.get("files")
        if not isinstance(files_map, dict) or not files_map:
            errors.append(f"{g12_expected_rel}: 'files' must be a non-empty object")
        else:
            for req_name in REQUIRED_BACKUP_FILES:
                if req_name not in files_map:
                    errors.append(f"{g12_expected_rel}: missing expectation entry for '{req_name}'")
            for filename, spec in files_map.items():
                if not isinstance(spec, dict):
                    errors.append(f"{g12_expected_rel}: files['{filename}'] must be an object")
                    continue
                if not isinstance(spec.get("shouldSucceed"), bool):
                    errors.append(f"{g12_expected_rel}: files['{filename}'].shouldSucceed must be a boolean")
                if not is_strict_int(spec.get("schemaVersion")):
                    errors.append(f"{g12_expected_rel}: files['{filename}'].schemaVersion must be an integer")
                target_path = shared_dir / "fixtures" / "backups" / filename
                if not target_path.is_file():
                    errors.append(f"{g12_expected_rel}: referenced backup fixture not found: {target_path}")

    # 6a. v1 legacy backup sample
    v1_rel = "fixtures/backups/g12_v1_backup_sample.json"
    if not (shared_dir / v1_rel).is_file():
        errors.append(f"Missing required backup fixture: {shared_dir / v1_rel}")
    elif v1_rel in loaded_by_rel:
        doc = loaded_by_rel[v1_rel]
        if not is_strict_int(doc.get("schemaVersion")) or doc.get("schemaVersion") != 1:
            errors.append(f"{v1_rel}: expected schemaVersion == 1, got {doc.get('schemaVersion')!r}")
        exported_at = doc.get("exportedAt")
        if not isinstance(exported_at, str) or not _check_format(exported_at, "date-time"):
            errors.append(f"{v1_rel}: invalid exportedAt date-time {exported_at!r}")
        app_ver = doc.get("appVersion")
        if not isinstance(app_ver, str) or not app_ver.strip():
            errors.append(f"{v1_rel}: missing or empty appVersion")
        if not isinstance(doc.get("spottings"), list) or len(doc["spottings"]) < 1:
            errors.append(f"{v1_rel}: 'spottings' must be a non-empty array")
        if not isinstance(doc.get("bingoGames"), list):
            errors.append(f"{v1_rel}: 'bingoGames' must be an array")
        if "customCovers" in doc:
            errors.append(f"{v1_rel}: v1 backup sample must not contain 'customCovers'")

    # 6b. v2 backup fixtures (all three must conform to backup-v2.schema.json)
    v2_normal_files = (
        "fixtures/backups/g12_v2_backup_roundtrip.json",
        "fixtures/backups/g12_dangling_cover_and_duplicates.json",
    )
    for rel in v2_normal_files:
        if not (shared_dir / rel).is_file():
            errors.append(f"Missing required backup fixture: {shared_dir / rel}")
            continue
        doc = loaded_by_rel.get(rel)
        if not isinstance(doc, dict):
            continue
        if backup_schema is not None:
            for err in validate_against_schema(doc, backup_schema, path=rel):
                errors.append(f"schema(backup-v2): {err}")
        for idx, spot in enumerate(doc.get("spottings", [])):
            if isinstance(spot, dict) and isinstance(spot.get("photoBase64"), str):
                raw_b64 = spot["photoBase64"]
                if raw_b64.strip():
                    decoded = _decode_strict_base64(raw_b64)
                    if decoded is None or len(decoded) == 0:
                        errors.append(f"{rel}: spottings[{idx}].photoBase64 is not valid non-empty Base64")

    # 6c. Deliberate rollback fixture: valid backup-v2 JSON envelope, MUST retain invalid non-empty Base64
    rollback_rel = "fixtures/backups/g12_corrupt_base64_rollback.json"
    if not (shared_dir / rollback_rel).is_file():
        errors.append(f"Missing required backup rollback fixture: {shared_dir / rollback_rel}")
    elif rollback_rel in loaded_by_rel:
        doc = loaded_by_rel[rollback_rel]
        if backup_schema is not None:
            for err in validate_against_schema(doc, backup_schema, path=rollback_rel):
                errors.append(f"schema(backup-v2): {err}")
        has_invalid_base64 = False
        for spot in doc.get("spottings", []):
            if isinstance(spot, dict) and isinstance(spot.get("photoBase64"), str):
                raw_b64 = spot["photoBase64"]
                if raw_b64.strip() and _decode_strict_base64(raw_b64) is None:
                    has_invalid_base64 = True
                    break
        if not has_invalid_base64:
            errors.append(
                f"{rollback_rel}: rollback fixture must deliberately contain at least one non-empty invalid photoBase64 value"
            )

    return checked


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------


def validate_shared(shared_dir: Path, repo_root: Path | None = None) -> list[str]:
    del repo_root  # reserved for callers passing both flags uniformly
    errors: list[str] = []

    if not shared_dir.is_dir():
        return [f"Shared directory not found: {shared_dir}"]

    schemas_dir = shared_dir / "schemas"
    schema_files = {
        "train": schemas_dir / "train.schema.json",
        "photo": schemas_dir / "photo.schema.json",
        "bingo": schemas_dir / "bingo.schema.json",
        "gamification": schemas_dir / "gamification.schema.json",
        "tokens": schemas_dir / "tokens.schema.json",
        "backup-v2": schemas_dir / "backup-v2.schema.json",
    }
    schemas: dict[str, dict[str, Any] | None] = {}
    for key, s_path in schema_files.items():
        loaded = load_json_file(s_path, errors)
        if loaded is not None and not isinstance(loaded, dict):
            errors.append(f"Schema {s_path} must be a JSON object")
            loaded = None
        schemas[key] = loaded

    backup_schema = schemas["backup-v2"]

    photos_doc = load_json_file(shared_dir / "catalog" / "photos.json", errors)
    trains_doc = load_json_file(shared_dir / "catalog" / "trains.json", errors)
    bingo_doc = load_json_file(shared_dir / "bingo" / "incidents.json", errors)
    gam_doc = load_json_file(shared_dir / "rules" / "gamification.json", errors)
    tokens_doc = load_json_file(shared_dir / "design" / "tokens.json", errors)

    valid_asset_names: set[str] = set()
    legacy_asset_names: set[str] = set()
    if isinstance(photos_doc, dict):
        valid_asset_names, legacy_asset_names = validate_photos(
            photos_doc, schemas["photo"], shared_dir / "assets" / "trains", errors
        )
    elif photos_doc is not None:
        errors.append("catalog/photos.json must be a JSON object")

    if isinstance(trains_doc, dict):
        validate_trains(
            trains_doc,
            schemas["train"],
            valid_asset_names,
            errors,
            legacy_asset_names=legacy_asset_names,
        )
    elif trains_doc is not None:
        errors.append("catalog/trains.json must be a JSON object")

    rarity_counts: dict[str, int] = {r: 0 for r in ALLOWED_BINGO_RARITIES}
    categories: set[str] = set()
    if isinstance(bingo_doc, dict):
        rarity_counts, categories = validate_bingo(bingo_doc, schemas["bingo"], errors)
    elif bingo_doc is not None:
        errors.append("bingo/incidents.json must be a JSON object")

    if isinstance(gam_doc, dict):
        validate_gamification(gam_doc, schemas["gamification"], rarity_counts, categories, errors)
    elif gam_doc is not None:
        errors.append("rules/gamification.json must be a JSON object")

    if isinstance(tokens_doc, dict):
        validate_tokens(tokens_doc, schemas["tokens"], errors)
    elif tokens_doc is not None:
        errors.append("design/tokens.json must be a JSON object")

    bingo_icon_map: dict[str, str] | None = None
    if schemas["bingo"] is not None:
        maps = find_sf_symbol_maps(schemas["bingo"])
        if maps:
            bingo_icon_map = maps[0]

    validate_fixtures(shared_dir, backup_schema, errors, bingo_icon_map=bingo_icon_map)
    return errors


def _default_repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def main(argv: list[str] | None = None) -> int:
    default_root = _default_repo_root()
    parser = argparse.ArgumentParser(
        description="Validate TrainSammler shared/ data, schemas, assets, and invariants."
    )
    parser.add_argument(
        "--repo-root",
        type=Path,
        default=default_root,
        help="Repository root directory (default: auto-detected).",
    )
    parser.add_argument(
        "--shared-dir",
        type=Path,
        default=None,
        help="Path to shared/ directory (default: <repo-root>/shared).",
    )
    args = parser.parse_args(argv)
    repo_root = args.repo_root.resolve()
    shared_dir = (args.shared_dir if args.shared_dir is not None else repo_root / "shared").resolve()

    errors = validate_shared(shared_dir, repo_root)
    if errors:
        print(f"Validation FAILED with {len(errors)} error(s):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"Validation PASSED: {shared_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
