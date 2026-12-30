#!/usr/bin/env python3
"""Dynamische APK-Integritätsprüfung für TrainSammler Android.

Liest erwartete Versionsdaten ausschließlich aus `android/version.properties`
und erwartete Produktionsressourcen dynamisch aus `shared/catalog/photos.json`
sowie der expliziten Allowlist der 5 Produkt-JSONs. Verwendet ausschließlich
die Python-3-Standardbibliothek und `subprocess.run` ohne Shell-Pipelines.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path
from typing import Dict, List, Optional, Tuple

ALLOWED_JSON_RELPATHS: Tuple[str, ...] = (
    "catalog/trains.json",
    "catalog/photos.json",
    "bingo/incidents.json",
    "rules/gamification.json",
    "design/tokens.json",
)

ALLOWED_NON_SHARED_ASSETS = frozenset({
    "assets/dexopt/baseline.prof",
    "assets/dexopt/baseline.profm",
})

ALLOWED_STANDARD_PERMISSIONS = frozenset({
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.ACCESS_FINE_LOCATION",
})

FORBIDDEN_ASSET_MARKERS: Tuple[str, ...] = (
    "fixtures/",
    "schemas/",
    ".schema.json",
    ".md",
    "scripts/",
    "generated_images/",
    ".jks",
    ".keystore",
    ".p12",
    ".p8",
    ".ds_store",
)

EXPECTED_MIN_SDK = "26"
EXPECTED_TARGET_SDK = "36"

VERSION_PROPS_RELPATH = Path("android/version.properties")
DEFAULT_DEBUG_APK_RELPATH = Path("android/app/build/outputs/apk/debug/app-debug.apk")
DEFAULT_RELEASE_APK_RELPATH = Path("android/app/build/outputs/apk/release/app-release-unsigned.apk")

DEBUG_PACKAGE_ID = "de.amon.trainsammler.debug"
RELEASE_PACKAGE_ID = "de.amon.trainsammler"


def parse_version_properties(path: Path) -> Tuple[str, str]:
    if not path.is_file():
        raise ValueError(f"Versionsdatei fehlt: {path}")
    values: Dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or line.startswith("!"):
            continue
        if "=" not in line:
            continue
        key, val = line.split("=", 1)
        values[key.strip()] = val.strip()
    version_name = values.get("versionName", "")
    version_code = values.get("versionCode", "")
    if not version_name:
        raise ValueError(f"Fehlendes oder leeres 'versionName' in {path}")
    if not version_code.isdigit() or int(version_code) <= 0:
        raise ValueError(f"Ungültiges 'versionCode' (> 0 erwartet) in {path}: {version_code!r}")
    return version_name, str(int(version_code))


def build_expected_shared_assets(shared_root: Path) -> Tuple[Dict[str, Path], Dict[str, str]]:
    """Erstellt die exakte Map von APK-Pfad -> Quelldatei sowie erwartete Foto-SHA-256."""
    expected_files: Dict[str, Path] = {}
    for rel in ALLOWED_JSON_RELPATHS:
        src = shared_root / rel
        if not src.is_file():
            raise ValueError(f"Pflicht-JSON fehlt unter shared/: {src}")
        expected_files[f"assets/shared/{rel}"] = src

    photos_path = shared_root / "catalog/photos.json"
    photos_doc = json.loads(photos_path.read_text(encoding="utf-8"))
    photos = photos_doc.get("photos")
    if not isinstance(photos, list) or not photos:
        raise ValueError("shared/catalog/photos.json enthält keine gültige photos-Liste.")

    # Validiert zusätzlich, dass trains.json lesbar und konsistent ist.
    trains_path = shared_root / "catalog/trains.json"
    trains_doc = json.loads(trains_path.read_text(encoding="utf-8"))
    trains = trains_doc.get("trains")
    if not isinstance(trains, list) or not trains:
        raise ValueError("shared/catalog/trains.json enthält keine gültige trains-Liste.")

    photo_sha256: Dict[str, str] = {}
    seen_filenames = set()
    for entry in photos:
        filename = entry.get("filename", "")
        if not isinstance(filename, str) or not filename or "/" in filename or "\\" in filename:
            raise ValueError(f"Ungültiger Dateiname in photos.json: {filename!r}")
        if not filename.endswith(".jpg"):
            raise ValueError(f"Nur '.jpg' in shared/assets/trains/ erlaubt (gefunden: {filename!r})")
        if filename in seen_filenames:
            raise ValueError(f"Doppelter Dateiname in photos.json: {filename!r}")
        seen_filenames.add(filename)

        src = shared_root / "assets/trains" / filename
        if not src.is_file():
            raise ValueError(f"Referenziertes Katalogfoto fehlt unter shared/: {src}")
        apk_path = f"assets/shared/assets/trains/{filename}"
        expected_files[apk_path] = src

        digest = entry.get("sha256", "")
        if not isinstance(digest, str) or not re.fullmatch(r"[0-9a-fA-F]{64}", digest):
            raise ValueError(f"Ungültiger SHA-256-Wert in photos.json für {filename!r}")
        photo_sha256[apk_path] = digest.lower()

    return expected_files, photo_sha256


def find_aapt2(explicit_path: Optional[str] = None) -> Path:
    if explicit_path:
        candidate = Path(explicit_path)
        if not candidate.is_file():
            raise FileNotFoundError(f"Angegebenes aapt2 nicht gefunden: {candidate}")
        return candidate

    sdk_candidates: List[Path] = []
    for env_var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_var)
        if val:
            sdk_candidates.append(Path(val))
    sdk_candidates.append(Path.home() / "Library/Android/sdk")
    sdk_candidates.append(Path("/usr/local/lib/android/sdk"))

    def version_key(p: Path) -> Tuple[int, ...]:
        parts = re.findall(r"\d+", p.parent.name)
        return tuple(int(x) for x in parts)

    found: List[Path] = []
    for sdk_root in sdk_candidates:
        bt_dir = sdk_root / "build-tools"
        if bt_dir.is_dir():
            for child in bt_dir.iterdir():
                exe = child / ("aapt2.exe" if os.name == "nt" else "aapt2")
                if exe.is_file():
                    found.append(exe)
    if not found:
        raise FileNotFoundError("Kein aapt2 gefunden. Bitte ANDROID_HOME oder --aapt2 setzen.")
    found.sort(key=version_key)
    return found[-1]


def run_aapt2(aapt2: Path, args: List[str]) -> str:
    result = subprocess.run(
        [str(aapt2), *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=False,
    )
    if result.returncode != 0:
        raise RuntimeError(
            f"aapt2 fehlgeschlagen ({result.returncode}): {args}\n{result.stderr.strip()}"
        )
    return result.stdout


def parse_package_badging(badging_output: str) -> Tuple[str, str, str]:
    match = re.search(
        r"^package:\s+name='([^']+)'\s+versionCode='([^']+)'\s+versionName='([^']+)'",
        badging_output,
        flags=re.MULTILINE,
    )
    if not match:
        raise ValueError("Konnte package/versionCode/versionName in 'aapt2 dump badging' nicht parsen.")
    return match.group(1), match.group(2), match.group(3)


def verify_badging_and_permissions(
    aapt2: Path,
    apk_path: Path,
    expected_package: str,
    expected_version_name: str,
    expected_version_code: str,
) -> List[str]:
    errors: List[str] = []
    badging = run_aapt2(aapt2, ["dump", "badging", str(apk_path)])
    pkg, vcode, vname = parse_package_badging(badging)
    if pkg != expected_package:
        errors.append(f"{apk_path}: Unerwartete Application-ID '{pkg}' (erwartet: '{expected_package}').")
    if vcode != expected_version_code:
        errors.append(f"{apk_path}: Unerwarteter versionCode '{vcode}' (erwartet: '{expected_version_code}').")
    if vname != expected_version_name:
        errors.append(f"{apk_path}: Unerwarteter versionName '{vname}' (erwartet: '{expected_version_name}').")

    min_sdk_match = re.search(r"^(?:sdkVersion|minSdkVersion):'([^']+)'", badging, flags=re.MULTILINE)
    if not min_sdk_match or min_sdk_match.group(1) != EXPECTED_MIN_SDK:
        found = min_sdk_match.group(1) if min_sdk_match else "<fehlt>"
        errors.append(f"{apk_path}: Unerwartetes minSdkVersion '{found}' (erwartet: '{EXPECTED_MIN_SDK}').")

    target_sdk_match = re.search(r"^targetSdkVersion:'([^']+)'", badging, flags=re.MULTILINE)
    if not target_sdk_match or target_sdk_match.group(1) != EXPECTED_TARGET_SDK:
        found = target_sdk_match.group(1) if target_sdk_match else "<fehlt>"
        errors.append(f"{apk_path}: Unerwartetes targetSdkVersion '{found}' (erwartet: '{EXPECTED_TARGET_SDK}').")

    perms = run_aapt2(aapt2, ["dump", "permissions", str(apk_path)])
    allowed_perms = ALLOWED_STANDARD_PERMISSIONS | {
        f"{expected_package}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    }
    for line in perms.splitlines():
        stripped = line.strip()
        if stripped.startswith("uses-permission"):
            name_match = re.search(r"\bname='([^']+)'", stripped)
            perm_name = name_match.group(1) if name_match else None
            if perm_name not in allowed_perms:
                errors.append(f"{apk_path}: Unerwartete Berechtigung: {stripped}")

    return errors


def verify_apk_assets(
    apk_path: Path,
    expected_files: Dict[str, Path],
    photo_sha256: Dict[str, str],
) -> List[str]:
    errors: List[str] = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        names = zf.namelist()
        name_set = set(names)
        if len(name_set) != len(names):
            errors.append(f"{apk_path}: Doppelte ZIP-Einträge erkannt.")

        shared_in_apk = {n for n in name_set if n.startswith("assets/shared/")}
        expected_set = set(expected_files.keys())

        missing = sorted(expected_set - shared_in_apk)
        extra = sorted(shared_in_apk - expected_set)
        if missing:
            errors.append(f"{apk_path}: Fehlende Dateien unter assets/shared/: {missing}")
        if extra:
            errors.append(f"{apk_path}: Zusätzliche/nicht erlaubte Dateien unter assets/shared/: {extra}")

        for rel_apk in sorted(expected_set & shared_in_apk):
            apk_bytes = zf.read(rel_apk)
            apk_digest = hashlib.sha256(apk_bytes).hexdigest()
            src_digest = hashlib.sha256(expected_files[rel_apk].read_bytes()).hexdigest()
            if apk_digest != src_digest:
                errors.append(
                    f"{apk_path}: SHA-256-Abweichung bei {rel_apk} "
                    f"(APK={apk_digest[:12]}… vs shared/={src_digest[:12]}…)."
                )
            if rel_apk in photo_sha256 and apk_digest != photo_sha256[rel_apk]:
                errors.append(
                    f"{apk_path}: SHA-256-Abweichung zu photos.json bei {rel_apk} "
                    f"(APK={apk_digest[:12]}… vs photos.json={photo_sha256[rel_apk][:12]}…)."
                )

        for n in sorted(name_set):
            if not n.startswith("assets/"):
                continue
            lower = n.lower()
            if any(marker in lower for marker in FORBIDDEN_ASSET_MARKERS):
                errors.append(f"{apk_path}: Verbotenes Asset gefunden: {n}")
            if not n.startswith("assets/shared/") and n not in ALLOWED_NON_SHARED_ASSETS:
                errors.append(f"{apk_path}: Nicht auf Allowlist stehendes Asset gefunden: {n}")

    return errors


def verify_single_apk(
    aapt2: Path,
    apk_path: Path,
    expected_package: str,
    expected_version_name: str,
    expected_version_code: str,
    expected_files: Dict[str, Path],
    photo_sha256: Dict[str, str],
) -> List[str]:
    if not apk_path.is_file():
        return [f"APK-Datei fehlt: {apk_path}"]
    errors: List[str] = []
    errors.extend(
        verify_badging_and_permissions(
            aapt2=aapt2,
            apk_path=apk_path,
            expected_package=expected_package,
            expected_version_name=expected_version_name,
            expected_version_code=expected_version_code,
        )
    )
    errors.extend(verify_apk_assets(apk_path, expected_files, photo_sha256))
    return errors


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Dynamisches APK-Audit für TrainSammler Android.")
    parser.add_argument("--repo-root", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--debug-apk", type=Path, default=None)
    parser.add_argument("--release-apk", type=Path, default=None)
    parser.add_argument("--aapt2", type=str, default=None)
    args = parser.parse_args(argv)

    repo_root: Path = args.repo_root.resolve()
    debug_apk = (args.debug_apk or (repo_root / DEFAULT_DEBUG_APK_RELPATH)).resolve()
    release_apk = (args.release_apk or (repo_root / DEFAULT_RELEASE_APK_RELPATH)).resolve()
    version_props_path = repo_root / VERSION_PROPS_RELPATH
    shared_root = repo_root / "shared"

    try:
        version_name, version_code = parse_version_properties(version_props_path)
        expected_files, photo_sha256 = build_expected_shared_assets(shared_root)
        aapt2 = find_aapt2(args.aapt2)
    except Exception as exc:
        print(f"FEHLER bei Audit-Vorbereitung: {exc}", file=sys.stderr)
        return 1

    print(f"Verwende aapt2: {aapt2}")
    print(f"Erwartete Version (aus {VERSION_PROPS_RELPATH}): versionName={version_name}, versionCode={version_code}")
    print(
        f"Erwartete shared-Dateien (dynamisch aus shared/): "
        f"{len(ALLOWED_JSON_RELPATHS)} JSONs + {len(photo_sha256)} JPEGs = {len(expected_files)} Dateien"
    )

    all_errors: List[str] = []
    targets = [
        (debug_apk, DEBUG_PACKAGE_ID),
        (release_apk, RELEASE_PACKAGE_ID),
    ]
    for apk_path, pkg_id in targets:
        errs = verify_single_apk(
            aapt2=aapt2,
            apk_path=apk_path,
            expected_package=pkg_id,
            expected_version_name=version_name,
            expected_version_code=version_code,
            expected_files=expected_files,
            photo_sha256=photo_sha256,
        )
        if errs:
            all_errors.extend(errs)
        else:
            print(
                f"OK: {apk_path.name} ({pkg_id}, v{version_name} / {version_code}) "
                f"— {len(expected_files)}/{len(expected_files)} Dateien SHA-256-identisch, keine unzulässigen Berechtigungen/Assets."
            )

    if all_errors:
        print("\nAPK-Audit FEHLGESCHLAGEN:", file=sys.stderr)
        for err in all_errors:
            print(f"  - {err}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
