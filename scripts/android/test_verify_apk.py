#!/usr/bin/env python3
"""Unit- und Negativtests für scripts/android/verify_apk.py."""

from __future__ import annotations

import hashlib
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import verify_apk  # noqa: E402


def _sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


class TestVerifyApk(unittest.TestCase):
    def _create_mini_repo(self, root: Path, extra_photo: bool = False) -> tuple[Path, Path]:
        (root / "android").mkdir(parents=True)
        (root / "android/version.properties").write_text(
            "versionName=2.1.0\nversionCode=1\n", encoding="utf-8"
        )

        shared = root / "shared"
        for sub in ("catalog", "bingo", "rules", "design", "assets/trains"):
            (shared / sub).mkdir(parents=True)

        img1 = b"\xff\xd8\xff" + b"train-one" * 20
        (shared / "assets/trains/train_one.jpg").write_bytes(img1)

        photos = [
            {
                "assetName": "train_one",
                "filename": "train_one.jpg",
                "sha256": _sha256(img1),
            }
        ]
        trains = [{"catalogID": "train_one", "assetName": "train_one"}]

        if extra_photo:
            img2 = b"\xff\xd8\xff" + b"train-two" * 20
            (shared / "assets/trains/train_two.jpg").write_bytes(img2)
            photos.append(
                {
                    "assetName": "train_two",
                    "filename": "train_two.jpg",
                    "sha256": _sha256(img2),
                }
            )
            trains.append({"catalogID": "train_two", "assetName": "train_two"})

        (shared / "catalog/photos.json").write_text(json.dumps({"photos": photos}), encoding="utf-8")
        (shared / "catalog/trains.json").write_text(json.dumps({"trains": trains}), encoding="utf-8")
        (shared / "bingo/incidents.json").write_text("{}", encoding="utf-8")
        (shared / "rules/gamification.json").write_text("{}", encoding="utf-8")
        (shared / "design/tokens.json").write_text("{}", encoding="utf-8")

        return root / "android/version.properties", shared

    def _build_apk(
        self,
        apk_path: Path,
        shared_root: Path,
        omit: set[str] | None = None,
        extra_entries: dict[str, bytes] | None = None,
        corrupt_entry: str | None = None,
    ) -> Path:
        omit = omit or set()
        extra_entries = extra_entries or {}
        with zipfile.ZipFile(apk_path, "w") as zf:
            for rel in verify_apk.ALLOWED_JSON_RELPATHS:
                arc = f"assets/shared/{rel}"
                if arc not in omit:
                    data = (shared_root / rel).read_bytes()
                    if arc == corrupt_entry:
                        data += b" "
                    zf.writestr(arc, data)
            for img in (shared_root / "assets/trains").glob("*.jpg"):
                arc = f"assets/shared/assets/trains/{img.name}"
                if arc not in omit:
                    data = img.read_bytes()
                    if arc == corrupt_entry:
                        data = b"\x00" + data[1:]
                    zf.writestr(arc, data)
            for arc, data in extra_entries.items():
                zf.writestr(arc, data)
        return apk_path

    def _mock_aapt2(
        self,
        pkg: str = verify_apk.RELEASE_PACKAGE_ID,
        version_code: str = "1",
        version_name: str = "2.1.0",
        extra_perms: tuple[str, ...] | list[str] = (),
        raw_permission_lines: tuple[str, ...] | list[str] = (),
    ):
        def fake_run(_aapt2, args):
            if args[:2] == ["dump", "badging"]:
                return (
                    f"package: name='{pkg}' versionCode='{version_code}' versionName='{version_name}'\n"
                    f"sdkVersion:'26'\n"
                    f"targetSdkVersion:'36'\n"
                )
            if args[:2] == ["dump", "permissions"]:
                out = (
                    f"package: {pkg}\n"
                    f"uses-permission: name='{pkg}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'\n"
                )
                for perm in extra_perms:
                    out += f"uses-permission: name='{perm}'\n"
                for raw_line in raw_permission_lines:
                    out += f"{raw_line}\n"
                return out
            raise AssertionError(f"Unerwarteter aapt2-Aufruf: {args}")

        return mock.patch.object(verify_apk, "run_aapt2", side_effect=fake_run)

    def test_valid_apk_and_catalog_expansion_succeed(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root, extra_photo=True)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(
                root / "release.apk",
                shared,
                extra_entries={"assets/dexopt/baseline.prof": b"prof"},
            )
            self.assertEqual(len(photo_sha), 2)
            with self._mock_aapt2():
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertEqual(errs, [])

    def test_wrong_version_code_fails(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(root / "release.apk", shared)
            with self._mock_aapt2(version_code="99"):
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("versionCode" in e for e in errs))

    def test_wrong_version_name_fails(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(root / "release.apk", shared)
            with self._mock_aapt2(version_name="2.0.0"):
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("versionName" in e for e in errs))

    def test_missing_photo_fails(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(
                root / "release.apk", shared, omit={"assets/shared/assets/trains/train_one.jpg"}
            )
            with self._mock_aapt2():
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("Fehlende Dateien" in e for e in errs))

    def test_extra_jpg_fails(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(
                root / "release.apk",
                shared,
                extra_entries={"assets/shared/assets/trains/unlisted.jpg": b"\xff\xd8\xff"},
            )
            with self._mock_aapt2():
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("Zusätzliche" in e for e in errs))

    def test_sha256_mismatch_fails(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(
                root / "release.apk", shared, corrupt_entry="assets/shared/assets/trains/train_one.jpg"
            )
            with self._mock_aapt2():
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("SHA-256-Abweichung" in e for e in errs))

    def test_forbidden_asset_and_extra_permission_fail(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(
                root / "release.apk",
                shared,
                extra_entries={"assets/shared/fixtures/secret.json": b"{}", "assets/NOTES.md": b"hi"},
            )
            with self._mock_aapt2(extra_perms=("android.permission.INTERNET",)):
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"), apk, verify_apk.RELEASE_PACKAGE_ID, vname, vcode, expected, photo_sha
                )
            self.assertTrue(any("Verbotenes Asset" in e for e in errs))
            self.assertTrue(any("INTERNET" in e for e in errs))

    def test_location_permissions_allowed(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(root / "release.apk", shared)
            allowed_combos = (
                ("android.permission.ACCESS_COARSE_LOCATION",),
                ("android.permission.ACCESS_FINE_LOCATION",),
                (
                    "android.permission.ACCESS_COARSE_LOCATION",
                    "android.permission.ACCESS_FINE_LOCATION",
                ),
            )
            for perms in allowed_combos:
                with self.subTest(perms=perms):
                    with self._mock_aapt2(extra_perms=perms):
                        errs = verify_apk.verify_single_apk(
                            Path("aapt2"),
                            apk,
                            verify_apk.RELEASE_PACKAGE_ID,
                            vname,
                            vcode,
                            expected,
                            photo_sha,
                        )
                    self.assertEqual(errs, [])

    def test_forbidden_permissions_rejected(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(root / "release.apk", shared)
            forbidden = (
                "android.permission.INTERNET",
                "android.permission.CAMERA",
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.READ_MEDIA_IMAGES",
            )
            for perm in forbidden:
                with self.subTest(perm=perm):
                    with self._mock_aapt2(extra_perms=(perm,)):
                        errs = verify_apk.verify_single_apk(
                            Path("aapt2"),
                            apk,
                            verify_apk.RELEASE_PACKAGE_ID,
                            vname,
                            vcode,
                            expected,
                            photo_sha,
                        )
                    self.assertTrue(any(perm in e for e in errs))

    def test_malformed_uses_permission_rejected(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            props, shared = self._create_mini_repo(root)
            vname, vcode = verify_apk.parse_version_properties(props)
            expected, photo_sha = verify_apk.build_expected_shared_assets(shared)
            apk = self._build_apk(root / "release.apk", shared)
            with self._mock_aapt2(raw_permission_lines=("uses-permission: invalid",)):
                errs = verify_apk.verify_single_apk(
                    Path("aapt2"),
                    apk,
                    verify_apk.RELEASE_PACKAGE_ID,
                    vname,
                    vcode,
                    expected,
                    photo_sha,
                )
            self.assertTrue(any("Unerwartete Berechtigung" in e for e in errs))


if __name__ == "__main__":
    unittest.main()
