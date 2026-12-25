#!/usr/bin/env python3
"""Fetch and optimize verified Wikimedia Commons train photos for TrainSammler v2.1."""

import io
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path
from PIL import Image

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent

USER_AGENT = "TrainSammlerApp/2.1 (https://github.com/Amon-n/TrainSammler; info@trainsammler.de)"
TARGET_WIDTH = 1200
JPEG_QUALITY = 82
ASSETS_DIR = str(REPO_ROOT / "ios" / "Assets.xcassets")
META_OUTPUT = str(SCRIPT_DIR / "v2_1_metadata.json")

IMAGES = [
    # Split / corrected BR 423 main view (existing et_423.jpg actually shows DB 140 423-5)
    {
        "asset": "s_bahn_br423",
        "file": "File:423 263 Köln Hohenzollernbrücke 2016-04-16-01.JPG",
        "train": "S-Bahn BR 423",
        "label": "S-Bahn BR 423 (Hauptansicht)",
        "description": "Vierteiliger S-Bahn-Triebzug der Baureihe 423 mit markanter Front und drei Doppelschwenkschiebetüren je Wagenseite.",
        "category": "S-Bahn",
    },
    # 1. BR 430 (split from BR 423 / 430)
    {
        "asset": "s_bahn_br430",
        "file": "File:DB430 001 Rosensteinbrücke 2019.jpg",
        "train": "S-Bahn BR 430",
        "label": "S-Bahn BR 430 (Stuttgart)",
        "description": "Triebzug 430 001 der S-Bahn Stuttgart mit der eigenständigen, modernisierten Frontpartie und LED-Spitzensignal.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br430_rheinmain",
        "file": "File:DB 430 140 Frankfurt Gateway Gardens 2001241242.jpg",
        "train": "S-Bahn BR 430",
        "label": "S-Bahn BR 430 (Rhein-Main)",
        "description": "Baureihe 430 im S-Bahn-Netz Rhein-Main mit charakteristischer schwarzer Frontmaske.",
        "category": "S-Bahn",
    },
    # 2. BR 642 Siemens Desiro Classic
    {
        "asset": "desiro_classic_642",
        "file": "File:02-11 Bf Le-Hl Flughafen, 642 181.jpg",
        "train": "Siemens Desiro Classic (BR 642)",
        "label": "Desiro Classic (Hauptansicht)",
        "description": "Zweiteiliger Dieseltriebzug der Baureihe 642 mit Jakobs-Drehgestell und großzügiger Frontscheibe.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "desiro_classic_642_front",
        "file": "File:11.05.14 Zittau 642.037 (14050052368).jpg",
        "train": "Siemens Desiro Classic (BR 642)",
        "label": "BR 642 im Regionalverkehr",
        "description": "Siemens Desiro Classic (642 037) im Einsatz auf einer nicht elektrifizierten Nebenbahn.",
        "category": "Regionalverkehr",
    },
    # 3. BR 650 Stadler Regio-Shuttle RS1
    {
        "asset": "regio_shuttle_650",
        "file": "File:Stadler Regio-Shuttle als DB-Baureihe 650 in Radolfzell.jpg",
        "train": "Stadler Regio-Shuttle RS1 (BR 650)",
        "label": "Regio-Shuttle RS1 (Hauptansicht)",
        "description": "Einteiliger Dieseltriebwagen mit den unverwechselbaren trapezförmigen Seitenfenstern.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "regio_shuttle_650_side",
        "file": "File:DB650 003 Tübingen 2020.jpg",
        "train": "Stadler Regio-Shuttle RS1 (BR 650)",
        "label": "BR 650 in Tübingen",
        "description": "Kompakter Regio-Shuttle RS1 der Baureihe 650 mit Niederflureinstieg zwischen den Drehgestellen.",
        "category": "Regionalverkehr",
    },
    # 4. BR 643 / 644 Bombardier Talent
    {
        "asset": "talent_643",
        "file": "File:DB 643 002-9 p1.JPG",
        "train": "Bombardier Talent (BR 643 / 644)",
        "label": "Bombardier Talent (Hauptansicht)",
        "description": "Erste Generation des Talent-Triebzugs mit der charakteristischen runden Frontpartie.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "talent_643_side",
        "file": "File:643-504 am 28.03.2011 in Landau.jpg",
        "train": "Bombardier Talent (BR 643 / 644)",
        "label": "BR 643 im Regionaldienst",
        "description": "Diesel-Triebzug der Baureihe 643 mit Jakobs-Drehgestellen und flachem Niederflurbereich.",
        "category": "Regionalverkehr",
    },
    # 5. BR 146 + Dosto
    {
        "asset": "dosto_br146",
        "file": "File:Mehrhoog DB 146 261 Doppelstock Testfahrt (38849727515).jpg",
        "train": "Doppelstockzug (BR 146)",
        "label": "BR 146 vor Doppelstockwagen",
        "description": "Verkehrsrote TRAXX-Schnellzuglokomotive der Baureihe 146 mit klassischem Doppelstock-Wendezug.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "dosto_br146_regio",
        "file": "File:146 118 mit Regionalbahn im Haltepunkt Darmstadt Süd.jpg",
        "train": "Doppelstockzug (BR 146)",
        "label": "BR 146.1 im Regionalverkehr",
        "description": "Baureihe 146.1 mit Doppelstockwagen im planmäßigen Regionalbahn-Einsatz.",
        "category": "Regionalverkehr",
    },
    # 6. BR 0445 Stadler KISS (Regio)
    {
        "asset": "stadler_kiss_regio",
        "file": "File:20230709 DB Regio 445119.jpg",
        "train": "Stadler KISS Regio (BR 0445)",
        "label": "Stadler KISS (DB Regio)",
        "description": "Doppelstock-Triebzug Stadler KISS der Baureihe 0445 im Regionalexpress-Verkehr.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "stadler_kiss_regio_odeg",
        "file": "File:13-12-07-schwerin-by-RalfR-01.jpg",
        "train": "Stadler KISS Regio (BR 0445)",
        "label": "Stadler KISS (ODEG)",
        "description": "Vierteiliger Stadler KISS der ODEG im charakteristischen grün-gelben Landesdesign.",
        "category": "Regionalverkehr",
    },
    # 7. BR 554 Alstom Coradia iLint
    {
        "asset": "coradia_ilint",
        "file": "File:LR25 RMV iLINT Frankfurt Hbf.jpg",
        "train": "Alstom Coradia iLint (BR 554)",
        "label": "Coradia iLint (Wasserstoffzug)",
        "description": "Wasserstoff-Triebzug mit Brennstoffzellen-Antrieb (BR 554) im RMV-Einsatz in Frankfurt Hbf.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "coradia_ilint_side",
        "file": "File:Coradia iLint Velim.jpg",
        "train": "Alstom Coradia iLint (BR 554)",
        "label": "Coradia iLint Seitenansicht",
        "description": "Typische Wasserstofftanks und Brennstoffzellen-Aggregate auf dem Dach des Coradia iLint (BR 554).",
        "category": "Regionalverkehr",
    },
    # 8. BR 563 Siemens Mireo Plus B
    {
        "asset": "mireo_plus_b",
        "file": "File:J42 582 Bf Leipzig Hbf, 563 205.jpg",
        "train": "Siemens Mireo Plus B (BR 563)",
        "label": "Mireo Plus B (Hauptansicht)",
        "description": "Batterie-elektrischer Leichtbautriebzug der Baureihe 563 mit Unterflur-Akkumulatoren.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "mireo_plus_b_front",
        "file": "File:J42 583 Bf Leipzig Hbf, 563 205.jpg",
        "train": "Siemens Mireo Plus B (BR 563)",
        "label": "BR 563 Front & Dachausrüstung",
        "description": "Windschnittige Mireo-Kopfform mit Stromabnehmer für das Nachladen unter Oberleitung.",
        "category": "Regionalverkehr",
    },
    # 9. BR 526 Stadler FLIRT Akku
    {
        "asset": "flirt_akku",
        "file": "File:6526 005 Kaiserslautern 20.09.2025.jpg",
        "train": "Stadler FLIRT Akku (BR 526)",
        "label": "FLIRT Akku (Hauptansicht)",
        "description": "Batterie-elektrischer Stadler FLIRT Akku (BR 526) mit Dachbatteriemodulen.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "flirt_akku_platform",
        "file": "File:2026-10-15 Stadler FLIRT Akku in Karlsruhe Hbf Track 101 (Z5-11379E) by Achim Lammerts.jpg",
        "train": "Stadler FLIRT Akku (BR 526)",
        "label": "FLIRT Akku am Bahnsteig",
        "description": "Zweiteiliger FLIRT Akku beim Laden unter der Oberleitung im Bahnhof.",
        "category": "Regionalverkehr",
    },
    # 10. BR 628 / 928
    {
        "asset": "br_628",
        "file": "File:1994 01 22 VT 628 241-2 Donaueschingen.jpg",
        "train": "BR 628 / 928",
        "label": "BR 628.2 (Klassische Lackierung)",
        "description": "Der legendäre Dieseltriebwagen BR 628/928, jahrzehntelang Symbol ländlicher Nebenbahnen.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "br_628_red",
        "file": "File:2025-09-12 D500-0618 Achim-Lammerts Wörth-Bahnhof-Bahnsteige-928-916.jpg",
        "train": "BR 628 / 928",
        "label": "BR 928 Steuerwagen",
        "description": "Steuerwagen der Baureihe 928 im modernen Streckeneinsatz.",
        "category": "Regionalverkehr",
    },
    # 11. BR 460 Siemens Desiro ML
    {
        "asset": "desiro_ml_460",
        "file": "File:460 001-1 (Siemens Desiro Mainline) Köln-Deutz 2015-10-05.JPG",
        "train": "Siemens Desiro ML (BR 460)",
        "label": "Desiro ML (MittelrheinBahn)",
        "description": "Dreiteiliger elektrischer Triebzug der Baureihe 460 im charakteristischen Trans-Regio-Design.",
        "category": "Regionalverkehr",
    },
    {
        "asset": "desiro_ml_460_mainz",
        "file": "File:Transregio 460 003-7 Mainz Hbf 050913.jpg",
        "train": "Siemens Desiro ML (BR 460)",
        "label": "Desiro ML in Mainz Hbf",
        "description": "Einzelwagen mit Drehgestellen (keine Jakobs-Drehgestelle) – typisches Merkmal des Desiro ML.",
        "category": "Regionalverkehr",
    },
    # 12. S-Bahn Berlin BR 481
    {
        "asset": "s_bahn_br481",
        "file": "File:2025-09-06, S-Bahn BR 481 approaching Berlin Hbf.jpg",
        "train": "S-Bahn Berlin (BR 481)",
        "label": "S-Bahn Berlin BR 481",
        "description": "Das klassische Rückgrat der Berliner S-Bahn in den traditionellen Farben Ocker und Rot bei der Einfahrt nach Berlin Hbf.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br481_mod",
        "file": "File:100 Jahre Berliner S-Bahn (Hbf, 2024).jpg",
        "train": "S-Bahn Berlin (BR 481)",
        "label": "BR 481 (Modernisiert)",
        "description": "Modernisierte Ausführung der Baureihe 481/482 mit Stromschienenantrieb.",
        "category": "S-Bahn",
    },
    # 13. S-Bahn Berlin BR 483 / 484
    {
        "asset": "s_bahn_br483",
        "file": "File:Baureihe 483-484 der S-Bahn Berlin.jpg",
        "train": "S-Bahn Berlin (BR 483/484)",
        "label": "BR 483/484 (Hauptansicht)",
        "description": "Neueste Generation der Berliner S-Bahn von Stadler/Siemens mit LED-Lichtband und schwarzer Maske.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br483_s45",
        "file": "File:Bahnhof Berlin-Südkreuz - Einfahrende S41 (2025).jpg",
        "train": "S-Bahn Berlin (BR 483/484)",
        "label": "BR 483/484 (Ringbahn S41)",
        "description": "Berliner Stromschienen-Triebzug im modernen Stadler-Design bei der Einfahrt in Südkreuz.",
        "category": "S-Bahn",
    },
    # 14. S-Bahn Hamburg BR 474
    {
        "asset": "s_bahn_br474",
        "file": "File:Baureihe 474 auf S 1 HH Wandsbeker Chaussee.jpg",
        "train": "S-Bahn Hamburg (BR 474)",
        "label": "S-Bahn Hamburg BR 474",
        "description": "Dreiteiliger Gleichstrom-Triebzug der Hamburger S-Bahn mit seitlicher Stromschienen-Aufnahme.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br474_dammtor",
        "file": "File:BR 474 Doppeltraktion im Haltepunkt Hamburg-Dammtor.jpg",
        "train": "S-Bahn Hamburg (BR 474)",
        "label": "BR 474 Doppeltraktion",
        "description": "Vollzug aus zwei BR 474 im historischen Bahnhof Hamburg-Dammtor.",
        "category": "S-Bahn",
    },
    # 15. S-Bahn Hamburg BR 490
    {
        "asset": "s_bahn_br490",
        "file": "File:490 002 am Hamburger Hauptbahnhof.jpg",
        "train": "S-Bahn Hamburg (BR 490)",
        "label": "S-Bahn Hamburg BR 490",
        "description": "Modernste Generation der Hamburger S-Bahn von Bombardier/Alstom mit flacher, markanter Front.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br490_harburg",
        "file": "File:DB 490117 Near Harburg.jpg",
        "train": "S-Bahn Hamburg (BR 490)",
        "label": "BR 490 auf freier Strecke",
        "description": "Zweisystemvariante BR 490.1 (mit zusätzlichem Dachstromabnehmer) nahe Hamburg-Harburg.",
        "category": "S-Bahn",
    },
    # 16. S-Bahn Klassiker BR 420
    {
        "asset": "s_bahn_br420",
        "file": "File:420 426-9 Köln Hauptbahnhof 2015-12-28.jpg",
        "train": "S-Bahn Klassiker (BR 420)",
        "label": "BR 420 (S-Bahn Köln)",
        "description": "Der legendäre „Olympia-Triebzug“ von 1972 mit vier Taschenschiebetüren pro Wagenseite.",
        "category": "S-Bahn",
    },
    {
        "asset": "s_bahn_br420_munich",
        "file": "File:420 in Neubiberg.jpg",
        "train": "S-Bahn Klassiker (BR 420)",
        "label": "BR 420 (S-Bahn München)",
        "description": "Klassiker der Baureihe 420 im Münchner S-Bahn-Netz.",
        "category": "S-Bahn",
    },
]


