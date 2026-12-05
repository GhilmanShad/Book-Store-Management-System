#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
build=$(mktemp -d)
trap 'rm -rf -- "$build"' EXIT
compiler=(javac --release 17)
if ! command -v javac >/dev/null; then
    compiler=(java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -Xlint:-options)
fi
"${compiler[@]}" -d "$build" source/src/main/java/pk/bookstore/Rules.java tests/{RulesCheck,PasswordPolicyCheck}.java
java -cp "$build" pk.bookstore.RulesCheck
java -cp "$build" pk.bookstore.PasswordPolicyCheck baseline > "$build/before"
java -cp "$build" pk.bookstore.PasswordPolicyCheck > "$build/after"
cmp "$build/before" "$build/after"
cat "$build/after"
python3 tests/check_inventory_sql.py
python3 tests/check_supplier_migration.py
bash tests/backup-check.sh
