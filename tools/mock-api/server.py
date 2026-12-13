#!/usr/bin/env python3
"""
Mock of the MySkoda Public API v1.3.0 (https://public.api.connect.skoda-auto.cz) for
local development of better-myskoda — no real quota spent, no real cars touched.

Mirrors the real API's observable behavior:
  * auth via `X-API-Key` header; a key is bound to specific VINs (401 unknown/expired
    key, 403 valid key but VIN not covered; neither consumes quota)
  * per-key rate limit with `RateLimit-Limit/Remaining/Reset` headers on every
    authorized response; 429 problem+json `rate-limit-exceeded` when exhausted
  * `X-API-Key-Expires-At` header
  * `GET /api/v1/vehicles/{vin}?include=...` with per-section filtering; an "asleep"
    car omits sections, reports `*_DISABLED` errors and an empty operations list
  * all command endpoints (POST/PUT), 202 + empty body, effects applied
    asynchronously after `commandApplyDelaySeconds` (like a real car)
  * 422 `operation-not-supported` for ops not in the car's operations list,
    429 `vehicle-not-accepting-requests` when the car is not accepting,
    400 `invalid-spin` when a requiresSpin command gets a wrong S-PIN
  * problem+json error bodies with full-URI `type` (like the real API)
  * `GET /renders/{vin}.png` serves each car's official render from `renders/`
    (populate it with `fetch-renders.sh`) and `renderUrl` points at it; the images
    need no auth and cost no quota, matching the real API's blob URLs

Mock-only control endpoints (no auth, not quota-counted):
  GET  /__control/state                     dump cars + quota
  POST /__control                           {"vin":..., "asleep":true|false}
                                            {"vin":..., "patch":{...}}  deep-merges any section
                                            {"vin":..., "acceptingRequests":false}
                                            {"key":..., "remaining":0}  force quota
                                            {"resetQuota":true}

Run:  python3 tools/mock-api/server.py [port]     (default 8080)
From the Android emulator use http://10.0.2.2:8080/ (host loopback).

Keys: mock-data.json contains mock keys; real keys are merged at startup from
keys.local.json (gitignored) — generate it with gen-local-keys.sh so the app's
already-stored real keys also work against the mock.
"""
import copy
import json
import re
import sys
import threading
import time
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

BASE_DIR = Path(__file__).parent
PROBLEM_BASE = "https://public.api.connect.skoda-auto.cz/problems/"
RENDER_DIR = BASE_DIR / "renders"
RENDER_TYPES = {
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".webp": "image/webp",
}

config = json.loads((BASE_DIR / "mock-data.json").read_text())
local_keys = BASE_DIR / "keys.local.json"
if local_keys.exists():
    config["keys"].update(json.loads(local_keys.read_text()))

LIMIT = int(config.get("rateLimit", {}).get("limit", 50))
WINDOW = int(config.get("rateLimit", {}).get("windowSeconds", 3600))
DELAY = float(config.get("commandApplyDelaySeconds", 2))

# vin -> car dict (mutable), key -> {"start": epoch, "used": n}, pending command effects
state = {
    "cars": copy.deepcopy(config["cars"]),
    "quota": {},
    "pending": [],
}
lock = threading.Lock()


def attach_renders():
    """Points each car at its render file, when one was downloaded into renders/.

    The path stays relative so it can be expanded against the request's Host — the
    emulator reaches the mock as 10.0.2.2, the host itself as 127.0.0.1. Returns how
    many cars got an image; the rest keep the `renderUrl` from mock-data.json (null).
    """
    attached = 0
    for vin, car in state["cars"].items():
        for ext in RENDER_TYPES:
            if (RENDER_DIR / f"{vin}{ext}").is_file():
                car["renderUrl"] = f"/renders/{vin}{ext}"
                attached += 1
                break
    return attached


def now_iso():
    n = datetime.now(timezone.utc)
    return n.strftime("%Y-%m-%dT%H:%M:%S.") + f"{n.microsecond // 1000:03d}Z"


def touch(section_owner):
    section_owner["carCapturedTimestamp"] = now_iso()


def deep_merge(dst, src):
    for k, v in src.items():
        if isinstance(v, dict) and isinstance(dst.get(k), dict):
            deep_merge(dst[k], v)
        else:
            dst[k] = v