def is_license_allowed(lic: str) -> bool:
    low = (lic or "").lower().strip()
    if not low:
        return False
    if "nc" in low or "nd" in low or "non-commercial" in low or "noderiv" in low:
        return False
    allowed_tokens = ["cc by-sa", "cc-by-sa", "cc by ", "cc-by-", "cc by", "cc0", "public domain", "pd-"]
    return any(tok in low for tok in allowed_tokens)


def normalize_license(lic: str) -> str:
    clean = " ".join((lic or "").split())
    low = clean.lower()
    if low == "cc0":
        return "CC0 1.0"
    if "public domain" in low:
        return "Public Domain"
    return clean


def batch_fetch_metadata(titles: list[str]) -> dict:
    results = {}
    chunk_size = 15
    for i in range(0, len(titles), chunk_size):
        chunk = titles[i:i + chunk_size]
        params = {
            "action": "query",
            "titles": "|".join(chunk),
            "prop": "imageinfo",
            "iiprop": "url|size|mime|extmetadata",
            "iiurlwidth": str(TARGET_WIDTH),
            "format": "json",
        }
        url = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(params)
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(req, timeout=25) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        pages = data.get("query", {}).get("pages", {})
        for page in pages.values():
            title = page.get("title")
            ii = page.get("imageinfo", [None])[0]
            if not title or not ii:
                continue
            meta = ii.get("extmetadata", {})
            raw_artist = meta.get("Artist", {}).get("value", "")
            clean_artist = " ".join(re.sub(r"<[^>]+>", "", raw_artist).split())
            clean_artist = "".join(c for c in clean_artist if c.isprintable()).strip()
            raw_lic = meta.get("LicenseShortName", {}).get("value", "")
            lic_url = meta.get("LicenseUrl", {}).get("value", "")
            thumb_url = ii.get("thumburl") or ii.get("url")
            # Build canonical Commons URL
            canonical_title = title.replace(" ", "_")
            commons_url = f"https://commons.wikimedia.org/wiki/{urllib.parse.quote(canonical_title, safe=':/()%,-._')}"
            results[title] = {
                "title": title,
                "thumb_url": thumb_url,
                "orig_url": ii.get("url"),
                "mime": ii.get("mime"),
                "width": ii.get("width"),
                "height": ii.get("height"),
                "artist": clean_artist or "Wikimedia Commons",
                "license": normalize_license(raw_lic),
                "raw_license": raw_lic,
                "license_url": lic_url,
                "commons_url": commons_url,
            }
        time.sleep(0.5)
    return results


