import base64
import importlib.util
import json
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

spec = importlib.util.spec_from_file_location(
    "inbox", Path(__file__).parents[1] / "main.py"
)
m = importlib.util.module_from_spec(spec)
spec.loader.exec_module(m)


@pytest.fixture
def client(tmp_path, monkeypatch):
    monkeypatch.setattr(m, "DB", str(tmp_path / "db.sqlite"))
    key = tmp_path / "key"
    key.write_text(base64.b64encode(b"k" * 32).decode())
    monkeypatch.setattr(m, "KEY_FILE", str(key))
    m.capabilities.clear()
    with TestClient(m.app, base_url=m.ORIGIN) as client:
        with m.connect() as c:
            c.execute(
                "INSERT INTO sessions VALUES (?,?,?)",
                (m.digest("test"), "1", m.time.time() + 1000),
            )
            c.execute(
                "INSERT INTO sessions VALUES (?,?,?)",
                (m.digest("other"), "2", m.time.time() + 1000),
            )
        client.cookies.set("message_session", "test")
        client.headers["origin"] = m.ORIGIN
        yield client


def test_pair_one_time_and_dedupe(client):
    code = client.post("/api/v1/pair").json()["code"]
    paired = client.post("/api/v1/device/pair", json={"code": code}).json()
    assert client.post("/api/v1/device/pair", json={"code": code}).status_code == 400
    headers = {"Authorization": "Bearer " + paired["token"]}
    batch = {
        "messages": [
            {
                "id": "one",
                "conversation": "a",
                "platform": "line",
                "title": "Alice",
                "sender": "Alice",
                "text": "private",
                "time": 1,
            }
        ],
        "capabilities": {"line:a": True},
    }
    for _ in range(2):
        assert (
            client.post("/api/v1/device/sync", json=batch, headers=headers).status_code
            == 200
        )
    inbox = client.get("/api/v1/inbox").json()
    assert len(inbox["messages"]) == 1
    cid = inbox["conversations"][0]["id"]
    reply = {"id": "reply-one", "conversation": cid, "text": "hello"}
    for _ in range(2):
        assert client.post("/api/v1/replies", json=reply).status_code == 200
    assert (
        len(
            client.post(
                "/api/v1/device/sync", json={"messages": []}, headers=headers
            ).json()["commands"]
        )
        == 1
    )
    assert (
        client.post(
            "/api/v1/device/sync", json={"messages": []}, headers=headers
        ).json()["commands"]
        == []
    )
    with m.connect() as c:
        assert "private" not in c.execute("SELECT body FROM messages").fetchone()[0]
    client.cookies.set("message_session", "other")
    assert client.get("/api/v1/inbox").json()["messages"] == []
    assert client.post("/api/v1/replies", json=reply).status_code == 409


def test_csrf_and_revocation(client):
    assert (
        client.post(
            "/api/v1/pair", headers={"origin": "https://evil.example"}
        ).status_code
        == 403
    )
    code = client.post("/api/v1/pair").json()["code"]
    device = client.post("/api/v1/device/pair", json={"code": code}).json()
    client.delete("/api/v1/devices/" + device["device_id"])
    assert (
        client.post(
            "/api/v1/device/sync",
            json={"messages": []},
            headers={"Authorization": "Bearer " + device["token"]},
        ).status_code
        == 401
    )


def test_imports(client):
    raw = b"2026/10/03\n12:30\tAlice\thello\ncontinued"
    for preview in ("true", "false", "false"):
        r = client.post(
            "/api/v1/imports?platform=line&preview=" + preview,
            files={"file": ("chat.txt", raw)},
        )
        assert r.status_code == 200
        assert r.json()["count"] == 1
    assert len(client.get("/api/v1/inbox").json()["messages"]) == 1
    assert (
        m.parse_import(
            "instagram",
            "messages.json",
            json.dumps(
                {
                    "title": "A",
                    "messages": [
                        {"sender_name": "A", "timestamp_ms": 1000, "content": "hello"}
                    ],
                }
            ).encode(),
            "A",
        )[0].time
        == 1
    )
    assert (
        client.post(
            "/api/v1/imports?platform=discord", files={"file": ("x.json", b"{broken")}
        ).status_code
        == 400
    )


