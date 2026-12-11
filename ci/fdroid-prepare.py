#!/usr/bin/env python3
"""Prepare fdroid/ for `fdroid update` from downloaded GitHub Release assets.

Usage: ci/fdroid-prepare.py <download-dir>

<download-dir> holds, per release, <appid>-<versionName>.apk and
changelog-<versionCode>.txt. This copies the APKs into fdroid/repo/, the changelogs to
fdroid/metadata/<appid>/en-US/changelogs/<versionCode>.txt, and appends Builds and
CurrentVersion/CurrentVersionCode to the (uncommitted, CI-only) metadata copy so that
fdroidserver attaches each changelog to its version ("What's new").
"""
import re
import shutil
import sys
from pathlib import Path

APP_ID = "re.giope.baresipplus.m3"
ROOT = Path(__file__).resolve().parent.parent
FDROID = ROOT / "fdroid"


def main():
    src = Path(sys.argv[1])
    repo = FDROID / "repo"
    repo.mkdir(parents=True, exist_ok=True)
    changelogs = FDROID / "metadata" / APP_ID / "en-US" / "changelogs"
    changelogs.mkdir(parents=True, exist_ok=True)

    versions = []
    for apk in sorted(src.glob(f"{APP_ID}-*.apk")):
        m = re.fullmatch(re.escape(APP_ID) + r"-(\d+\.\d+\.\d+-m3\.(\d+))\.apk", apk.name)
        if not m:
            sys.exit(f"unexpected APK name {apk.name}")
        name = m.group(1)
        cl = list(src.glob(f"changelog-*-{name}.txt"))
        if len(cl) != 1:
            sys.exit(f"expected one changelog-<versionCode>-{name}.txt for {apk.name}, found {len(cl)}")
        code = int(re.match(r"changelog-(\d+)-", cl[0].name).group(1))
        shutil.copy2(apk, repo / apk.name)
        shutil.copy2(cl[0], changelogs / f"{code}.txt")
        versions.append((code, name))
    if not versions:
        sys.exit("no APKs found")
    versions.sort()

    meta = FDROID / "metadata" / f"{APP_ID}.yml"
    text = meta.read_text()
    if "\nBuilds:" in text or "\nCurrentVersionCode:" in text:
        sys.exit("metadata already contains Builds/CurrentVersionCode; it must stay static in git")
    builds = "".join(
        f"  - versionName: {name}\n    versionCode: {code}\n    commit: custom-v{name}\n\n"
        for code, name in versions)
    text = text.replace("\nAutoUpdateMode:", "\nBuilds:\n" + builds + "AutoUpdateMode:", 1)
    code, name = versions[-1]
    text = text.rstrip("\n") + f"\nCurrentVersion: {name}\nCurrentVersionCode: {code}\n"
    meta.write_text(text)
    for code, name in versions:
        print(f"{name} ({code})")


if __name__ == "__main__":
    main()
