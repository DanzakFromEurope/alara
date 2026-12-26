#!/usr/bin/env python3
"""Fake Google Drive + OneDrive HTTP server for debug-testing Alara cloud sync & car sharing.

Emulates just enough of both APIs for the app's sync backends (debug endpoint override):
- Google Drive v3: file list/get/create (multipart), update (PATCH), folder create, token.
- OneDrive Graph v1.0: root path content GET/PUT, drive item content GET/PUT, sharedWithMe, token.

State persists in DB_PATH (JSON). Logs every request to stdout (launchd captures it).

Usage: python3 server.py [port]   (default 8090)
"""

import json
import os
import re
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8090
DB_PATH = os.path.expanduser("~/.alara-fakecloud/db.json")

LOCK = threading.Lock()


def load_db():
    try:
        with open(DB_PATH) as f:
            return json.load(f)
    except Exception:
        return {
            "gdrive_files": {},      # id -> {"name": str, "content": str}
            "gdrive_counter": 0,
            "onedrive_paths": {},    # "Alara/x.json" -> content str
            "onedrive_items": {},    # itemId -> {"driveId", "name", "content"}
            "shared": [],            # [{"itemId", "owner"}]
        }


def save_db(db):
    os.makedirs(os.path.dirname(DB_PATH), exist_ok=True)
    tmp = DB_PATH + ".tmp"
    with open(tmp, "w") as f:
        json.dump(db, f)
    os.replace(tmp, DB_PATH)


