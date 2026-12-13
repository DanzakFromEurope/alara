# Mock MySkoda API (for development)

Zero-dependency Python 3 server mirroring the MySkoda Public API v1.3.0 closely enough
to develop better-myskoda without spending real quota or touching real cars.

## Run

```
python3 tools/mock-api/server.py 8080        # from the repo root, foreground
./tools/mock-api/gen-local-keys.sh           # optional: make the app's real keys work too
./tools/mock-api/fetch-renders.sh            # optional: real car images instead of a placeholder
```

To keep it running across shell sessions on macOS, a launchd agent is set up at
`~/Library/LaunchAgents/com.bettermyskoda.mockapi.plist`:

```
launchctl load   ~/Library/LaunchAgents/com.bettermyskoda.mockapi.plist   # start
launchctl unload ~/Library/LaunchAgents/com.bettermyskoda.mockapi.plist   # stop
tail -f /tmp/mock-api.log                                                 # request log
```

From the Android emulator, the host is `10.0.2.2`, so point the app at
`http://10.0.2.2:8080/` (garage → Developer card → API base URL, debug builds only).
From the host itself use `http://127.0.0.1:8080/`.

## What it mirrors

- `X-API-Key` auth; keys are bound to VINs (401 unknown/expired key, 403 key not
  covering the VIN — neither consumes quota, like the real API)
- per-key rate limit: `RateLimit-Limit/Remaining/Reset` on every authorized response,
  429 `rate-limit-exceeded` when exhausted (50/h by default, see `mock-data.json`)
- `X-API-Key-Expires-At` header
- `GET /api/v1/vehicles/{vin}?include=...` with section filtering; `include=info`
  returns identity only
- all 12 command endpoints → 202 empty body, effects applied after
  `commandApplyDelaySeconds` (2 s) to mimic the real car
- 422 `operation-not-supported` for ops missing from the car's `operations[]`,
  429 `vehicle-not-accepting-requests` when `acceptingRequests=false`,
  400 `invalid-spin` for a wrong S-PIN on `requiresSpin` ops
- problem+json errors with full-URI `type` (the app matches with `endsWith`)
- `GET /renders/{vin}.png` serves the car's official render and `renderUrl` points at it

## Renders

The app draws a car from `renderUrl`; with no image it falls back to a placeholder. To
show the real cars, put the official renders in `renders/`:

```
./tools/mock-api/fetch-renders.sh
```

It reads the VINs from `mock-data.json`, calls `GET /api/v1/vehicles/{vin}?include=info`
once per car with the key from `~/.config/better-myskoda/keys/<VIN>.key` (1 request per
key, so a 50/h limit is never a concern), and downloads each `renderUrl` to
`renders/<VIN>.png`. The blob CDN itself costs no quota.

`renders/` is gitignored (~1 MB per car, Skoda's assets). At startup the server points
every car with a matching file at `/renders/<VIN>.png`, expanding it to an absolute URL
against the request's `Host` (so the emulator gets `http://10.0.2.2:8080/renders/...`).
The images are served without auth and without consuming quota, like the real CDN. Cards
without a file keep `renderUrl: null` and the app's placeholder.

## Control endpoints (mock-only, no auth/quota)

```
curl localhost:8080/__control/state
curl -X POST localhost:8080/__control -d '{"vin":"TMBDEMO0000000002","asleep":true}'
curl -X POST localhost:8080/__control -d '{"vin":"TMBDEMO0000000002","acceptingRequests":false}'
curl -X POST localhost:8080/__control -d '{"key":"msk_mock_octavia_...","remaining":0}'
curl -X POST localhost:8080/__control -d '{"resetQuota":true}'
# deep-merge any part of a car, e.g. drive 40 km on 4% of a 45 l tank:
curl -X POST localhost:8080/__control -d '{"vin":"TMBDEMO0000000003",
  "patch":{"odometer":{"mileageInKm":12730},
           "fuelStatus":{"primaryEngineRange":{"currentFuelLevelInPercent":34}}}}'
```

Useful scenarios: car asleep (sections become `*_DISABLED`, operations empty),
quota exhausted (app should show cached data), car not accepting commands, wrong S-PIN.
`patch` is handy for the local-only estimates: bump the odometer and drop the fuel
level, pull to refresh in the app, and "Driving data" shows the l/100 km estimate.
A car can also carry a static `errors` array in `mock-data.json` (the Octavia 2 ships
`AIR_CONDITIONING_DISABLED` + `WINDOW_HEATING_DISABLED`); it is merged with the
asleep `*_DISABLED` set and returned as the top-level `errors` field.

## Cars

Three fake cars in `mock-data.json`: a CitigoE iV (EV — AC + charging commands,
ampere-based charging current), an Octavia iV (hybrid — full command set incl.
`startAuxiliaryHeating` with `requiresSpin` + S-PIN `1234`, charging profiles,
ventilation) and an Octavia 2 (pure gasoline — aux heating + ventilation only,
no charging section).

## Keys

`mock-data.json` ships mock keys (`msk_mock_citigo_...`, `msk_mock_octavia_...`,
`msk_mock_benzin_...`).
`gen-local-keys.sh` additionally merges your real keys from
`~/.config/better-myskoda/keys/*.key` into `keys.local.json` (gitignored), so the
accounts already saved in the app work against the mock unchanged.