def download_and_optimize(url: str, target_path: str) -> tuple[bool, str]:
    tmp_path = target_path + ".tmp"
    try:
        cmd = ["curl", "-sS", "-L", "--fail", "--max-time", "30", "-A", USER_AGENT, url, "-o", tmp_path]
        subprocess.run(cmd, check=True)
        with open(tmp_path, "rb") as f:
            data = f.read()
        if len(data) < 15000:
            return False, f"File too small ({len(data)} bytes)"
        if data[:3] != b"\xff\xd8\xff":
            if b"<!DOCTYPE" in data[:120] or b"<html" in data[:120].lower():
                return False, "Received HTML error page instead of JPEG"
        img = Image.open(io.BytesIO(data)).convert("RGB")
        w, h = img.size
        if w > TARGET_WIDTH:
            new_h = int(round(h * (TARGET_WIDTH / w)))
            img = img.resize((TARGET_WIDTH, new_h), Image.Resampling.LANCZOS)
        img.save(target_path, format="JPEG", quality=JPEG_QUALITY, optimize=True, progressive=True)
        return True, f"{img.size[0]}x{img.size[1]}, {os.path.getsize(target_path) // 1024} KB"
    except Exception as exc:
        return False, str(exc)
    finally:
        if os.path.exists(tmp_path):
            os.remove(tmp_path)