def parse_multipart(body: bytes, content_type: str):
    m = re.search(r"boundary=([^;]+)", content_type or "")
    if not m:
        return []
    delimiter = b"--" + m.group(1).strip().encode()
    out = []
    for part in body.split(delimiter)[1:]:
        if part.startswith(b"--"):
            break
        part = part.strip(b"\r\n")
        if b"\r\n\r\n" in part:
            _, _, data = part.partition(b"\r\n\r\n")
            out.append(data)
    return out


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        sys.stdout.write("%s - %s\n" % (self.address_string(), fmt % args))
        sys.stdout.flush()

    def _send(self, code, obj):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=UTF-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _body(self):
        length = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(length) if length else b""

    def _route(self, method):
        parsed = urlparse(self.path)
        path = unquote(parsed.path)
        query = parse_qs(parsed.query)
        # Always consume the request body so keep-alive streams stay in sync.
        body = self._body() if method in ("POST", "PUT", "PATCH") else b""
        db = load_db()

        with LOCK:
            # ---- OAuth token (both providers, debug override) ----
            if method == "POST" and path == "/token":
                self._send(200, {
                    "access_token": "fake-access-token",
                    "refresh_token": "fake-refresh-token",
                    "expires_in": 3600,
                    "token_type": "Bearer",
                })
                return

            # ---- Google Drive v3 ----
            if path == "/drive/v3/files" and method == "GET":
                q = query.get("q", [""])[0]
                name_m = re.search(r"name='([^']+)'", q)
                files = [
                    {"id": fid, "name": f["name"]}
                    for fid, f in db["gdrive_files"].items()
                    if not name_m or f["name"] == name_m.group(1)
                ]
                self._send(200, {"files": files})
                return

            m = re.match(r"^/drive/v3/files/([A-Za-z0-9_-]+)$", path)
            if m and method == "GET":
                fid = m.group(1)
                f = db["gdrive_files"].get(fid)
                if not f:
                    self._send(404, {"error": {"code": 404, "message": "File not found"}})
                    return
                if query.get("alt", [""])[0] == "media":
                    body = f["content"].encode()
                    self.send_response(200)
                    self.send_header("Content-Type", "application/json; charset=UTF-8")
                    self.send_header("Content-Length", str(len(body)))
                    self.end_headers()
                    self.wfile.write(body)
                else:
                    self._send(200, {"id": fid, "name": f["name"]})
                return

            if path == "/drive/v3/files" and method == "POST":
                # Folder (or metadata-only) create.
                self._send(200, {"id": "fakeFolderAlara001", "name": "Alara"})
                return

            if path == "/upload/drive/v3/files" and method == "POST":
                parts = parse_multipart(body, self.headers.get("Content-Type"))
                name = "unnamed.json"
                content = ""
                if parts:
                    try:
                        name = json.loads(parts[0].decode()).get("name", name)
                    except Exception:
                        pass
                if len(parts) > 1:
                    content = parts[1].decode()
                db["gdrive_counter"] += 1
                fid = "fakeDriveFile%04d" % db["gdrive_counter"]
                db["gdrive_files"][fid] = {"name": name, "content": content}
                save_db(db)
                self._send(200, {"id": fid, "name": name})
                return

            m = re.match(r"^/upload/drive/v3/files/([A-Za-z0-9_-]+)$", path)
            if m and method == "PATCH":
                fid = m.group(1)
                if fid not in db["gdrive_files"]:
                    self._send(404, {"error": {"code": 404, "message": "File not found"}})
                    return
                db["gdrive_files"][fid]["content"] = body.decode()
                save_db(db)
                self._send(200, {"id": fid})
                return

            # ---- OneDrive Graph v1.0 ----
            if path == "/graph/v1.0/me/drive/sharedWithMe" and method == "GET":
                value = []
                for s in db["shared"]:
                    item = db["onedrive_items"].get(s["itemId"])
                    if not item:
                        continue
                    value.append({
                        "id": s["itemId"],
                        "name": item["name"],
                        "remoteItem": {
                            "id": s["itemId"],
                            "parentReference": {"driveId": item["driveId"]},
                            "shared": {"owner": {"user": {"displayName": s.get("owner", "Someone")}}},
                        },
                    })
                self._send(200, {"value": value})
                return

            m = re.match(r"^/graph/v1\.0/me/drive/root:(.*):/content$", path)
            if m and method in ("GET", "PUT"):
                rel = m.group(1).lstrip("/")
                if method == "GET":
                    content = db["onedrive_paths"].get(rel)
                    if content is None:
                        self._send(404, {"error": {"code": "itemNotFound", "message": "Not found"}})
                        return
                    body = content.encode()
                    self.send_response(200)
                    self.send_header("Content-Type", "application/json; charset=UTF-8")
                    self.send_header("Content-Length", str(len(body)))
                    self.end_headers()
                    self.wfile.write(body)
                else:
                    db["onedrive_paths"][rel] = body.decode()
                    save_db(db)
                    self._send(200, {"name": rel.split("/")[-1]})
                return

            m = re.match(r"^/graph/v1\.0/drives/([^/]+)/items/([^/]+)/content$", path)
            if m and method in ("GET", "PUT"):
                item_id = m.group(2)
                item = db["onedrive_items"].get(item_id)
                if method == "GET":
                    if not item:
                        self._send(404, {"error": {"code": "itemNotFound", "message": "Not found"}})
                        return
                    body = item["content"].encode()
                    self.send_response(200)
                    self.send_header("Content-Type", "application/json; charset=UTF-8")
                    self.send_header("Content-Length", str(len(body)))
                    self.end_headers()
                    self.wfile.write(body)
                else:
                    if not item:
                        self._send(404, {"error": {"code": "itemNotFound", "message": "Not found"}})
                        return
                    item["content"] = body.decode()
                    save_db(db)
                    self._send(200, {"id": item_id})
                return

            self._send(404, {"error": {"code": 404, "message": "Unhandled: %s %s" % (method, path)}})

    def do_GET(self):
        self._route("GET")

    def do_PUT(self):
        self._route("PUT")

    def do_POST(self):
        self._route("POST")

    def do_PATCH(self):
        self._route("PATCH")


if __name__ == "__main__":
    os.makedirs(os.path.dirname(DB_PATH), exist_ok=True)
    if not os.path.exists(DB_PATH):
        save_db(load_db())
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print("fake-cloud listening on port %d, db at %s" % (PORT, DB_PATH))
    sys.stdout.flush()
    server.serve_forever()