def iso_in(seconds):
    t = datetime.now(timezone.utc).timestamp() + seconds
    n = datetime.fromtimestamp(t, timezone.utc)
    return n.strftime("%Y-%m-%dT%H:%M:%S.") + f"{n.microsecond // 1000:03d}Z"


def apply_effect(car, op, body):
    """Mutate the car state for an accepted command (runs after the artificial delay)."""
    if op == "startCharging":
        car["charging"]["status"].update(state="CHARGING", chargePowerInKw=6.4)
        touch(car["charging"])
    elif op == "stopCharging":
        car["charging"]["status"].update(state="NOT_CHARGING", chargePowerInKw=0.0)
        touch(car["charging"])
    elif op == "setChargingLimit":
        car["charging"]["settings"]["targetStateOfChargeInPercent"] = body["targetStateOfChargeInPercent"]
        touch(car["charging"])
    elif op == "setChargingCurrent":
        s = car["charging"]["settings"]
        if "maxChargingCurrentAmpere" in body:
            s["maxChargeCurrentAcAmpere"] = body["maxChargingCurrentAmpere"]
        if "chargingCurrent" in body:
            s["maxChargeCurrentAc"] = body["chargingCurrent"]
        touch(car["charging"])
    elif op == "setChargeMode":
        car["charging"]["settings"]["preferredChargeMode"] = body["chargeMode"]
        touch(car["charging"])
    elif op == "updateChargingProfile":
        for p in car.get("chargingProfiles", {}).get("profiles", []):
            if p["id"] == body.get("id"):
                for k, v in body.items():
                    if k != "id":
                        p[k] = v
                touch(car["chargingProfiles"])
                return
        raise KeyError("profile")
    elif op == "startAirConditioning":
        ac = car["airConditioning"]
        target = body["targetTemperature"]["value"]
        ac["state"] = "HEATING" if target > 21 else "COOLING"
        ac["targetTemperature"] = body["targetTemperature"]
        if "airConditioningWithoutExternalPower" in body:
            ac["airConditioningWithoutExternalPower"] = body["airConditioningWithoutExternalPower"]
        ac["estimatedReachOfTargetTemperatureAt"] = iso_in(20 * 60)
        touch(ac)
    elif op == "stopAirConditioning":
        car["airConditioning"]["state"] = "OFF"
        touch(car["airConditioning"])
    elif op == "startAuxiliaryHeating":
        h = car["auxiliaryHeating"]
        h["state"] = "HEATING"
        if "durationInSeconds" in body:
            h["durationInSeconds"] = body["durationInSeconds"]
        if "targetTemperature" in body:
            h["targetTemperature"] = body["targetTemperature"]
        if "startMode" in body:
            h["startMode"] = body["startMode"]
        h["estimatedReachOfTargetTemperatureAt"] = iso_in(h.get("durationInSeconds") or 1800)
        touch(h)
    elif op == "stopAuxiliaryHeating":
        car["auxiliaryHeating"]["state"] = "OFF"
        touch(car["auxiliaryHeating"])
    elif op == "startActiveVentilation":
        car["activeVentilation"]["state"] = "ACTIVE"
        touch(car["activeVentilation"])
    elif op == "stopActiveVentilation":
        car["activeVentilation"]["state"] = "OFF"
        touch(car["activeVentilation"])


def apply_pending():
    due = [p for p in state["pending"] if p["applyAt"] <= time.time()]
    state["pending"] = [p for p in state["pending"] if p["applyAt"] > time.time()]
    for p in due:
        car = state["cars"].get(p["vin"])
        if car:
            try:
                apply_effect(car, p["op"], p["body"])
                print(f"  applied {p['op']} on {p['vin']}")
            except Exception as e:  # noqa: BLE001
                print(f"  failed to apply {p['op']}: {e}")


SECTION_KEYS = [
    "status", "fuelStatus", "odometer", "parkingPosition", "airConditioning",
    "auxiliaryHeating", "activeVentilation", "charging", "chargingProfiles", "operations",
]
IDENTITY_KEYS = ["vin", "name", "licensePlate", "renderUrl"]
ASLEEP_ERRORS = ["VEHICLE_STATUS_DISABLED", "FUEL_STATUS_DISABLED", "ODOMETER_DISABLED", "PARKING_POSITION_DISABLED"]

