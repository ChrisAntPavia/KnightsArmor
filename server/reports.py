"""Knights Armor report service. Run with python server/reports.py."""
import argparse
import base64
import binascii
import json
import sqlite3
from contextlib import closing
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit
from uuid import UUID

MAX_BODY = 1024 * 1024


class Reports(BaseHTTPRequestHandler):
    def respond(self, status, data=b"", content_type="application/json", etag=None):
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        if etag:
            self.send_header("ETag", etag)
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        path = urlsplit(self.path).path
        with closing(sqlite3.connect(self.server.db)) as db:
            if path == "/reports":
                db.execute("BEGIN")
                version = db.execute("SELECT COALESCE(MAX(rowid), 0) FROM reports").fetchone()[0]
                tag = f'"{version}"'
                if self.headers.get("If-None-Match") == tag:
                    return self.respond(304, etag=tag)
                rows = db.execute("SELECT summary FROM reports ORDER BY rowid")
                return self.respond(200, ("[" + ",".join(row[0] for row in rows) + "]").encode(), etag=tag)
            parts = path.split("/")
            if len(parts) == 4 and parts[1] == "reports" and parts[3] == "photo":
                row = db.execute("SELECT photo FROM reports WHERE id=?", (parts[2],)).fetchone()
                if row and row[0]:
                    return self.respond(200, row[0], "image/jpeg")
        self.respond(404)

    def do_POST(self):
        if self.path != "/reports":
            return self.respond(404)
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX_BODY:
                return self.respond(413)
            item = json.loads(self.rfile.read(size))
            key = str(UUID(item["id"]))
            title, description = item["title"].strip(), item["description"].strip()
            category = item["category"]
            lat, lon = item["latitude"], item["longitude"]
            if not (0 < len(title) <= 160 and 0 < len(description) <= 4000
                    and category in ("EVENTS", "ALERTS", "WATER")
                    and 28.590 <= lat <= 28.615 and -81.212 <= lon <= -81.185):
                raise ValueError()
            photo = base64.b64decode(item.get("photo", ""), validate=True)
            if photo and not (photo.startswith(b"\xff\xd8") and photo.endswith(b"\xff\xd9")):
                raise ValueError()
        except (KeyError, ValueError, TypeError, AttributeError, binascii.Error):
            return self.respond(400)
        summary = json.dumps(dict(id=key, title=title, description=description, category=category,
                                  latitude=lat, longitude=lon, hasPhoto=bool(photo)))
        with closing(sqlite3.connect(self.server.db)) as db, db:
            saved = db.execute("INSERT OR IGNORE INTO reports VALUES (?, ?, ?)", (key, summary, photo))
            if saved.rowcount == 0:
                existing = db.execute("SELECT summary, photo FROM reports WHERE id=?", (key,)).fetchone()
                if existing != (summary, photo):
                    return self.respond(HTTPStatus.CONFLICT)
            db.commit()
        self.respond(200)


def create_server(host, port, database):
    with closing(sqlite3.connect(database)) as db, db:
        db.execute("CREATE TABLE IF NOT EXISTS reports (id TEXT PRIMARY KEY, summary TEXT NOT NULL, photo BLOB)")
    service = ThreadingHTTPServer((host, port), Reports)
    service.db = database
    return service


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--database", default="knights-reports.sqlite3")
    args = parser.parse_args()
    with create_server(args.host, args.port, args.database) as server:
        print(f"Serving reports on {args.host}:{args.port}", flush=True)
        server.serve_forever()
