#!/usr/bin/env bash
set -euo pipefail
umask 077
backup=${1:?usage: restore.sh BACKUP_FILE NEW_DATA_DIRECTORY}
target=${2:?missing fresh target directory}
test "$(tar -tzf "$backup")" = 'bookstore.mv.db'
mkdir -- "$target"
trap 'rm -f -- "$target/bookstore.mv.db"; rmdir -- "$target"' EXIT
tar -xOzf "$backup" bookstore.mv.db > "$target/bookstore.mv.db"
test -s "$target/bookstore.mv.db"
trap - EXIT
