import base64
import http.client
import json
from pathlib import Path
import tempfile
import threading
import unittest
import uuid

from reports import create_server


class SharedReportsTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.database = str(Path(temp.name) / "reports.db")
        self.start_service()
        self.addCleanup(self.stop_service)

    def start_service(self):
        self.service = create_server("127.0.0.1", 0, self.database)
        self.thread = threading.Thread(target=self.service.serve_forever)
        self.thread.start()

    def stop_service(self):
        self.service.shutdown()
        self.service.server_close()
        self.thread.join()

    def request(self, method, path, body=None, headers=None):
        client = http.client.HTTPConnection(*self.service.server_address, timeout=5)
        try:
            client.request(method, path, json.dumps(body) if body is not None else None,
                           headers or {})
            response = client.getresponse()
            return response.status, response.read(), response.getheader("ETag")
        finally:
            client.close()

    def test_publish_read_retry_and_restart(self):
        key = str(uuid.uuid4())
        photo = b"\xff\xd8\xff\xd9"
        item = dict(id=key, title="Water fountain", description="Out of service",
                    latitude=28.6024, longitude=-81.2001, category="WATER",
                    photo=base64.b64encode(photo).decode())
        _, _, initial_tag = self.request("GET", "/reports")
        self.assertEqual(200, self.request("POST", "/reports", item)[0])
        self.assertEqual(200, self.request("POST", "/reports", item)[0])
        self.assertEqual(409, self.request("POST", "/reports", dict(item, title="Changed"))[0])
        status, body, tag = self.request("GET", "/reports", headers={"If-None-Match": initial_tag})
        self.assertEqual(200, status)
        self.assertEqual([key], [r["id"] for r in json.loads(body)])
        self.assertEqual(304, self.request("GET", "/reports", headers={"If-None-Match": tag})[0])
        self.stop_service()
        self.start_service()
        self.assertEqual(body, self.request("GET", "/reports")[1])
        self.assertEqual(photo, self.request("GET", f"/reports/{key}/photo")[1])
        self.assertEqual(400, self.request("POST", "/reports", dict(item, latitude=0))[0])

    def test_description_is_optional(self):
        item = dict(id=str(uuid.uuid4()), title="Free pizza", description="",
                    latitude=28.6024, longitude=-81.2001, category="EVENTS")
        self.assertEqual(200, self.request("POST", "/reports", item)[0])
