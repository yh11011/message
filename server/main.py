"""Private notification inbox. Runtime secrets and databases live outside the repository."""

import asyncio
import base64
import hashlib
import io
import json
import os
import re
import secrets
import sqlite3
import time
import zipfile
from contextlib import asynccontextmanager, contextmanager
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

import httpx
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from fastapi import (
    FastAPI,
    HTTPException,
    Request,
    Response,
    UploadFile,
    WebSocket,
    WebSocketDisconnect,
)
from pydantic import BaseModel, Field

ORIGIN = os.getenv("MESSAGE_ORIGIN", "https://message.nex11.me")
DB = os.getenv("MESSAGE_DB", "/var/lib/nex11-message/inbox.sqlite")
KEY_FILE = os.getenv("MESSAGE_KEY_FILE", "/etc/nex11-message/storage.key")
AUTH = os.getenv("MESSAGE_AUTH_URL", "http://127.0.0.1:615")


@asynccontextmanager
async def lifespan(app):
    initialize()
    yield


app = FastAPI(title="NEX11 Message", version="1.0", lifespan=lifespan)


@contextmanager
def connect():
    c = sqlite3.connect(DB, timeout=30)
    c.row_factory = sqlite3.Row
    c.execute("PRAGMA journal_mode=WAL")
    try:
        with c:
            yield c
    finally:
        c.close()


def initialize():
    Path(DB).parent.mkdir(parents=True, exist_ok=True)
    with connect() as c:
        c.executescript("""
        CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY,user TEXT,expires REAL);
        CREATE TABLE IF NOT EXISTS pairs(code TEXT PRIMARY KEY,user TEXT,expires REAL);
        CREATE TABLE IF NOT EXISTS devices(id TEXT PRIMARY KEY,user TEXT,token TEXT UNIQUE,name TEXT,last_seen REAL,revoked INTEGER DEFAULT 0);
        CREATE TABLE IF NOT EXISTS conversations(id TEXT PRIMARY KEY,user TEXT,platform TEXT,title TEXT,kind TEXT,person TEXT);
        CREATE TABLE IF NOT EXISTS messages(seq INTEGER PRIMARY KEY AUTOINCREMENT,id TEXT UNIQUE,user TEXT,conversation TEXT,sender TEXT,body TEXT,time REAL,outgoing INTEGER,source TEXT);
        CREATE TABLE IF NOT EXISTS commands(id TEXT PRIMARY KEY,user TEXT,device TEXT,conversation TEXT,body TEXT,state TEXT,detail TEXT,created REAL);
        CREATE TABLE IF NOT EXISTS imports(hash TEXT,user TEXT,PRIMARY KEY(hash,user));
        CREATE INDEX IF NOT EXISTS messages_user_seq ON messages(user,seq);
        CREATE INDEX IF NOT EXISTS messages_conversation ON messages(user,conversation);
        CREATE INDEX IF NOT EXISTS conversations_user ON conversations(user);
        CREATE INDEX IF NOT EXISTS commands_device ON commands(device,state);
        """)
        if "person_name" not in {
            r["name"] for r in c.execute("PRAGMA table_info(conversations)")
        }:
            c.execute("ALTER TABLE conversations ADD COLUMN person_name TEXT")
            c.execute(
                "UPDATE conversations SET person_name=person WHERE person IS NOT NULL"
            )


def digest(s):
    return hashlib.sha256(s.encode()).hexdigest()


def encrypt(s):
    key = base64.b64decode(Path(KEY_FILE).read_text().strip())
    nonce = secrets.token_bytes(12)
    return base64.b64encode(
        nonce + AESGCM(key).encrypt(nonce, s.encode(), None)
    ).decode()


def decrypt(s):
    raw = base64.b64decode(s)
    return (
        AESGCM(base64.b64decode(Path(KEY_FILE).read_text().strip()))
        .decrypt(raw[:12], raw[12:], None)
        .decode()
    )


def identity(request: Request, device=False):
    token = (
        request.headers.get("authorization", "").removeprefix("Bearer ")
        if device
        else request.cookies.get("message_session", "")
    )
    with connect() as c:
        if device:
            row = c.execute(
                "SELECT * FROM devices WHERE token=? AND revoked=0", (digest(token),)
            ).fetchone()
        else:
            row = c.execute(
                "SELECT * FROM sessions WHERE token=? AND expires>?",
                (digest(token), time.time()),
            ).fetchone()
    if not row:
        raise HTTPException(401, "Authentication required")
    if (
        not device
        and request.method not in ("GET", "HEAD")
        and request.headers.get("origin") != ORIGIN
    ):
        raise HTTPException(403, "Invalid origin")
    return dict(row)


