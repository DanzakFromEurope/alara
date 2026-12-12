#!/bin/sh
# Builds keys.local.json from ~/.config/better-myskoda/keys/*.key so the app's
# already-stored REAL API keys also authenticate against the mock server.
# keys.local.json is gitignored — real keys never enter the repo.
set -eu
out="$(dirname "$0")/keys.local.json"
{
  echo "{"
  first=1
  for f in "$HOME"/.config/better-myskoda/keys/*.key; do
    [ -e "$f" ] || continue
    vin=$(basename "$f" .key)
    key=$(cat "$f")
    if [ "$first" -eq 0 ]; then printf ',\n'; fi
    first=0
    printf '  "%s": {"vins": ["%s"], "expiresAt": "2027-12-31T23:59:59.999Z"}' "$key" "$vin"
  done
  printf '\n}\n'
} > "$out"
chmod 600 "$out"
echo "wrote $out ($(grep -c '\"vins\"' "$out") keys)"
