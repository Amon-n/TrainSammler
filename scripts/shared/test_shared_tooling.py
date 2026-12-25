#!/usr/bin/env python3
"""Unit & isolated integration tests for scripts/shared/validate_shared.py and sync_assets.py.

Zero external dependencies (Python 3.10+ standard library only).
Pass --require-shared to fail instead of skipping when shared/ data is not yet present.
"""

from __future__ import annotations

import copy
import hashlib
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parents[1]
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import sync_assets  # noqa: E402
import validate_shared  # noqa: E402


REQUIRE_SHARED = False
SHARED_DIR = REPO_ROOT / "shared"


def _shared_ready(shared_dir: Path) -> bool:
    return (
        (shared_dir / "catalog" / "trains.json").is_file()
        and (shared_dir / "catalog" / "photos.json").is_file()
        and (shared_dir / "bingo" / "incidents.json").is_file()
        and (shared_dir / "rules" / "gamification.json").is_file()
        and (shared_dir / "design" / "tokens.json").is_file()
        and (shared_dir / "schemas" / "train.schema.json").is_file()
    )


def _make_fake_jpeg(seed: bytes, size: int = 2048) -> bytes:
    header = b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00"
    body = (seed * ((size // max(1, len(seed))) + 1))[: max(0, size - len(header) - 2)]
    return header + body + b"\xff\xd9"


def _read_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def _write_json(path: Path, data: object) -> None:
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# Always-on unit tests (no shared/ data required)
# ---------------------------------------------------------------------------


class TestSchemaValidatorUnit(unittest.TestCase):
    def test_type_distinguishes_bool_from_int_and_number(self) -> None:
        self.assertTrue(validate_shared.validate_against_schema(True, {"type": "integer"}))
        self.assertTrue(validate_shared.validate_against_schema(False, {"type": "number"}))
        self.assertFalse(validate_shared.validate_against_schema(True, {"type": "boolean"}))
        self.assertFalse(validate_shared.validate_against_schema(1, {"type": "integer"}))
        self.assertFalse(validate_shared.validate_against_schema(1.5, {"type": "number"}))

    def test_const_and_enum_distinguish_bool_from_int(self) -> None:
        self.assertTrue(validate_shared.validate_against_schema(True, {"const": 1}))
        self.assertTrue(validate_shared.validate_against_schema(False, {"enum": [0, "no"]}))
        self.assertFalse(validate_shared.validate_against_schema(1, {"const": 1}))
        self.assertFalse(validate_shared.validate_against_schema(True, {"enum": [True, False]}))

    def test_defs_ref_combinators_and_formats(self) -> None:
        schema = {
            "$defs": {
                "id": {"type": "string", "format": "uuid"},
                "ts": {"type": "string", "format": "date-time"},
                "url": {"type": "string", "format": "uri"},
            },
            "type": "object",
            "required": ["id", "ts", "url", "val"],
            "additionalProperties": False,
            "properties": {
                "id": {"$ref": "#/$defs/id"},
                "ts": {"$ref": "#/$defs/ts"},
                "url": {"$ref": "#/$defs/url"},
                "val": {
                    "oneOf": [
                        {"type": "number", "exclusiveMinimum": 0, "exclusiveMaximum": 1},
                        {"type": "null"},
                    ]
                },
            },
        }
        good = {
            "id": "123e4567-e89b-12d3-a456-426614174000",
            "ts": "2026-01-15T12:30:45Z",
            "url": "https://commons.wikimedia.org/wiki/File:Example.jpg",
            "val": 0.5,
        }
        self.assertEqual(validate_shared.validate_against_schema(good, schema), [])

        bad_val = dict(good, val=1.0)
        self.assertTrue(validate_shared.validate_against_schema(bad_val, schema))

        bad_uuid = dict(good, id="not-a-uuid")
        self.assertTrue(validate_shared.validate_against_schema(bad_uuid, schema))

        bad_ts = dict(good, ts="2026-13-45T99:00:00Z")
        self.assertTrue(validate_shared.validate_against_schema(bad_ts, schema))

        extra = dict(good, extra=123)
        self.assertTrue(validate_shared.validate_against_schema(extra, schema))

    def test_forbidden_license_regex_no_false_positives(self) -> None:
        for allowed in (
            "CC BY 4.0",
            "CC BY-SA 4.0",
            "CC0 1.0",
            "Public Domain",
            "CC BY-SA 3.0 de",
            "Brand new license",
            "landmark",
            "https://creativecommons.org/publicdomain/zero/1.0/",
        ):
            self.assertIsNone(
                validate_shared.check_forbidden_license(allowed),
                f"False positive for {allowed!r}",
            )

        for forbidden in (
            "CC BY-NC 4.0",
            "CC BY-ND 3.0",
            "CC BY-NC-SA 4.0",
            "CC BY-NC-ND 4.0",
            "non-commercial",
            "NonCommercial",
            "noderiv",
            "NoDerivs",
            "no-derivatives",
            "https://creativecommons.org/licenses/by-nc/4.0/",
            "https://creativecommons.org/licenses/by-nd/3.0/",
        ):
            self.assertIsNotNone(
                validate_shared.check_forbidden_license(forbidden),
                f"Missed forbidden license token in {forbidden!r}",
            )

    def test_imageset_contents_json_matches_xcode_format(self) -> None:
        rendered = sync_assets.render_imageset_contents_json("ice_3neo.jpg").decode("utf-8")
        expected = (
            "{\n"
            '  "images" : [\n'
            "    {\n"
            '      "filename" : "ice_3neo.jpg",\n'
            '      "idiom" : "universal",\n'
            '      "scale" : "1x"\n'
            "    },\n"
            "    {\n"
            '      "idiom" : "universal",\n'
            '      "scale" : "2x"\n'
            "    },\n"
            "    {\n"
            '      "idiom" : "universal",\n'
            '      "scale" : "3x"\n'
            "    }\n"
            "  ],\n"
            '  "info" : {\n'
            '    "author" : "xcode",\n'
            '    "version" : 1\n'
            "  }\n"
            "}\n"
        )
        self.assertEqual(rendered, expected)

    def test_dataset_contents_json_matches_existing_format(self) -> None:
        rendered = sync_assets.render_dataset_contents_json("incidents.json").decode("utf-8")
        self.assertEqual(
            rendered,
            '{"data":[{"filename":"incidents.json","idiom":"universal"}],"info":{"author":"xcode","version":1}}\n',
        )


# ---------------------------------------------------------------------------
# Integration & negative mutation tests (require shared/ data)
# ---------------------------------------------------------------------------


class TestSharedValidationAndSync(unittest.TestCase):
    def setUp(self) -> None:
        if not _shared_ready(SHARED_DIR):
            msg = f"shared/ data not yet present at {SHARED_DIR}"
            if REQUIRE_SHARED:
                self.fail(msg)
            self.skipTest(msg)

    def _copy_shared(self, tmpdir: str) -> Path:
        dest = Path(tmpdir) / "shared"
        shutil.copytree(SHARED_DIR, dest)
        return dest

    def _init_fake_repo(self, tmpdir: str) -> Path:
        repo = Path(tmpdir) / "repo"
        xcassets = repo / "ios" / "Assets.xcassets"
        (xcassets / "AppIcon.appiconset").mkdir(parents=True)
        (xcassets / "AccentColor.colorset").mkdir(parents=True)
        (xcassets / "Contents.json").write_text('{"info":{"author":"xcode","version":1}}\n', encoding="utf-8")
        (xcassets / "AppIcon.appiconset" / "Contents.json").write_text('{"appicon":true}\n', encoding="utf-8")
        (xcassets / "AccentColor.colorset" / "Contents.json").write_text('{"accent":true}\n', encoding="utf-8")
        return repo

    def test_baseline_shared_passes(self) -> None:
        errors = validate_shared.validate_shared(SHARED_DIR, REPO_ROOT)
        self.assertEqual(errors, [], f"Baseline validation failed:\n" + "\n".join(errors))

    def test_duplicate_catalog_id_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["trains"].append(copy.deepcopy(doc["trains"][0]))
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("duplicate catalogID" in e for e in errs), errs)

    def test_legacy_id_in_active_trains_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            legacy_train = copy.deepcopy(doc["trains"][0])
            legacy_train["catalogID"] = "legacy_s_bahn_423_430"
            doc["trains"].append(legacy_train)
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("legacy" in e.lower() for e in errs), errs)

    def test_missing_required_field_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            del doc["trains"][0]["commercialName"]
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("commercialName" in e for e in errs), errs)

    def test_wrong_data_type_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["trains"][0]["maxSpeedKmH"] = "300"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("maxSpeedKmH" in e for e in errs), errs)

    def test_broken_gallery_asset_reference_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["trains"][0]["galleryAssetNames"].append("does_not_exist_asset")
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("does_not_exist_asset" in e for e in errs), errs)

    def test_corrupt_jpeg_header_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            photos_path = shared / "catalog" / "photos.json"
            doc = _read_json(photos_path)
            first = doc["photos"][0]
            bad_bytes = b"NOTAJPEG" * 300
            (shared / "assets" / "trains" / first["filename"]).write_bytes(bad_bytes)
            first["sha256"] = hashlib.sha256(bad_bytes).hexdigest()
            _write_json(photos_path, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("JPEG magic header" in e for e in errs), errs)

    def test_missing_image_file_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            doc = _read_json(shared / "catalog" / "photos.json")
            first = doc["photos"][0]
            (shared / "assets" / "trains" / first["filename"]).unlink()
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("not found" in e.lower() for e in errs), errs)

    def test_sha256_mismatch_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "photos.json"
            doc = _read_json(p)
            doc["photos"][0]["sha256"] = "0" * 64
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("SHA-256 mismatch" in e for e in errs), errs)

    def test_forbidden_nc_and_nd_licenses_fail(self) -> None:
        for lic, url in (
            ("CC BY-NC 4.0", "https://creativecommons.org/licenses/by-nc/4.0/"),
            ("CC BY-ND 3.0", "https://creativecommons.org/licenses/by-nd/3.0/"),
        ):
            with tempfile.TemporaryDirectory() as tmp:
                shared = self._copy_shared(tmp)
                p = shared / "catalog" / "photos.json"
                doc = _read_json(p)
                doc["allowedLicenses"][lic] = url
                doc["photos"][0]["license"] = lic
                doc["photos"][0]["licenseUrl"] = url
                _write_json(p, doc)
                errs = validate_shared.validate_shared(shared)
                self.assertTrue(any("forbidden" in e.lower() for e in errs), (lic, errs))

    def test_unlisted_license_and_mismatched_url_fail(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "photos.json"
            doc = _read_json(p)
            doc["photos"][0]["license"] = "WTFPL 2.0"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("allowedLicenses" in e for e in errs), errs)

        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "photos.json"
            doc = _read_json(p)
            doc["photos"][0]["license"] = "CC BY 4.0"
            doc["photos"][0]["licenseUrl"] = "https://creativecommons.org/licenses/by-sa/4.0/"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("does not match" in e for e in errs), errs)

    def test_invalid_focal_point_fails(self) -> None:
        for bad_fp in ({"x": 1.2, "y": 0.5}, {"x": 0.5, "y": -0.1}, {"x": True, "y": 0.5}):
            with tempfile.TemporaryDirectory() as tmp:
                shared = self._copy_shared(tmp)
                p = shared / "catalog" / "photos.json"
                doc = _read_json(p)
                doc["photos"][0]["focalPoint"] = bad_fp
                _write_json(p, doc)
                errs = validate_shared.validate_shared(shared)
                self.assertTrue(any("focalPoint" in e for e in errs), (bad_fp, errs))

    def test_unknown_icon_key_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["trains"][0]["spotterFeatures"][0]["iconKey"] = "nonexistent_icon_key_xyz"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("iconKey" in e for e in errs), errs)

    def test_broken_legacy_series_code_target_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["legacySeriesCodeToCatalogID"]["BR 999"] = "missing_catalog_id"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("missing_catalog_id" in e for e in errs), errs)

    def test_duplicate_bingo_id_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            dup = copy.deepcopy(doc["incidents"][0])
            dup["text"] = "Einzigartiger Testtext fuer Duplikat-ID"
            doc["incidents"].append(dup)
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("duplicate bingo id" in e for e in errs), errs)

    def test_duplicate_bingo_text_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            dup = copy.deepcopy(doc["incidents"][0])
            dup["id"] = "unique-test-id-dup-text"
            doc["incidents"].append(dup)
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("duplicate bingo text" in e for e in errs), errs)

    def test_empty_bingo_rule_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            doc["incidents"][0]["rule"] = "   "
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("rule" in e for e in errs), errs)

    def test_invalid_bingo_rarity_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            doc["incidents"][0]["rarity"] = "mythic"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("rarity" in e for e in errs), errs)

    def test_rare_bingo_missing_https_source_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            rare = next(i for i in doc["incidents"] if i["rarity"] == "rare")
            del rare["source"]
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("source" in e for e in errs), errs)

        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "bingo" / "incidents.json"
            doc = _read_json(p)
            rare = next(i for i in doc["incidents"] if i["rarity"] == "rare")
            rare["source"]["url"] = "http://example.com/report"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("https://" in e for e in errs), errs)

    def test_wrong_schema_version_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["schemaVersion"] = 99
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("schemaVersion" in e for e in errs), errs)

    def test_future_catalog_expansion_51st_train_passes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            photos_path = shared / "catalog" / "photos.json"
            trains_path = shared / "catalog" / "trains.json"
            photos_doc = _read_json(photos_path)
            trains_doc = _read_json(trains_path)

            new_asset = "future_test_train_51"
            new_filename = f"{new_asset}.jpg"
            jpeg_bytes = _make_fake_jpeg(b"future51")
            (shared / "assets" / "trains" / new_filename).write_bytes(jpeg_bytes)

            new_photo = copy.deepcopy(photos_doc["photos"][0])
            new_photo["assetName"] = new_asset
            new_photo["filename"] = new_filename
            new_photo["label"] = "Test Expansion Hauptansicht"
            new_photo["sha256"] = hashlib.sha256(jpeg_bytes).hexdigest()
            photos_doc["photos"].append(new_photo)
            _write_json(photos_path, photos_doc)

            new_train = copy.deepcopy(trains_doc["trains"][0])
            new_train["catalogID"] = new_asset
            new_train["seriesCode"] = "BR 999"
            new_train["commercialName"] = "Zukunftszug (BR 999)"
            new_train["displayTitle"] = "Zukunftszug"
            new_train["assetName"] = new_asset
            new_train["galleryAssetNames"] = [new_asset]
            trains_doc["trains"].append(new_train)
            _write_json(trains_path, trains_doc)

            errs = validate_shared.validate_shared(shared)
            self.assertEqual(errs, [], f"51st train expansion should pass, got:\n" + "\n".join(errs))

    def test_sync_idempotency_check_and_stale_cleanup(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            repo = self._init_fake_repo(tmp)

            # 1. Normal sync
            stats1 = sync_assets.apply_sync(shared, repo)
            self.assertGreater(stats1["written"], 0)
            self.assertEqual(stats1["removed"], 0)

            # Protected assets untouched
            self.assertEqual(
                (repo / "ios" / "Assets.xcassets" / "AppIcon.appiconset" / "Contents.json").read_text(encoding="utf-8"),
                '{"appicon":true}\n',
            )
            self.assertEqual(
                (repo / "ios" / "Assets.xcassets" / "AccentColor.colorset" / "Contents.json").read_text(encoding="utf-8"),
                '{"accent":true}\n',
            )
            self.assertEqual(
                (repo / "ios" / "Assets.xcassets" / "Contents.json").read_text(encoding="utf-8"),
                '{"info":{"author":"xcode","version":1}}\n',
            )

            # 2. Idempotency: 2nd run writes 0 files
            snapshot_before = {
                p.relative_to(repo).as_posix(): p.read_bytes()
                for p in sorted(repo.rglob("*"))
                if p.is_file()
            }
            stats2 = sync_assets.apply_sync(shared, repo)
            self.assertEqual(stats2["written"], 0)
            self.assertEqual(stats2["removed"], 0)
            snapshot_after = {
                p.relative_to(repo).as_posix(): p.read_bytes()
                for p in sorted(repo.rglob("*"))
                if p.is_file()
            }
            self.assertEqual(snapshot_before, snapshot_after)

            # 3. --check passes when clean
            self.assertEqual(sync_assets.check_sync(shared, repo), [])

            # 4. --check fails on modified generated file (and is read-only)
            target_dataset = repo / "ios" / "Assets.xcassets" / "TrainCatalog.dataset" / "trains.json"
            original_dataset = target_dataset.read_bytes()
            target_dataset.write_bytes(original_dataset + b" ")
            drifts = sync_assets.check_sync(shared, repo)
            self.assertTrue(any("MODIFIED" in d and "trains.json" in d for d in drifts), drifts)
            self.assertEqual(target_dataset.read_bytes(), original_dataset + b" ")
            target_dataset.write_bytes(original_dataset)

            # 5. --check fails on missing generated file (and does not recreate it)
            target_dataset.unlink()
            drifts = sync_assets.check_sync(shared, repo)
            self.assertTrue(any("MISSING" in d and "trains.json" in d for d in drifts), drifts)
            self.assertFalse(target_dataset.exists())
            target_dataset.write_bytes(original_dataset)

            # 6. --check fails on modified ATTRIBUTION.md
            attr_path = repo / "ATTRIBUTION.md"
            original_attr = attr_path.read_bytes()
            attr_path.write_bytes(original_attr + b"\nmanual edit\n")
            drifts = sync_assets.check_sync(shared, repo)
            self.assertTrue(any("ATTRIBUTION.md" in d for d in drifts), drifts)
            attr_path.write_bytes(original_attr)

            # 7. --check fails on stale managed file, and sync removes ONLY stale file
            stale_rel = "ios/Assets.xcassets/obsolete_test.imageset/obsolete_test.jpg"
            stale_file = repo / stale_rel
            stale_file.parent.mkdir(parents=True, exist_ok=True)
            stale_file.write_bytes(b"stale")
            manifest_path = repo / "ios" / "SharedSyncManifest.json"
            manifest = _read_json(manifest_path)
            manifest["files"][stale_rel] = hashlib.sha256(b"stale").hexdigest()
            _write_json(manifest_path, manifest)

            drifts = sync_assets.check_sync(shared, repo)
            self.assertTrue(any("STALE" in d and stale_rel in d for d in drifts), drifts)
            self.assertTrue(stale_file.exists(), "--check must be read-only")

            stats3 = sync_assets.apply_sync(shared, repo)
            self.assertEqual(stats3["removed"], 1)
            self.assertFalse(stale_file.exists())
            self.assertFalse(stale_file.parent.exists())
            self.assertEqual(sync_assets.check_sync(shared, repo), [])
            # Protected assets still untouched
            self.assertTrue((repo / "ios" / "Assets.xcassets" / "AppIcon.appiconset" / "Contents.json").is_file())
            self.assertTrue((repo / "ios" / "Assets.xcassets" / "AccentColor.colorset" / "Contents.json").is_file())

    def test_missing_backup_v2_schema_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            (shared / "schemas" / "backup-v2.schema.json").unlink()
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("backup-v2.schema.json" in e for e in errs), errs)

    def test_missing_fixtures_directory_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            shutil.rmtree(shared / "fixtures")
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("Missing required directory" in e and "fixtures" in e for e in errs), errs)

    def test_empty_fixture_subdirectory_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            search_dir = shared / "fixtures" / "search"
            for child in search_dir.iterdir():
                child.unlink()
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("empty" in e.lower() and "search" in e for e in errs), errs)

    def test_missing_individual_golden_fixtures_fail(self) -> None:
        targets = (
            "fixtures/gamification/g01_first_catch_tz_bonus.json",
            "fixtures/catalog/g08_legacy_423_430_migration.json",
            "fixtures/search/g11_tokenized_search.json",
            "fixtures/bingo/bingo_invariants.json",
            "fixtures/backups/g12_expected.json",
        )
        for rel in targets:
            with tempfile.TemporaryDirectory() as tmp:
                shared = self._copy_shared(tmp)
                (shared / rel).unlink()
                errs = validate_shared.validate_shared(shared)
                self.assertTrue(
                    any("Missing required" in e and Path(rel).name in e for e in errs),
                    (rel, errs),
                )

    def test_invalid_fixture_structure_fails(self) -> None:
        # Wrong fixtureId
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "gamification" / "g01_first_catch_tz_bonus.json"
            doc = _read_json(p)
            doc["fixtureId"] = "WRONG"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("fixtureId" in e and "g01_" in e for e in errs), errs)

        # Missing expected object
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "gamification" / "g02_repeat_and_tz_normalization.json"
            doc = _read_json(p)
            del doc["expected"]
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("expected" in e and "g02_" in e for e in errs), errs)

        # Empty G11 cases
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "search" / "g11_tokenized_search.json"
            doc = _read_json(p)
            doc["cases"] = []
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("cases" in e and "g11_" in e for e in errs), errs)

    def test_missing_or_corrupt_backup_fixture_fails(self) -> None:
        # Missing v1 backup sample
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            (shared / "fixtures" / "backups" / "g12_v1_backup_sample.json").unlink()
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("g12_v1_backup_sample.json" in e for e in errs), errs)

        # Corrupt JSON in v2 roundtrip fixture
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            (shared / "fixtures" / "backups" / "g12_v2_backup_roundtrip.json").write_text("{corrupt", encoding="utf-8")
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("Invalid JSON" in e and "g12_v2_backup_roundtrip.json" in e for e in errs), errs)

        # Invalid Base64 in v2 roundtrip fixture
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "backups" / "g12_v2_backup_roundtrip.json"
            doc = _read_json(p)
            doc["spottings"][0]["photoBase64"] = "!!!not-base64!!!"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("photoBase64" in e and "g12_v2_backup_roundtrip.json" in e for e in errs), errs)

        # Wrong schemaVersion in v1 backup sample
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "backups" / "g12_v1_backup_sample.json"
            doc = _read_json(p)
            doc["schemaVersion"] = 2
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("schemaVersion == 1" in e and "g12_v1_backup_sample.json" in e for e in errs), errs)

    def test_rollback_fixture_must_retain_corrupt_base64(self) -> None:
        # Replacing deliberate invalid Base64 with valid Base64 must fail
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "fixtures" / "backups" / "g12_corrupt_base64_rollback.json"
            doc = _read_json(p)
            for spot in doc["spottings"]:
                spot["photoBase64"] = "YWJj"  # valid Base64 "abc"
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("deliberately contain" in e and "g12_corrupt_base64_rollback.json" in e for e in errs), errs)

        # Structurally corrupt JSON in rollback fixture must ALSO fail
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            (shared / "fixtures" / "backups" / "g12_corrupt_base64_rollback.json").write_text("{broken", encoding="utf-8")
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("Invalid JSON" in e and "g12_corrupt_base64_rollback.json" in e for e in errs), errs)

    def test_active_train_referencing_legacy_photo_asset_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            shared = self._copy_shared(tmp)
            p = shared / "catalog" / "trains.json"
            doc = _read_json(p)
            doc["trains"][0]["galleryAssetNames"].append("et_423")
            _write_json(p, doc)
            errs = validate_shared.validate_shared(shared)
            self.assertTrue(any("et_423" in e and "isLegacyAsset" in e for e in errs), errs)


def main(argv: list[str] | None = None) -> int:
    global REQUIRE_SHARED, SHARED_DIR
    args = list(sys.argv[1:] if argv is None else argv)
    remaining: list[str] = []
    i = 0
    while i < len(args):
        if args[i] == "--require-shared":
            REQUIRE_SHARED = True
        elif args[i] == "--shared-dir" and i + 1 < len(args):
            SHARED_DIR = Path(args[i + 1]).resolve()
            i += 1
        else:
            remaining.append(args[i])
        i += 1

    suite = unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__])
    runner = unittest.TextTestRunner(verbosity=2)
    result = runner.run(suite)
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    raise SystemExit(main())
