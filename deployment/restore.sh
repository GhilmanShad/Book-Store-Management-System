#!/usr/bin/env bash
set -euo pipefail
backup=${1:?usage: restore.sh BACKUP_FILE NEW_DATA_DIRECTORY}
target=${2:?missing fresh target directory}
test "$(tar -tzf "$backup")" = 'bookstore.mv.db'
mkdir "$target"
tar -xOzf "$backup" bookstore.mv.db > "$target/bookstore.mv.db"
test -s "$target/bookstore.mv.db"
