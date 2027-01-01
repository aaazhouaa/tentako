#!/usr/bin/env python3
"""Mirror the tinytranslate model packs into a GitHub release of this repository.

The app normally downloads packs from the base URL in
app/src/main/assets/tinytranslate/packs.json (a pinned commit of the model repo).
Running this script moves them to a release of your own repository instead, so the
models no longer depend on someone else's repository layout.

What it does:
  1. reads the pack list from packs.json
  2. downloads every file from the current baseUrl into a local folder
  3. creates a release and uploads the files as assets (needs the `gh` CLI, logged in)
  4. rewrites packs.json to point at the release

Usage:
  scripts/publish-models.py --repo <owner/name> --tag models-v1 [--out DIR] [--dry-run]

Requires: python3, and `gh` for the upload step. About 1.4 GB of traffic and disk.

After a format change upstream: the release tag stays, so add a new tag (models-v2)
and a packs.json with the new packFormat. Old app versions then report an outdated
engine instead of downloading files they cannot read.
"""

import argparse
import json
import shutil
import subprocess
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = ROOT / "app/src/main/assets/tinytranslate/packs.json"


def load_manifest() -> dict:
    with MANIFEST.open(encoding="utf-8") as f:
        return json.load(f)


def pack_files(manifest: dict) -> list[dict]:
    """Every downloadable file, without duplicates (a language's emb pack is shared)."""
    files = [manifest["core"]]
    for language in manifest["languages"]:
        files.extend([language["emb"], language["encoder"], language["decoder"]])
    seen, unique = set(), []
    for entry in files:
        if entry["file"] not in seen:
            seen.add(entry["file"])
            unique.append(entry)
    return unique


def download(url: str, target: Path, expected: int) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.is_file() and target.stat().st_size == expected:
        return
    tmp = target.with_suffix(target.suffix + ".part")
    with urllib.request.urlopen(url, timeout=120) as response, tmp.open("wb") as out:
        shutil.copyfileobj(response, out, length=1 << 20)
    size = tmp.stat().st_size
    if size != expected:
        tmp.unlink()
        raise SystemExit(f"{url}: got {size} bytes, catalog says {expected}")
    tmp.rename(target)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--repo", required=True, help="owner/name of THIS repository, e.g. aaazhouaa/tentako")
    parser.add_argument("--tag", default="models-v1", help="release tag to create (default: models-v1)")
    parser.add_argument("--out", default=str(ROOT / "build/tinytranslate-models"), help="download folder")
    parser.add_argument("--jobs", type=int, default=4, help="parallel downloads (default: 4)")
    parser.add_argument("--dry-run", action="store_true", help="download and rewrite packs.json, skip the upload")
    args = parser.parse_args()

    manifest = load_manifest()
    files = pack_files(manifest)
    total_mb = sum(f["bytes"] for f in files) / 1e6
    print(f"{len(files)} files, {total_mb:.0f} MB from {manifest['baseUrl']}")

    out = Path(args.out)
    with ThreadPoolExecutor(max_workers=args.jobs) as pool:
        futures = []
        for index, entry in enumerate(files, 1):
            url = f"{manifest['baseUrl']}/{entry['file']}"
            futures.append(pool.submit(download, url, out / entry["file"], entry["bytes"]))
            if index % 20 == 0:
                print(f"  downloading {index}/{len(files)}")
        for future in futures:
            future.result()
    print(f"downloaded to {out}")

    if not args.dry_run:
        subprocess.run(
            ["gh", "release", "create", args.tag, "--repo", args.repo,
             "--title", f"Models {args.tag}", "--notes", "tinytranslate language packs"],
            check=True,
        )
        # gh takes assets as arguments, and a command line has a length limit: upload in batches
        names = [f["file"] for f in files]
        for start in range(0, len(names), 50):
            batch = [str(out / name) for name in names[start:start + 50]]
            print(f"  uploading {start + len(batch)}/{len(names)}")
            subprocess.run(["gh", "release", "upload", args.tag, "--repo", args.repo, "--clobber", *batch], check=True)

    base = f"https://github.com/{args.repo}/releases/download/{args.tag}"
    manifest["baseUrl"] = base
    with MANIFEST.open("w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=1)
        f.write("\n")
    print(f"packs.json now points at {base}")
    if args.dry_run:
        print("dry run: nothing uploaded")
    return 0


if __name__ == "__main__":
    sys.exit(main())