VEHICLE_RE = re.compile(r"^/api/v1/vehicles/([A-Z0-9]{17})$")
RENDER_RE = re.compile(r"^/renders/([A-Z0-9]{17}\.(?:png|jpe?g|webp))$")
COMMAND_RE = re.compile(
    r"^/api/v1/vehicles/([A-Z0-9]{17})/"
    r"(charging/start|charging/stop|charging/current|charging/limit|charging/mode|"
    r"charging-profiles/(\d+)|air-conditioning/start|air-conditioning/stop|"
    r"auxiliary-heating/start|auxiliary-heating/stop|"
    r"active-ventilation/start|active-ventilation/stop)$"
)
PATH_TO_OP = {
    "charging/start": "startCharging", "charging/stop": "stopCharging",
    "charging/current": "setChargingCurrent", "charging/limit": "setChargingLimit",
    "charging/mode": "setChargeMode", "air-conditioning/start": "startAirConditioning",
    "air-conditioning/stop": "stopAirConditioning", "auxiliary-heating/start": "startAuxiliaryHeating",
    "auxiliary-heating/stop": "stopAuxiliaryHeating", "active-ventilation/start": "startActiveVentilation",
    "active-ventilation/stop": "stopActiveVentilation",
}


class Handler(BaseHTTPRequestHandler):
    server_version = "MockSkoda/1.0"

    def log_message(self, fmt, *args):  # silence default logging; we log ourselves
        pass

    # ---- helpers ----
    def send_json(self, status, obj, extra_headers=None):
        body = json.dumps(obj).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        for k, v in (extra_headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def send_problem(self, status, ptype, title, detail, extra_headers=None):
        self.send_json(status, {
            "type": PROBLEM_BASE + ptype,
            "title": title,
            "status": status,
            "detail": detail,
            "instance": self.path,
        }, extra_headers)

    def read_body(self):
        length = int(self.headers.get("Content-Length") or 0)
        if not length:
            return {}
        try:
            return json.loads(self.rfile.read(length))
        except json.JSONDecodeError:
            return None

    def absolute_url(self, value):
        """Expands a mock-relative path (e.g. /renders/<vin>.png) against the request Host."""
        if not value or not value.startswith("/"):
            return value
        host = self.headers.get("Host") or f"127.0.0.1:{self.server.server_port}"
        return f"http://{host}{value}"

    def send_render(self, name):
        """Serves a car render from renders/ — no auth and no quota, like the blob CDN."""
        path = RENDER_DIR / name
        if not path.is_file():
            self.send_problem(404, "not-found", "Not Found", "Unknown render.", {})
            return
        body = path.read_bytes()
        self.send_response(200)
        self.send_header("Content-Type", RENDER_TYPES[path.suffix.lower()])
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "public, max-age=2592000")
        self.end_headers()
        self.wfile.write(body)
        print(f"GET /renders/{name} -> 200 ({len(body)} bytes)")

    def auth(self, vin):
        """Returns (key_info, error_response_sent). Consumes no quota on failure."""
        key = self.headers.get("X-API-Key", "")
        info = config["keys"].get(key)
        if info is None:
            self.send_problem(401, "api-key-invalid", "Unauthorized", "The API key is invalid.", {})
            return None, True
        exp = info.get("expiresAt")
        if exp and datetime.fromisoformat(exp.replace("Z", "+00:00")) < datetime.now(timezone.utc):
            self.send_problem(401, "api-key-expired", "Unauthorized", "The API key has expired.", {})
            return None, True
        if vin and vin not in info.get("vins", []):
            self.send_problem(403, "api-key-not-authorized", "Forbidden", "The API key is not authorized for this VIN.", {})
            return None, True
        return info, False

    def quota_headers(self, key):
        """Rate limit per key. Returns (headers, ok). 429 sent when exhausted."""
        now = time.time()
        q = state["quota"].setdefault(key, {"start": now, "used": 0})
        if now - q["start"] >= WINDOW:
            q.update(start=now, used=0)
        remaining = LIMIT - q["used"]
        reset_in = int(WINDOW - (now - q["start"]))
        if remaining <= 0:
            self.send_problem(
                429, "rate-limit-exceeded", "Too Many Requests",
                f"Rate limit exceeded. Retry after {reset_in} seconds.",
                {"RateLimit-Limit": str(LIMIT), "RateLimit-Remaining": "0", "RateLimit-Reset": str(reset_in)},
            )
            return None, False
        q["used"] += 1
        return {
            "RateLimit-Limit": str(LIMIT),
            "RateLimit-Remaining": str(remaining - 1),
            "RateLimit-Reset": str(reset_in),
        }, True

    def key_expiry_header(self, info):
        exp = info.get("expiresAt")
        return {"X-API-Key-Expires-At": exp} if exp else {}

    # ---- routes ----
    def do_GET(self):
        path = urlparse(self.path).path
        query = parse_qs(urlparse(self.path).query)
        if path == "/__control/state":
            with lock:
                apply_pending()
                out = {
                    "cars": {vin: {k: v for k, v in c.items() if k not in ("spin",)} for vin, c in state["cars"].items()},
                    "quota": state["quota"],
                    "pending": state["pending"],
                }
                # mask keys in quota dump
                out["quota"] = {k[:12] + "...": v for k, v in state["quota"].items()}
            self.send_json(200, out)
            return
        if path == "/docs" or path == "/":
            self.send_json(200, {"mock": "MySkoda Public API mock", "vehicles": list(state["cars"].keys()), "control": "/__control/state"})
            return
        m = RENDER_RE.match(path)
        if m:
            self.send_render(m.group(1))
            return
        m = VEHICLE_RE.match(path)
        if not m:
            self.send_problem(404, "not-found", "Not Found", "Unknown path.", {})
            return
        vin = m.group(1)
        info, failed = self.auth(vin)
        if failed:
            print(f"GET {path} -> 401/403 (bad key)")
            return
        headers, ok = self.quota_headers(self.headers.get("X-API-Key"))
        if not ok:
            print(f"GET {path} -> 429")
            return
        headers.update(self.key_expiry_header(info))
        with lock:
            apply_pending()
            car = copy.deepcopy(state["cars"].get(vin))
        if car is None:
            self.send_problem(404, "vehicle-not-found", "Not Found", "No vehicle with this VIN.", headers)
            print(f"GET {path} -> 404")
            return
        asleep = car.pop("asleep", False)
        car.pop("acceptingRequests", None)
        car.pop("spin", None)
        errors = car.pop("errors", None)
        include = query.get("include", [None])[0]
        vehicle = {k: car[k] for k in IDENTITY_KEYS if k in car}
        if asleep:
            errors = (errors or []) + [
                {"type": t, "description": "Supported by the vehicle, but currently disabled."} for t in ASLEEP_ERRORS
            ]
            vehicle["operations"] = []
        elif include:
            wanted = set(include.split(","))
            if "info" in wanted:
                wanted = set()
            for k in SECTION_KEYS:
                if k in car and (include is None or k in wanted):
                    vehicle[k] = car[k]
            if "operations" in car and "operations" not in vehicle and "operations" in wanted:
                vehicle["operations"] = car["operations"]
        else:
            for k in SECTION_KEYS:
                if k in car:
                    vehicle[k] = car[k]
        if "renderUrl" in vehicle:
            vehicle["renderUrl"] = self.absolute_url(vehicle["renderUrl"])
        body = {"vehicle": vehicle}
        if errors:
            body["errors"] = errors
        self.send_json(200, body, headers)
        print(f"GET {path} -> 200 (remaining={headers.get('RateLimit-Remaining')})")

    def handle_command(self, method):
        path = urlparse(self.path).path
        m = COMMAND_RE.match(path)
        if not m:
            self.send_problem(404, "not-found", "Not Found", "Unknown path.", {})
            return
        vin, sub, profile_id = m.group(1), m.group(2), m.group(3)
        op = PATH_TO_OP.get(sub) or "updateChargingProfile"
        info, failed = self.auth(vin)
        if failed:
            print(f"{method} {path} -> 401/403 (bad key)")
            return
        headers, ok = self.quota_headers(self.headers.get("X-API-Key"))
        if not ok:
            print(f"{method} {path} -> 429 (quota)")
            return
        headers.update(self.key_expiry_header(info))
        with lock:
            apply_pending()
            car = state["cars"].get(vin)
            if car is None:
                self.send_problem(404, "vehicle-not-found", "Not Found", "No vehicle with this VIN.", headers)
                return
            ops = {o["name"]: o for o in car.get("operations", [])}
            if op not in ops:
                self.send_problem(422, "operation-not-supported", "Unprocessable Content",
                                  f"The vehicle does not support '{op}'.", headers)
                print(f"{method} {path} -> 422 not-supported")
                return
            if not car.get("acceptingRequests", True):
                self.send_problem(429, "vehicle-not-accepting-requests", "Too Many Requests",
                                  "The vehicle is not accepting requests at the moment.", headers)
                print(f"{method} {path} -> 429 not-accepting")
                return
            opdef = ops[op]
            body = self.read_body()
            if body is None:
                self.send_problem(400, "bad-request", "Bad Request", "Malformed JSON body.", headers)
                return
            if opdef.get("requiresSpin") and body.get("spin") != car.get("spin"):
                self.send_problem(400, "invalid-spin", "Bad Request", "The S-PIN is wrong.", headers)
                print(f"{method} {path} -> 400 invalid-spin")
                return
            if op == "setChargingLimit":
                v = body.get("targetStateOfChargeInPercent")
                if not isinstance(v, int) or v < 50 or v > 100 or v % 10 != 0:
                    self.send_problem(422, "operation-not-possible", "Unprocessable Content",
                                      "targetStateOfChargeInPercent must be 50..100 in steps of 10.", headers)
                    print(f"{method} {path} -> 422 bad limit")
                    return
            if op == "setChargeMode":
                modes = car.get("charging", {}).get("settings", {}).get("availableChargeModes", [])
                if body.get("chargeMode") not in modes:
                    self.send_problem(422, "operation-not-possible", "Unprocessable Content",
                                      f"chargeMode must be one of {modes}.", headers)
                    print(f"{method} {path} -> 422 bad mode")
                    return
            if op == "updateChargingProfile":
                body.setdefault("id", int(profile_id))
                ids = [p.get("id") for p in car.get("chargingProfiles", {}).get("profiles", [])]
                if int(profile_id) not in ids:
                    self.send_problem(404, "profile-not-found", "Not Found", f"No charging profile {profile_id}.", headers)
                    print(f"{method} {path} -> 404 profile")
                    return
            state["pending"].append({"vin": vin, "applyAt": time.time() + DELAY, "op": op, "body": body})
        self._send_202(headers)
        print(f"{method} {path} -> 202 (remaining={headers.get('RateLimit-Remaining')}, applies in {DELAY}s)")

    def _send_202(self, headers):
        self.send_response(202)
        self.send_header("Content-Length", "0")
        for k, v in headers.items():
            self.send_header(k, v)
        self.end_headers()

    def do_POST(self):
        path = urlparse(self.path).path
        if path == "/__control":
            body = self.read_body() or {}
            with lock:
                if "resetQuota" in body:
                    state["quota"].clear()
                if "vin" in body:
                    car = state["cars"].get(body["vin"])
                    if car is None:
                        self.send_problem(404, "vehicle-not-found", "Not Found", "No such VIN.", {})
                        return
                    for f in ("asleep", "acceptingRequests"):
                        if f in body:
                            car[f] = bool(body[f])
                    if "patch" in body:
                        deep_merge(car, body["patch"])
                if "key" in body and "remaining" in body:
                    q = state["quota"].setdefault(body["key"], {"start": time.time(), "used": 0})
                    q["used"] = max(0, LIMIT - int(body["remaining"]))
            self.send_json(200, {"ok": True})
            print(f"__control {body}")
            return
        self.handle_command("POST")

    def do_PUT(self):
        self.handle_command("PUT")


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    attached = attach_renders()
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    print(f"Mock MySkoda API on http://0.0.0.0:{port}  (emulator: http://10.0.2.2:{port}/)")
    print(f"cars: {list(state['cars'].keys())}  limit: {LIMIT}/{WINDOW}s  command delay: {DELAY}s")
    print(f"keys: {len(config['keys'])} loaded" + (" (incl. keys.local.json)" if local_keys.exists() else ""))
    print(f"renders: {attached}/{len(state['cars'])} car(s) served from {RENDER_DIR.name}/"
          + ("" if attached else " — run fetch-renders.sh to add images"))
    server.serve_forever()


if __name__ == "__main__":
    main()
