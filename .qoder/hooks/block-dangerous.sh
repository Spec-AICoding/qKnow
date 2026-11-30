#!/usr/bin/env bash
# PreToolUse(Bash) 护栏：拦截明确破坏性命令；命中则 exit 2 阻断
input="$(cat -)"
if printf '%s' "$input" | grep -qiE 'rm[[:space:]]+-[rRfF]|:[[:space:]]*\(\)[[:space:]]*\{|mkfs(\.|\b)|dd[[:space:]]+if=|shutdown\b|reboot\b|chmod[[:space:]]+-R[[:space:]]+777[[:space:]]+/|git[[:space:]]+push[[:space:]]+.(-f|--force)'; then
  echo "[qKnow hook] Blocked: dangerous command pattern detected." >&2
  exit 2
fi
exit 0
