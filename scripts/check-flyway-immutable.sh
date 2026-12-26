#!/usr/bin/env bash
# Ensure merged Flyway V*.sql migrations are immutable.
# Exempts only the one-time pre-baseline repair of V3 (ascending unclaimed index)
# and V4 (order 1012 same-store dish fix) from commit d83c3e2.
set -euo pipefail

base_ref="${1:-}"
if [ -z "$base_ref" ]; then
  exit 0
fi

v3_path="backend/src/main/resources/db/migration/V3__create_indexes.sql"
v4_path="backend/src/main/resources/db/migration/V4__seed_data.sql"
v3_pre_baseline="b7380ba6b90b860409baa0404712b52403a877e8"
v3_baseline="513b4957d724874397a2dee962d7329a924932ff"
v4_pre_baseline="d9790e024dba2acc13ea75ae874caa13e7108534"
v4_baseline="1f8d29e4b46f45d4af10ebaaf03036ae7ef2c88a"

violations=()
while IFS=$'\t' read -r change path rest; do
  [ -n "$change" ] || continue
  if [ "$change" = "M" ] && [ "$path" = "$v3_path" ]; then
    old_sha=$(git rev-parse "${base_ref}:${v3_path}" 2>/dev/null || true)
    new_sha=$(git hash-object "$v3_path" 2>/dev/null || true)
    if [ "$old_sha" = "$v3_pre_baseline" ] && [ "$new_sha" = "$v3_baseline" ]; then
      continue
    fi
  fi
  if [ "$change" = "M" ] && [ "$path" = "$v4_path" ]; then
    old_sha=$(git rev-parse "${base_ref}:${v4_path}" 2>/dev/null || true)
    new_sha=$(git hash-object "$v4_path" 2>/dev/null || true)
    if [ "$old_sha" = "$v4_pre_baseline" ] && [ "$new_sha" = "$v4_baseline" ]; then
      continue
    fi
  fi
  violations+=("${change}	${path}${rest:+	${rest}}")
done < <(git diff --name-status --diff-filter=MDRT "${base_ref}...HEAD" -- 'backend/src/main/resources/db/migration/V*.sql')

if [ "${#violations[@]}" -gt 0 ]; then
  echo "Merged Flyway migrations are immutable; append a new V<N>__*.sql file instead:" >&2
  printf '%s\n' "${violations[@]}" >&2
  exit 1
fi
