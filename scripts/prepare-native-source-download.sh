#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
vendor_makefile="$project_dir/libbaresip-android/Makefile"

# The upstream 'download-sources' target clones moving branches and immediately
# applies its own compatibility patches. As the branches advance, those patches
# can fail BEFORE scripts/pin-native-dependencies.sh gets to pin working commits.
# Only suppress patch application in the download recipe; pin-native-dependencies
# will apply both patches after checkout of the exact tested source revisions.
python3 - "$vendor_makefile" <<'PY'
from pathlib import Path
import sys
path = Path(sys.argv[1])
content = path.read_text()
needle = (
    "\tpatch -d g7221 -p1 < g7221-patch\n"
    "\tpatch -d re -p1 < re-patch\n"
)
if content.count(needle) != 1:
    raise SystemExit("Unexpected upstream native download recipe: refusing to modify it")
path.write_text(content.replace(needle, "", 1))
print("Native source download will pin revisions before applying vendor patches.")
PY