@app.get("/api/v1/health")
def health():
    decrypt(encrypt("health probe"))
    with connect() as c:
        c.execute("SELECT 1")
    return {"status": "ok"}


class Login(BaseModel):
    token: str = Field(max_length=8192)


@app.post("/api/v1/session")
async def login(data: Login, request: Request, response: Response):
    if request.headers.get("origin") != ORIGIN:
        raise HTTPException(403, "Invalid origin")
    async with httpx.AsyncClient(timeout=10) as client:
        result = await client.get(
            AUTH + "/me", headers={"Authorization": "Bearer " + data.token}
        )
    if result.status_code != 200:
        raise HTTPException(401, "NEX11 login expired")
    user = str(result.json()["id"])
    token = secrets.token_urlsafe(32)
    with connect() as c:
        c.execute(
            "INSERT INTO sessions VALUES (?,?,?)",
            (digest(token), user, time.time() + 86400),
        )
    response.set_cookie(
        "message_session",
        token,
        httponly=True,
        secure=True,
        samesite="strict",
        max_age=86400,
    )
    return {"user": user}


@app.delete("/api/v1/session")
def logout(request: Request, response: Response):
    identity(request)
    with connect() as c:
        c.execute(
            "DELETE FROM sessions WHERE token=?",
            (digest(request.cookies["message_session"]),),
        )
    response.delete_cookie("message_session")
    return {"ok": True}


@app.post("/api/v1/pair")
def pair(request: Request):
    user = identity(request)["user"]
    code = secrets.token_urlsafe(18)
    with connect() as c:
        c.execute("DELETE FROM pairs WHERE expires<?", (time.time(),))
        c.execute(
            "INSERT INTO pairs VALUES (?,?,?)", (digest(code), user, time.time() + 300)
        )
    return {"code": code, "expires_in": 300}


class Pair(BaseModel):
    code: str
    name: str = Field(default="Android", max_length=100)
    owner: str = Field(default="", max_length=100)


@app.post("/api/v1/device/pair")
def pair_device(data: Pair):
    with connect() as c:
        c.execute("BEGIN IMMEDIATE")
        row = c.execute(
            "SELECT * FROM pairs WHERE code=? AND expires>?",
            (digest(data.code), time.time()),
        ).fetchone()
        if not row:
            raise HTTPException(400, "Invalid or expired pairing code")
        if c.execute(
            "SELECT 1 FROM devices WHERE user=? AND revoked=0", (row["user"],)
        ).fetchone():
            raise HTTPException(409, "Revoke existing phone first")
        if data.owner and data.owner != row["user"]:
            raise HTTPException(
                409, "Phone contains another account’s data; use the original account"
            )
        token, id_ = secrets.token_urlsafe(32), secrets.token_hex(16)
        c.execute(
            "INSERT INTO devices(id,user,token,name,last_seen) VALUES (?,?,?,?,?)",
            (id_, row["user"], digest(token), data.name, time.time()),
        )
        c.execute("DELETE FROM pairs WHERE code=?", (digest(data.code),))
    return {"token": token, "device_id": id_, "user": row["user"]}


@app.get("/api/v1/devices")
def devices(request: Request):
    user = identity(request)["user"]
    with connect() as c:
        return [
            dict(r)
            for r in c.execute(
                "SELECT id,name,last_seen,revoked FROM devices WHERE user=?", (user,)
            )
        ]


@app.delete("/api/v1/devices/{id_}")
def revoke(id_: str, request: Request):
    user = identity(request)["user"]
    with connect() as c:
        c.execute("UPDATE devices SET revoked=1 WHERE id=? AND user=?", (id_, user))
        c.execute(
            "UPDATE commands SET state=CASE WHEN state='pending' THEN 'failed' ELSE 'unknown' END,detail='手機綁定已撤銷' WHERE device=? AND user=? AND state IN ('pending','claimed')",
            (id_, user),
        )
    capabilities.pop(id_, None)
    return {"ok": True}


class Message(BaseModel):
    id: str = Field(max_length=256)
    conversation: str = Field(max_length=256)
    platform: str = Field(pattern="^(line|instagram|discord)$")
    title: str = Field(max_length=500)
    kind: str = Field(default="unknown", pattern="^(private|group|unknown)$")
    sender: str = Field(max_length=500)
    text: str = Field(max_length=50000)
    time: float = Field(ge=0, allow_inf_nan=False)
    outgoing: bool = False
    source: str = Field(default="notification", pattern="^(notification|import|reply)$")


