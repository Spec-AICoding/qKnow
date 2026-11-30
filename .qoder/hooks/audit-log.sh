#!/usr/bin/env bash
# PostToolUse(Edit|Write)：把改动文件轻量追加到审计日志，便于追溯
input="$(cat -)"
path=$(printf '%s' "$input" | grep -oE '"file_path"[[:space:]]*:[[:space:]]*"[^"]*"' | head -1 | sed -E 's/.*: *"([^"]*)"$/\1/')
printf '%s EDIT %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "${path:-unknown}" >> "$(dirname "$0")/audit.log" 2>/dev/null
exit 0
