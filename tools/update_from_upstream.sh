#!/usr/bin/env bash
# Pull a new upstream release into this fork and show what still needs English.
#
#   tools/update_from_upstream.sh          # merge + coverage report
#   tools/update_from_upstream.sh --build   # ... and build the APK if coverage is complete
#
# The upstream tree is never edited here, so the merge brings their changes as-is and the
# only work left is translating the strings they added or reworded.
set -euo pipefail

cd "$(dirname "$0")/.."
BUILD=0
[[ "${1:-}" == "--build" ]] && BUILD=1

git remote get-url upstream >/dev/null 2>&1 || \
  git remote add upstream https://github.com/f1rzen-n/LenovoMotorolovichY70

echo "== fetching upstream"
git fetch --quiet upstream main
BEFORE=$(git rev-parse --short HEAD)

echo "== merging upstream/main"
if git merge --no-edit upstream/main >/dev/null 2>&1; then
  [[ "$(git rev-parse --short HEAD)" == "$BEFORE" ]] \
    && echo "   already up to date ($BEFORE)" \
    || echo "   merged: $BEFORE -> $(git rev-parse --short HEAD)"
else
  echo "   CONFLICT — resolve it, then rerun this script:" >&2
  git status --short | sed 's/^/     /' >&2
  exit 1
fi

echo "== checking translation coverage"
if python3 tools/apply_translations.py; then
  echo
  echo "All strings translated. Add the new entries to translation/en.json if you want to"
  echo "adjust wording, then build with: python3 tools/build_en.py"
else
  echo
  echo "Add the strings listed above to translation/en.json (Russian text as the key,"
  echo "English as the value), then rerun this script."
  exit 1
fi

if [[ $BUILD -eq 1 ]]; then
  echo "== building"
  python3 tools/build_en.py
fi