def main() -> int:
    os.makedirs(ASSETS_DIR, exist_ok=True)
    only_assets = set(sys.argv[1:]) if len(sys.argv) > 1 else None
    existing_meta = {}
    if only_assets and os.path.exists(META_OUTPUT):
        with open(META_OUTPUT, "r", encoding="utf-8") as f:
            for row in json.load(f):
                existing_meta[row["asset"]] = row

    targets = [item for item in IMAGES if not only_assets or item["asset"] in only_assets]
    titles = [item["file"] for item in targets]
    print(f"Fetching Wikimedia Commons metadata for {len(titles)} files...")
    meta_map = batch_fetch_metadata(titles)
    print(f"Received metadata for {len(meta_map)} files.")

    output_by_asset = dict(existing_meta)
    failures = []

    for idx, item in enumerate(targets, 1):
        asset = item["asset"]
        title = item["file"]
        meta = meta_map.get(title)
        if not meta:
            failures.append((asset, f"Missing metadata for {title}"))
            print(f"[{idx}/{len(targets)}] FAIL {asset}: missing metadata for {title}")
            continue
        if not is_license_allowed(meta["raw_license"]):
            failures.append((asset, f"Disallowed license: {meta['raw_license']}"))
            print(f"[{idx}/{len(targets)}] FAIL {asset}: disallowed license '{meta['raw_license']}'")
            continue

        img_dir = os.path.join(ASSETS_DIR, f"{asset}.imageset")
        os.makedirs(img_dir, exist_ok=True)
        img_filename = f"{asset}.jpg"
        target_path = os.path.join(img_dir, img_filename)

        print(f"[{idx}/{len(targets)}] Downloading {asset} ({meta['license']} | {meta['artist'][:40]})...")
        ok, detail = download_and_optimize(meta["thumb_url"], target_path)
        if not ok:
            failures.append((asset, detail))
            print(f"  FAIL: {detail}")
            continue

        contents = {
            "images": [{"filename": img_filename, "idiom": "universal"}],
            "info": {"author": "xcode", "version": 1},
        }
        with open(os.path.join(img_dir, "Contents.json"), "w", encoding="utf-8") as f:
            json.dump(contents, f, indent=2)
            f.write("\n")

        print(f"  OK ({detail})")
        output_by_asset[asset] = {
            "asset": asset,
            "file": title,
            "train": item["train"],
            "label": item["label"],
            "description": item["description"],
            "category": item["category"],
            "artist": meta["artist"],
            "license": meta["license"],
            "license_url": meta["license_url"],
            "commons_url": meta["commons_url"],
        }
        time.sleep(0.3)

    ordered_meta = [output_by_asset[item["asset"]] for item in IMAGES if item["asset"] in output_by_asset]
    with open(META_OUTPUT, "w", encoding="utf-8") as f:
        json.dump(ordered_meta, f, indent=2, ensure_ascii=False)
        f.write("\n")

    print(f"\nDone: {len(ordered_meta)}/{len(IMAGES)} images in metadata. Metadata: {META_OUTPUT}")
    if failures:
        print("Failures:")
        for asset, msg in failures:
            print(f"  - {asset}: {msg}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