def save(c, user, m):
    cid = digest(user + ":" + m.platform + ":" + m.conversation)
    mid = digest(user + ":" + m.platform + ":" + m.id)
    c.execute(
        "INSERT OR IGNORE INTO conversations(id,user,platform,title,kind,person) VALUES (?,?,?,?,?,NULL)",
        (cid, user, m.platform, m.title, m.kind),
    )
    c.execute(
        "INSERT OR IGNORE INTO messages(id,user,conversation,sender,body,time,outgoing,source) VALUES (?,?,?,?,?,?,?,?)",
        (mid, user, cid, m.sender, encrypt(m.text), m.time, int(m.outgoing), m.source),
    )
    return cid


class Batch(BaseModel):
    messages: list[Message] = Field(max_length=200)
    capabilities: dict[str, bool] = Field(default_factory=dict, max_length=2000)


# Capabilities are ephemeral, like Android PendingIntents; never persist them as executable handles.
capabilities = {}
connections = {}


@app.post("/api/v1/device/sync")
def sync(data: Batch, request: Request):
    device = identity(request, True)
    with connect() as c:
        mappings = {}
        for m in data.messages:
            mappings[m.conversation] = save(c, device["user"], m)
        c.execute(
            "UPDATE devices SET last_seen=? WHERE id=?", (time.time(), device["id"])
        )
        capabilities[device["id"]] = {
            digest(device["user"] + ":" + k): v for k, v in data.capabilities.items()
        }
        pending = list(
            c.execute(
                'SELECT * FROM commands WHERE device=? AND state="pending"',
                (device["id"],),
            )
        )
        for row in pending:
            c.execute(
                'UPDATE commands SET state="claimed",created=? WHERE id=?',
                (time.time(), row["id"]),
            )
        # Claimed commands are never retried automatically after an ambiguous network failure.
    return {
        "mappings": mappings,
        "commands": [
            {
                "id": r["id"],
                "conversation": r["conversation"],
                "text": decrypt(r["body"]),
            }
            for r in pending
        ],
    }


class Report(BaseModel):
    state: str = Field(pattern="^(handed_off|failed|unknown)$")
    detail: str = Field(default="", max_length=500)


@app.post("/api/v1/device/commands/{id_}")
def report(id_: str, data: Report, request: Request):
    device = identity(request, True)
    with connect() as c:
        row = c.execute(
            'SELECT * FROM commands WHERE id=? AND device=? AND state="claimed"',
            (id_, device["id"]),
        ).fetchone()
        c.execute(
            'UPDATE commands SET state=?,detail=? WHERE id=? AND device=? AND state="claimed"',
            (data.state, data.detail, id_, device["id"]),
        )
        if row and data.state == "handed_off":
            c.execute(
                'INSERT OR IGNORE INTO messages(id,user,conversation,sender,body,time,outgoing,source) VALUES (?,?,?,?,?,?,1,"reply")',
                (
                    "reply:" + id_,
                    device["user"],
                    row["conversation"],
                    "我",
                    row["body"],
                    time.time(),
                ),
            )
    return {"ok": True}


def read_inbox(user, after=0):
    with connect() as c:
        rows = list(c.execute("SELECT * FROM conversations WHERE user=?", (user,)))
        phones = list(
            c.execute(
                "SELECT * FROM devices WHERE user=? AND revoked=0 AND last_seen>?",
                (user, time.time() - 30),
            )
        )
        conversations = [
            dict(
                r,
                can_reply=any(
                    capabilities.get(d["id"], {}).get(r["id"], False) for d in phones
                ),
            )
            for r in rows
        ]
        messages = [
            dict(r, body=decrypt(r["body"]))
            for r in c.execute(
                "SELECT * FROM messages WHERE user=? AND seq>? ORDER BY seq LIMIT 1000",
                (user, after),
            )
        ]
        commands = [
            {
                "id": r["id"],
                "conversation": r["conversation"],
                "state": (
                    "unknown"
                    if r["state"] == "claimed" and r["created"] < time.time() - 60
                    else r["state"]
                ),
                "detail": r["detail"],
            }
            for r in c.execute(
                "SELECT * FROM commands WHERE user=? ORDER BY created DESC LIMIT 100",
                (user,),
            )
        ]
    return {"conversations": conversations, "messages": messages, "commands": commands}


@app.get("/api/v1/inbox")
def inbox(request: Request, after: int = 0):
    return read_inbox(identity(request)["user"], after)


@app.get("/api/v1/device/inbox")
def device_inbox(request: Request, after: int = 0):
    return read_inbox(identity(request, True)["user"], after)