def test_merge_and_group_safety(client):
    with m.connect() as c:
        first = m.save(
            c,
            "1",
            m.Message(
                id="a",
                conversation="a",
                platform="line",
                title="Alice",
                sender="Alice",
                text="a",
                time=1,
                kind="private",
            ),
        )
        second = m.save(
            c,
            "1",
            m.Message(
                id="b",
                conversation="b",
                platform="instagram",
                title="Alice",
                sender="Alice",
                text="b",
                time=2,
                kind="private",
            ),
        )
        group = m.save(
            c,
            "1",
            m.Message(
                id="g",
                conversation="g",
                platform="discord",
                title="Group",
                sender="Alice",
                text="g",
                time=3,
                kind="group",
            ),
        )
    assert (
        client.post(
            "/api/v1/contacts/merge", json={"ids": [first, group], "person": "Alice"}
        ).status_code
        == 400
    )
    assert (
        client.post(
            "/api/v1/contacts/merge", json={"ids": [first, second], "person": "Alice"}
        ).status_code
        == 200
    )
    assert (
        sum(
            c["person_name"] == "Alice"
            for c in client.get("/api/v1/inbox").json()["conversations"]
        )
        == 2
    )
    assert (
        client.post(
            "/api/v1/contacts/merge", json={"ids": [first, second], "person": None}
        ).status_code
        == 200
    )
    assert len(client.get("/api/v1/inbox").json()["messages"]) == 3
    client.cookies.set("message_session", "other")
    assert (
        client.post(
            "/api/v1/contacts/merge", json={"ids": [first], "person": "Alice"}
        ).status_code
        == 400
    )


def test_websocket_and_offline_reply(client):
    code = client.post("/api/v1/pair").json()["code"]
    device = client.post("/api/v1/device/pair", json={"code": code}).json()
    headers = {"Authorization": "Bearer " + device["token"]}
    batch = {
        "messages": [
            {
                "id": "one",
                "conversation": "a",
                "platform": "line",
                "title": "Alice",
                "sender": "Alice",
                "text": "private",
                "time": 1,
            }
        ],
        "capabilities": {"line:a": True},
    }
    client.post("/api/v1/device/sync", json=batch, headers=headers)
    cid = client.get("/api/v1/inbox").json()["conversations"][0]["id"]
    with client.websocket_connect("/api/v1/device/events", headers=headers) as socket:
        assert (
            client.post(
                "/api/v1/replies",
                json={"id": "r", "conversation": cid, "text": "hello"},
            ).status_code
            == 200
        )
        assert socket.receive_json() == {"type": "sync"}
    with m.connect() as c:
        c.execute("UPDATE devices SET last_seen=0")
    assert (
        client.post(
            "/api/v1/replies", json={"id": "r2", "conversation": cid, "text": "hello"}
        ).status_code
        == 409
    )
    assert client.get("/api/v1/inbox").json()["conversations"][0]["can_reply"] is False


def test_export_zip_and_import_destination(client):
    import io
    import zipfile

    stream = io.BytesIO()
    with zipfile.ZipFile(stream, "w") as z:
        z.writestr(
            "messages/c123/messages.json",
            json.dumps(
                [{"ID": "1", "Timestamp": "2026-10-03T12:00:00Z", "Contents": "mine"}]
            ),
        )
    parsed = m.parse_import("discord", "export.zip", stream.getvalue(), "Discord")
    assert len(parsed) == 1 and parsed[0].outgoing
    with m.connect() as c:
        cid = m.save(
            c,
            "1",
            m.Message(
                id="a",
                conversation="a",
                platform="line",
                title="Alice",
                sender="Alice",
                text="a",
                time=1,
            ),
        )
    raw = b"2026/10/03\n12:30\tMe\thello"
    result = client.post(
        "/api/v1/imports?platform=line&preview=false&own_name=Me&conversation=" + cid,
        files={"file": ("chat.txt", raw)},
    )
    assert result.status_code == 200
    inbox = client.get("/api/v1/inbox").json()
    assert len(inbox["conversations"]) == 1
    assert any(msg["outgoing"] for msg in inbox["messages"])


