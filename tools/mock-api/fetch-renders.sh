#!/bin/sh
# Downloads the official render of every car in mock-data.json into renders/ so the
# mock serves real car images instead of leaving renderUrl null. One API request per
# car (the renderUrl itself comes from the blob CDN and costs no quota).
# renders/ is gitignored — ~1 MB per car, and they are Skoda's assets.
set -eu
dir="$(dirname "$0")"
out="$dir/renders"
mkdir -p "$out"
vins=$(python3 - "$dir/mock-data.json" <<'PY'
import json, sys
for vin in json.load(open(sys.argv[1]))["cars"]:
    print(vin)
PY
)
for vin in $vins; do
  keyfile="$HOME/.config/better-myskoda/keys/$vin.key"
  if [ ! -f "$keyfile" ]; then
    echo "$vin: no key in ~/.config/better-myskoda/keys, skipping"
    continue
  fi
  url=$(curl -sS -H "X-API-Key: $(cat "$keyfile")" \
    "https://public.api.connect.skoda-auto.cz/api/v1/vehicles/$vin?include=info" \
    | python3 -c 'import json, sys; print(json.load(sys.stdin)["vehicle"].get("renderUrl") or "")')
  if [ -z "$url" ]; then
    echo "$vin: API returned no renderUrl, skipping"
    continue
  fi
  curl -sS -o "$out/$vin.png" "$url"
  echo "$vin: wrote renders/$vin.png ($(wc -c < "$out/$vin.png" | tr -d ' ') bytes)"
done
