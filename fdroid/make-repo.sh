#!/usr/bin/env bash
# Build / refresh the Obscura F-Droid repo from one or more release APKs.
#
# Secrets come from the environment each run — nothing is stored in this repo.
# Simplest setup: reuse your existing Cyber Noir keystore as the index key.
#
#   export FDROID_KEYSTORE=/path/to/cybernoir.jks
#   export FDROID_KEY_ALIAS=CYBERNOI
#   export FDROID_KEYSTORE_PASS=********
#   export FDROID_KEY_PASS=********
#   ./make-repo.sh ~/Downloads/cybernoir-cn-v1.26.0-arm64-v8a.apk
#
# After it runs, deploy the ./repo directory to your host so it is served at:
#   <your-host>/fdroid/repo
# Users then add that URL (the part ending in /fdroid/repo) in F-Droid / Obtainium.

set -euo pipefail
cd "$(dirname "$0")"

if ! command -v fdroid >/dev/null 2>&1; then
  echo "fdroidserver not found."
  echo "Install it (no root):  pipx install fdroidserver   # or: pip install --user fdroidserver"
  exit 1
fi

: "${FDROID_KEYSTORE:?set FDROID_KEYSTORE to your repo signing keystore path}"
: "${FDROID_KEY_ALIAS:?set FDROID_KEY_ALIAS (e.g. CYBERNOI)}"
: "${FDROID_KEYSTORE_PASS:?set FDROID_KEYSTORE_PASS}"
: "${FDROID_KEY_PASS:?set FDROID_KEY_PASS}"

if [ "$#" -lt 1 ]; then
  echo "Usage: ./make-repo.sh <apk> [more-apks...]"
  echo "Pass the signed release APK(s) you want to publish."
  exit 1
fi

mkdir -p repo metadata
for apk in "$@"; do
  [ -f "$apk" ] || { echo "No such APK: $apk"; exit 1; }
  cp -f "$apk" repo/
  echo "staged: $(basename "$apk")"
done

# Generates repo/index-v2.json (+ legacy index), signs it, and refreshes metadata.
fdroid update --pretty --create-metadata

# Emit repo/latest.json for the in-app updater (points UPDATE_MANIFEST_URL at
# <repo_url>/latest.json). Derived from the signed index so versionCode is exact.
REPO_URL="$(sed -n 's/^repo_url:[[:space:]]*"\{0,1\}\([^"]*\)"\{0,1\}.*/\1/p' config.yml | head -1)"
python3 - "$REPO_URL" <<'PY' || echo "NOTE: could not auto-build latest.json — create repo/latest.json manually."
import json, sys
base = sys.argv[1].rstrip("/")
idx = json.load(open("repo/index-v2.json"))
vers = idx["packages"]["chat.cybernoir.app"]["versions"]
newest = max(vers.values(), key=lambda v: v["manifest"]["versionCode"])
m = newest["manifest"]
apk = newest["file"]["name"].lstrip("/")
out = {"versionCode": m["versionCode"], "versionName": m.get("versionName", ""), "url": f"{base}/{apk}", "notes": ""}
json.dump(out, open("repo/latest.json", "w"), indent=2)
print("latest.json ->", out)
PY

echo
echo "Repo built. Deploy the whole 'repo/' directory to your host at <host>/fdroid/repo"
echo "Add in F-Droid/Obtainium:  <host>/fdroid/repo"
echo "In-app updater manifest:   <host>/fdroid/repo/latest.json"
echo "(set that URL as UPDATE_MANIFEST_URL in CyberNoirUpdater.kt)"