@app.websocket("/api/v1/device/events")
async def device_events(socket: WebSocket):
    token = socket.headers.get("authorization", "").removeprefix("Bearer ")
    with connect() as c:
        phone = c.execute(
            "SELECT * FROM devices WHERE token=? AND revoked=0", (digest(token),)
        ).fetchone()
    if not phone:
        await socket.close(code=1008)
        return
    await socket.accept()
    event = asyncio.Event()
    connections[phone["id"]] = event
    try:
        while True:
            try:
                await asyncio.wait_for(event.wait(), timeout=15)
                event.clear()
            except asyncio.TimeoutError:
                pass
            with connect() as c:
                if not c.execute(
                    "SELECT 1 FROM devices WHERE id=? AND revoked=0", (phone["id"],)
                ).fetchone():
                    await socket.close(code=1008)
                    return
            await socket.send_json({"type": "sync"})
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        if connections.get(phone["id"]) is event:
            connections.pop(phone["id"], None)


class Merge(BaseModel):
    ids: list[str] = Field(min_length=1, max_length=50)
    person: str | None = Field(default=None, max_length=100)
    kind: str = Field(default="private", pattern="^(private|group)$")


@app.post("/api/v1/contacts/merge")
def merge(data: Merge, request: Request):
    user = identity(request)["user"]
    group_id = secrets.token_hex(16) if data.person else None
    with connect() as c:
        for id_ in data.ids:
            row = c.execute(
                "SELECT * FROM conversations WHERE id=? AND user=?", (id_, user)
            ).fetchone()
            if not row or row["kind"] == "group":
                raise HTTPException(
                    400, "Group or missing conversation cannot be merged"
                )
        for id_ in data.ids:
            c.execute(
                "UPDATE conversations SET person=?,person_name=?,kind=? WHERE id=? AND user=?",
                (group_id, data.person, data.kind, id_, user),
            )
    return {"ok": True}


class Reply(BaseModel):
    id: str = Field(max_length=100)
    conversation: str
    text: str = Field(min_length=1, max_length=10000)


@app.post("/api/v1/replies")
async def reply(data: Reply, request: Request):
    user = identity(request)["user"]
    with connect() as c:
        phone = c.execute(
            "SELECT * FROM devices WHERE user=? AND revoked=0 AND last_seen>?",
            (user, time.time() - 30),
        ).fetchone()
        if not phone or not capabilities.get(phone["id"], {}).get(data.conversation):
            raise HTTPException(409, "Phone offline or notification reply unavailable")
        c.execute(
            'INSERT OR IGNORE INTO commands VALUES (?,?,?,?,?,"pending","",?)',
            (
                digest(user + ":" + data.id),
                user,
                phone["id"],
                data.conversation,
                encrypt(data.text),
                time.time(),
            ),
        )
    if phone["id"] in connections:
        connections[phone["id"]].set()
    return {"id": digest(user + ":" + data.id)}


@app.delete("/api/v1/conversations/{id_}")
def delete_conversation(id_: str, request: Request):
    user = identity(request)["user"]
    with connect() as c:
        c.execute("DELETE FROM messages WHERE user=? AND conversation=?", (user, id_))
        c.execute("DELETE FROM commands WHERE user=? AND conversation=?", (user, id_))
        c.execute("DELETE FROM conversations WHERE user=? AND id=?", (user, id_))
    return {"ok": True}


