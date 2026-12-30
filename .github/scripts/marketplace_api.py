"""Small HTTPS client and durable upload records for APIs without file hashes."""

import json
import re
import secrets
from http.client import HTTPSConnection
from urllib.parse import urlencode

from github_release import REPO

GITHUB = "api.github.com"
DEPLOYMENTS = f"/repos/{REPO}/deployments"


class Rejected(Exception):
    """The service explicitly rejected the request before accepting the file."""


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def multipart(fields, filename, jar, file_field="file"):
    boundary = secrets.token_hex(24)
    parts = []
    for name, value in fields.items():
        content_type = (
            "Content-Type: application/json\r\n" if name == "versionUpload" else ""
        )
        parts.append(
            f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n{content_type}\r\n{value}\r\n'.encode()
        )
    if jar is not None:
        parts.extend(
            [
                (
                    f'--{boundary}\r\nContent-Disposition: form-data; name="{file_field}"; filename="{filename}"\r\n'
                    "Content-Type: application/java-archive\r\n\r\n"
                ).encode(),
                jar,
                b"\r\n",
            ]
        )
    parts.append(f"--{boundary}--\r\n".encode())
    return f"multipart/form-data; boundary={boundary}", b"".join(parts)


def request(
    host,
    path,
    headers=None,
    *,
    data=None,
    upload=None,
    method=None,
    allow_missing=False,
    plain=False,
):
    """Do not follow redirects with credentials or print potentially echoed secrets."""
    headers = {"User-Agent": f"{REPO}/release-publisher", **(headers or {})}
    body = None
    if upload is not None:
        headers["Content-Type"], body = multipart(*upload)
    elif data is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(data).encode()
    client = HTTPSConnection(host, timeout=120)
    try:
        client.request(
            method or ("GET" if body is None else "POST"), path, body, headers
        )
        response = client.getresponse()
        if response.status == 404 and allow_missing:
            return None
        if response.status in (400, 401, 403, 404, 413, 422, 429):
            raise Rejected(f"{host} rejected the request (HTTP {response.status}).")
        require(
            200 <= response.status < 300,
            f"{host} returned HTTP {response.status}. Check the destination before retrying.",
        )
        content = response.read()
        if plain:
            return content.decode()
        return json.loads(content) if content else None
    finally:
        client.close()


HANGAR = "hangar.papermc.io"


def hangar_auth(token):
    session = request(
        HANGAR, "/api/v1/authenticate?" + urlencode({"apiKey": token}), method="POST"
    )
    require(session["token"], "Hangar authentication failed.")
    return {"Authorization": "HangarAuth " + session["token"]}


class Receipts:
    """One production deployment per submission. An unfinished record blocks replay."""

    def __init__(self, site, project, release, token):
        require(token, "Missing GitHub deployment access.")
        self.auth = {"Authorization": f"Bearer {token}"}
        self.task = f"titlemanager-{site}-{release.tag}"
        self.payload = {"project": project, "sha256": release.digest}
        self.tag = release.tag

    def previous(self):
        rows = request(
            GITHUB,
            f"{DEPLOYMENTS}?task={self.task}&environment=production&per_page=1",
            self.auth,
        )
        require(isinstance(rows, list), "Cannot read upload records.")
        if not rows:
            return None
        row = rows[0]
        require(
            row["task"] == self.task and row["payload"] == self.payload,
            "Existing upload record conflicts with the destination or checksum.",
        )
        statuses = request(
            GITHUB, f"{DEPLOYMENTS}/{row['id']}/statuses?per_page=1", self.auth
        )
        if statuses and statuses[0]["state"] == "failure":
            return None
        require(
            statuses and statuses[0]["state"] == "success",
            "Unconfirmed submission. Check the site's files and deployment record before retrying.",
        )
        return numeric_id(statuses[0]["description"])

    def submit(self, send):
        # The production job already passed environment protection. Never merge a release tag.
        record = request(
            GITHUB,
            DEPLOYMENTS,
            self.auth,
            data={
                "ref": self.tag,
                "task": self.task,
                "environment": "production",
                "production_environment": True,
                "auto_merge": False,
                "required_contexts": [],
                "payload": self.payload,
            },
        )
        path = f"{DEPLOYMENTS}/{numeric_id(record['id'])}/statuses"
        try:
            identifier = numeric_id(send())
        except Rejected:
            request(
                GITHUB,
                path,
                self.auth,
                data={"state": "failure", "auto_inactive": False},
            )
            raise
        request(
            GITHUB,
            path,
            self.auth,
            data={
                "state": "success",
                "description": identifier,
                "auto_inactive": False,
            },
        )
        return identifier


def numeric_id(value):
    require(
        re.fullmatch(r"[1-9][0-9]*", str(value)),
        "No valid upload ID. Check the destination.",
    )
    return str(value)
