#!/usr/bin/env bash
# Prints name= and code= for a release tag: v1.2.3 or v1.2.3-rc4.
# code = MAJOR*1000000 + MINOR*10000 + PATCH*100 + rc number (99 for a final release), so rc1 < final < next patch.
set -euo pipefail
tag=${1:-}
if ! [[ "$tag" =~ ^v(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)(-rc([1-9][0-9]?))?$ ]] || [ "${BASH_REMATCH[5]}" = 99 ]; then
  echo "Tag '$tag' must look like v1.2.3 or v1.2.3-rc1 (minor and patch up to 99, rc up to 98)" >&2
  exit 1
fi
echo "name=${tag#v}"
echo "code=$((BASH_REMATCH[1] * 1000000 + BASH_REMATCH[2] * 10000 + BASH_REMATCH[3] * 100 + ${BASH_REMATCH[5]:-99}))"