def parse_import(platform, filename, raw, title):
    """Parse official exports only. Import IDs are scoped to the file, avoiding text-only dedupe."""
    result = []
    filehash = hashlib.sha256(raw).hexdigest()

    def add(cid, name, sender, text, timestamp, outgoing, key):
        result.append(
            Message(
                id="import:" + filehash + ":" + str(key),
                conversation=cid,
                platform=platform,
                title=name,
                kind="unknown",
                sender=sender,
                text=text,
                time=timestamp,
                outgoing=outgoing,
                source="import",
            )
        )

    if platform == "line":
        date = None
        for n, line in enumerate(raw.decode("utf-8-sig").splitlines()):
            match = re.match(r"^(\d{4})[/.\-年](\d{1,2})[/.\-月](\d{1,2})", line)
            if match:
                date = tuple(map(int, match.groups()))
                continue
            fields = line.split("\t", 2)
            clock = re.match(
                r"^(上午|下午|AM|PM)?\s*(\d{1,2}):(\d{2})$", fields[0], re.IGNORECASE
            )
            if date and len(fields) == 3 and clock:
                period, hour, minute = clock.groups()
                hour, minute = int(hour), int(minute)
                if period:
                    hour = hour % 12 + (12 if period.lower() in ("下午", "pm") else 0)
                add(
                    "import:" + filehash,
                    title,
                    fields[1],
                    fields[2],
                    datetime(
                        *date, hour, minute, tzinfo=ZoneInfo("Asia/Taipei")
                    ).timestamp(),
                    False,
                    n,
                )
            elif result and line and not line.startswith("["):
                result[-1].text += "\n" + line
    else:
        files = [(filename, raw)]
        if zipfile.is_zipfile(io.BytesIO(raw)):
            with zipfile.ZipFile(io.BytesIO(raw)) as z:
                if sum(i.file_size for i in z.infolist()) > 100_000_000:
                    raise ValueError("Export exceeds 100 MB expanded limit")
                files = [
                    (i.filename, z.read(i))
                    for i in z.infolist()
                    if i.filename.endswith(".json") and i.file_size < 20_000_000
                ]
        for path, body in files:
            obj = json.loads(body)
            if platform == "instagram" and isinstance(obj, dict) and "messages" in obj:
                name = obj.get("title", title)
                for n, m in enumerate(obj["messages"]):
                    text = m.get("content") or "[附件／非文字訊息]"
                    add(
                        "import:"
                        + (path.rsplit("/", 1)[0] if "/" in path else filehash),
                        name,
                        m.get("sender_name", "未知"),
                        text,
                        m.get("timestamp_ms", 0) / 1000,
                        False,
                        path + ":" + str(n),
                    )
            elif (
                platform == "discord"
                and "/messages" in path.lower()
                and isinstance(obj, list)
            ):
                for n, m in enumerate(obj):
                    if not isinstance(m, dict) or not (
                        "Contents" in m or "contents" in m
                    ):
                        continue
                    stamp = m.get("Timestamp", m.get("timestamp", ""))
                    ts = datetime.fromisoformat(
                        stamp.replace("Z", "+00:00")
                    ).timestamp()
                    add(
                        "import:"
                        + (path.rsplit("/", 1)[0] if "/" in path else filehash),
                        path.rsplit("/", 1)[0],
                        "我",
                        m.get("Contents", m.get("contents", "")) or "[附件]",
                        ts,
                        True,
                        m.get("ID", path + ":" + str(n)),
                    )
    return result


@app.post("/api/v1/imports")
async def import_file(
    request: Request,
    file: UploadFile,
    platform: str,
    title: str = "匯入對話",
    preview: bool = True,
    own_name: str = "",
    conversation: str = "",
):
    user = identity(request)["user"]
    if platform not in ("line", "instagram", "discord"):
        raise HTTPException(400, "Unsupported platform")
    raw = await file.read(20_000_001)
    if len(raw) > 20_000_000:
        raise HTTPException(413, "20 MB file limit")
    try:
        messages = parse_import(platform, file.filename or "", raw, title)
        if len(messages) > 100000:
            raise ValueError("Too many messages")
        if own_name:
            for m in messages:
                m.outgoing = m.sender == own_name
    except (ValueError, KeyError, TypeError, UnicodeError, zipfile.BadZipFile) as e:
        raise HTTPException(400, "Invalid export format: " + type(e).__name__)
    hash_ = hashlib.sha256(raw).hexdigest()
    with connect() as c:
        exists = c.execute(
            "SELECT 1 FROM imports WHERE hash=? AND user=?", (hash_, user)
        ).fetchone()
        if conversation:
            target = c.execute(
                "SELECT * FROM conversations WHERE id=? AND user=? AND platform=?",
                (conversation, user, platform),
            ).fetchone()
            if not target:
                raise HTTPException(400, "Invalid destination conversation")
        if not preview and not exists:
            for m in messages:
                cid = save(c, user, m)
                if conversation:
                    c.execute(
                        "UPDATE messages SET conversation=? WHERE id=? AND user=?",
                        (
                            conversation,
                            digest(user + ":" + m.platform + ":" + m.id),
                            user,
                        ),
                    )
                    c.execute(
                        "DELETE FROM conversations WHERE id=? AND NOT EXISTS (SELECT 1 FROM messages WHERE conversation=?)",
                        (cid, cid),
                    )
            c.execute("INSERT INTO imports VALUES (?,?)", (hash_, user))
    return {
        "count": len(messages),
        "already_imported": bool(exists),
        "preview": [m.model_dump() for m in messages[:20]],
        "limitations": "Discord 僅含自己傳出的訊息；通知及匯出可能缺少附件與歷史內容。匯入後請確認對話及本人身分。",
    }
