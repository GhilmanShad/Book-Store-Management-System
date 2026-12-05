#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/source/data"
printf 'archive fixture\0with binary bytes\377' > "$tmp/source/data/bookstore.mv.db"
deployment/backup.sh "$tmp/source" "$tmp/backup.tgz"
deployment/restore.sh "$tmp/backup.tgz" "$tmp/restored"
cmp "$tmp/source/data/bookstore.mv.db" "$tmp/restored/bookstore.mv.db"
echo 'PASS archive round-trip (binary fixture)'
if deployment/backup.sh "$tmp/source" "$tmp/backup.tgz" 2>/dev/null; then exit 1; fi
echo 'PASS existing backup is preserved'
if deployment/restore.sh "$tmp/backup.tgz" "$tmp/restored" 2>/dev/null; then exit 1; fi
echo 'PASS existing restore destination is preserved'
head -c 10 "$tmp/backup.tgz" > "$tmp/truncated"
if deployment/restore.sh "$tmp/truncated" "$tmp/broken" 2>/dev/null; then exit 1; fi
test ! -e "$tmp/broken"
echo 'PASS truncated archive rejected'
