#!/usr/bin/env bash
set -euo pipefail
umask 077
dbdir=${1:?usage: backup.sh SOURCE_DIRECTORY BACKUP_FILE}
dest=${2:?missing backup filename}
test -s "$dbdir/data/bookstore.mv.db"
tmp=$(mktemp -- "$(dirname -- "$dest")/.bookstore-backup-XXXXXX")
trap 'rm -f -- "$tmp"' EXIT
tar -czf "$tmp" -C "$dbdir/data" bookstore.mv.db
tar -tzf "$tmp" > /dev/null
ln -T -- "$tmp" "$dest"
