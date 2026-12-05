#!/usr/bin/env bash
set -euo pipefail
# Stop the application first. Use the source directory as the first argument.
dbdir=${1:?usage: backup.sh SOURCE_DIRECTORY BACKUP_FILE}
dest=${2:?missing backup filename}
test -s "$dbdir/data/bookstore.mv.db"
( set -C; tar -cz -C "$dbdir/data" bookstore.mv.db > "$dest" )