def test_pairing_cannot_rebind_phone_to_another_owner(client):
    code = client.post("/api/v1/pair").json()["code"]
    assert (
        client.post(
            "/api/v1/device/pair", json={"code": code, "owner": "2"}
        ).status_code
        == 409
    )
    assert (
        client.post(
            "/api/v1/device/pair", json={"code": code, "owner": "1"}
        ).status_code
        == 200
    )


def test_reply_report_is_idempotent_and_preserves_outgoing_history(client):
    code = client.post("/api/v1/pair").json()["code"]
    device = client.post("/api/v1/device/pair", json={"code": code}).json()
    headers = {"Authorization": "Bearer " + device["token"]}
    client.post(
        "/api/v1/device/sync",
        json={
            "messages": [
                {
                    "id": "x",
                    "conversation": "a",
                    "platform": "line",
                    "title": "Alice",
                    "sender": "Alice",
                    "text": "hi",
                    "time": 1,
                }
            ],
            "capabilities": {"line:a": True},
        },
        headers=headers,
    )
    cid = client.get("/api/v1/inbox").json()["conversations"][0]["id"]
    command = client.post(
        "/api/v1/replies", json={"id": "reply", "conversation": cid, "text": "hello"}
    ).json()["id"]
    client.post("/api/v1/device/sync", json={"messages": []}, headers=headers)
    for _ in range(2):
        assert (
            client.post(
                "/api/v1/device/commands/" + command,
                json={"state": "handed_off"},
                headers=headers,
            ).status_code
            == 200
        )
    messages = client.get("/api/v1/inbox").json()["messages"]
    assert (
        len(messages) == 2
        and messages[-1]["body"] == "hello"
        and messages[-1]["outgoing"]
    )
    assert client.delete("/api/v1/conversations/" + cid).status_code == 200
    assert client.get("/api/v1/inbox").json()["commands"] == []


def test_session_exchange_and_cookie_boundary(client, monkeypatch):
    class AuthClient:
        def __init__(self, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            pass

        async def get(self, url, headers):
            return m.httpx.Response(200, json={"id": 9})

    monkeypatch.setattr(m.httpx, "AsyncClient", AuthClient)
    client.cookies.clear()
    response = client.post("/api/v1/session", json={"token": "synthetic"})
    assert response.status_code == 200
    assert (
        "HttpOnly" in response.headers["set-cookie"]
        and "Secure" in response.headers["set-cookie"]
    )
    assert client.get("/api/v1/inbox").status_code == 200
    assert client.delete("/api/v1/session").status_code == 200
    assert client.get("/api/v1/inbox").status_code == 401


def test_separate_confirmations_with_same_name_remain_separate(client):
    ids = []
    with m.connect() as c:
        for i in range(4):
            ids.append(
                m.save(
                    c,
                    "1",
                    m.Message(
                        id=str(i),
                        conversation=str(i),
                        platform="line" if i % 2 == 0 else "instagram",
                        title="Alex",
                        sender="Alex",
                        text="hi",
                        time=i,
                    ),
                )
            )
    for pair in (ids[:2], ids[2:]):
        assert (
            client.post(
                "/api/v1/contacts/merge", json={"ids": pair, "person": "Alex"}
            ).status_code
            == 200
        )
    rows = client.get("/api/v1/inbox").json()["conversations"]
    assert {r["person_name"] for r in rows} == {"Alex"}
    assert len({r["person"] for r in rows}) == 2


def test_contact_name_migration_preserves_existing_messages(client):
    with m.connect() as c:
        cid = m.save(
            c,
            "1",
            m.Message(
                id="legacy",
                conversation="a",
                platform="line",
                title="Alice",
                sender="Alice",
                text="preserve me",
                time=1,
            ),
        )
        c.execute('UPDATE conversations SET person="Alice" WHERE id=?', (cid,))
        c.execute("ALTER TABLE conversations DROP COLUMN person_name")
    m.initialize()
    inbox = client.get("/api/v1/inbox").json()
    assert inbox["conversations"][0]["person_name"] == "Alice"
    assert inbox["messages"][0]["body"] == "preserve me"
