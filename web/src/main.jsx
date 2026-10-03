import React, { useState, useEffect, useRef } from "react";
import { createRoot } from "react-dom/client";
import "./style.css";
const api = async (path, options = {}) => {
  const r = await fetch("/api/v1" + path, {
    ...options,
    headers: {
      ...(options.body instanceof FormData
        ? {}
        : { "Content-Type": "application/json" }),
      ...options.headers,
    },
  });
  const data = await r.json();
  if (!r.ok)
    throw Object.assign(
      new Error(
        typeof data.detail === "string" ? data.detail : "請檢查輸入內容",
      ),
      { status: r.status },
    );
  return data;
};
function App() {
  const [ready, setReady] = useState(false),
    [error, setError] = useState(""),
    [data, setData] = useState({
      conversations: [],
      messages: [],
      commands: [],
    }),
    [selected, setSelected] = useState(""),
    [query, setQuery] = useState(""),
    [platform, setPlatform] = useState(""),
    [draft, setDraft] = useState(""),
    [phones, setPhones] = useState([]),
    [pair, setPair] = useState(""),
    [mergeIds, setMergeIds] = useState([]),
    [name, setName] = useState(""),
    [file, setFile] = useState(null),
    [importPlatform, setImportPlatform] = useState("line"),
    [preview, setPreview] = useState(null),
    [ownName, setOwnName] = useState(""),
    [destination, setDestination] = useState("");
  const cachedMessages = useRef([]);
  const refreshing = useRef(false);
  const generation = useRef(0);
  const run = async (fn) => {
    try {
      setError("");
      await fn();
    } catch (e) {
      if (e.status === 401) {
        generation.current++;
        cachedMessages.current = [];
        setReady(false);
        setData({ conversations: [], messages: [], commands: [] });
        setError("請使用 NEX11 帳號登入");
      } else setError(e.message);
    }
  };
  const refresh = async () => {
    if (refreshing.current) return;
    refreshing.current = true;
    const current = generation.current;
    try {
      let after = cachedMessages.current.at(-1)?.seq || 0;
      const all = [...cachedMessages.current];
      for (;;) {
        const d = await api("/inbox?after=" + after);
        if (current !== generation.current) return;
        all.push(...d.messages);
        if (d.messages.length < 1000) {
          const valid = new Set(d.conversations.map((c) => c.id));
          cachedMessages.current = all.filter((m) => valid.has(m.conversation));
          setData({ ...d, messages: cachedMessages.current });
          break;
        }
        after = d.messages.at(-1).seq;
      }
      const devices = await api("/devices");
      if (current !== generation.current) return;
      setPhones(devices);
      setReady(true);
    } finally {
      refreshing.current = false;
    }
  };
  useEffect(() => {
    run(async () => {
      const url = new URL(location.href),
        token = url.searchParams.get("token");
      if (token) {
        history.replaceState({}, "", location.pathname);
        await api("/session", {
          method: "POST",
          body: JSON.stringify({ token }),
        });
      }
      await refresh();
    });
    const timer = setInterval(() => run(refresh), 5000);
    return () => clearInterval(timer);
  }, []);
  const groups = new Map();
  for (const c of data.conversations) {
    const key = c.person || c.id;
    if (!groups.has(key))
      groups.set(key, { key, title: c.person_name || c.title, items: [] });
    groups.get(key).items.push(c);
  }
  const group = groups.get(selected),
    ids = group?.items.map((c) => c.id) || [],
    messages = data.messages.filter(
      (m) =>
        ids.includes(m.conversation) &&
        (!query || m.body.includes(query) || m.sender.includes(query)),
    ),
    [target, setTarget] = useState("");
  useEffect(() => {
    setTarget(group?.items[0]?.id || "");
    setDraft(localStorage.getItem("draft:" + selected) || "");
  }, [selected]);
  const importFile = async (commit = false) => {
    if (!file) throw Error("請選擇匯出檔");
    const body = new FormData();
    body.append("file", file);
    const p = await api(
      "/imports?platform=" +
        importPlatform +
        "&title=" +
        encodeURIComponent(name || file.name) +
        "&own_name=" +
        encodeURIComponent(ownName) +
        "&conversation=" +
        encodeURIComponent(destination) +
        "&preview=" +
        !commit,
      { method: "POST", body },
    );
    setPreview(p);
    if (commit) await refresh();
  };
  const suggestions = [];
  const norm = (s) => s.trim().toLocaleLowerCase();
  for (let i = 0; i < data.conversations.length; i++)
    for (let j = i + 1; j < data.conversations.length; j++) {
      const a = data.conversations[i],
        b = data.conversations[j];
      if (
        a.kind !== "group" &&
        b.kind !== "group" &&
        !a.person &&
        !b.person &&
        a.platform !== b.platform &&
        norm(a.title) === norm(b.title)
      )
        suggestions.push([a, b]);
    }
  return (
    <>
      <header>
        <div>
          <small>NEX11 · 私人訊息中心</small>
          <h1>把對話放在一起</h1>
          <a href="/downloads/message-debug.apk">下載 Android 測試版</a>
        </div>
        {ready && (
          <button
            onClick={() =>
              run(async () => {
                await api("/session", { method: "DELETE" });
                generation.current++;
                cachedMessages.current = [];
                setPair("");
                setSelected("");
                setReady(false);
                setData({ conversations: [], messages: [], commands: [] });
              })
            }
          >
            登出
          </button>
        )}
      </header>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {!ready ? (
        <section className="welcome">
          <h2>登入你的訊息中心</h2>
          <p>LINE、Instagram 與 Discord，保留來源，集中整理。</p>
          <a
            className="button"
            href={
              "https://login.nex11.me/?next=" +
              encodeURIComponent(location.origin + "/")
            }
          >
            使用 NEX11 帳號登入
          </a>
        </section>
      ) : (
        <>
          <section className="tools">
            <details>
              <summary>手機配對與連線</summary>
              <button
                onClick={() =>
                  run(async () =>
                    setPair((await api("/pair", { method: "POST" })).code),
                  )
                }
              >
                產生五分鐘配對碼
              </button>
              {pair && (
                <p>
                  <code>{pair}</code>
                </p>
              )}
              {phones.map((p) => (
                <p key={p.id}>
                  {p.name} ·{" "}
                  {p.revoked
                    ? "已解除"
                    : Date.now() / 1000 - p.last_seen < 30
                      ? "在線"
                      : "離線"}{" "}
                  {!p.revoked && (
                    <button
                      onClick={() =>
                        run(async () => {
                          await api("/devices/" + p.id, { method: "DELETE" });
                          await refresh();
                        })
                      }
                    >
                      解除綁定
                    </button>
                  )}
                </p>
              ))}
              <p>
                Android
                手機接收訊息並執行回覆；通知沒有回覆動作時，請從手機開啟原 app。
              </p>
            </details>
            <details>
              <summary>匯入過去聊天</summary>
              <select
                value={importPlatform}
                onChange={(e) => {
                  setImportPlatform(e.target.value);
                  setDestination("");
                  setPreview(null);
                }}
              >
                {["line", "instagram", "discord"].map((p) => (
                  <option key={p}>{p}</option>
                ))}
              </select>
              <input
                type="file"
                accept=".txt,.json,.zip"
                onChange={(e) => {
                  setFile(e.target.files[0]);
                  setPreview(null);
                }}
              />
              <input
                placeholder="對話名稱"
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  setPreview(null);
                }}
              />
              <input
                placeholder="匯出檔中自己的名稱（選填）"
                value={ownName}
                onChange={(e) => {
                  setOwnName(e.target.value);
                  setPreview(null);
                }}
              />
              <select
                value={destination}
                onChange={(e) => {
                  setDestination(e.target.value);
                  setPreview(null);
                }}
              >
                <option value="">建立獨立匯入對話</option>
                {data.conversations
                  .filter((c) => c.platform === importPlatform)
                  .map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.title}
                    </option>
                  ))}
              </select>
              <button onClick={() => run(() => importFile())}>預覽匯入</button>
              {preview && (
                <>
                  <p>
                    {preview.count} 則 ·{" "}
                    {preview.already_imported ? "已匯入" : ""}
                  </p>
                  <p>{preview.limitations}</p>
                  <pre>
                    {preview.preview
                      .map((m) => m.sender + "：" + m.text)
                      .join("\n")}
                  </pre>
                  <button
                    disabled={preview.already_imported || !preview.count}
                    onClick={() => run(() => importFile(true))}
                  >
                    確認匯入
                  </button>
                </>
              )}
            </details>
            <details>
              <summary>聯絡人合併</summary>
              <p>同名只作為建議，請確認身分。群組不合併進個人對話。</p>
              {suggestions.map(([a, b]) => (
                <button
                  key={a.id + b.id}
                  onClick={() => {
                    setMergeIds([a.id, b.id]);
                    setName(a.title);
                  }}
                >
                  建議：{a.title} · {a.platform} + {b.platform}（名稱相同）
                </button>
              ))}
              {data.conversations
                .filter((c) => c.kind !== "group")
                .map((c) => (
                  <label key={c.id}>
                    <input
                      type="checkbox"
                      checked={mergeIds.includes(c.id)}
                      onChange={(e) =>
                        setMergeIds(
                          e.target.checked
                            ? [...mergeIds, c.id]
                            : mergeIds.filter((id) => id !== c.id),
                        )
                      }
                    />
                    {c.title} · {c.platform}
                  </label>
                ))}
              <input
                placeholder="合併後姓名"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
              <button
                disabled={mergeIds.length < 2 || !name.trim()}
                onClick={() =>
                  run(async () => {
                    await api("/contacts/merge", {
                      method: "POST",
                      body: JSON.stringify({
                        ids: mergeIds,
                        person: name.trim(),
                      }),
                    });
                    setMergeIds([]);
                    await refresh();
                  })
                }
              >
                確認為同一人
              </button>
              <button
                disabled={!mergeIds.length}
                onClick={() =>
                  run(async () => {
                    await api("/contacts/merge", {
                      method: "POST",
                      body: JSON.stringify({ ids: mergeIds, person: null }),
                    });
                    await refresh();
                  })
                }
              >
                解除選取的合併
              </button>
              <button
                disabled={!mergeIds.length}
                onClick={() =>
                  run(async () => {
                    await api("/contacts/merge", {
                      method: "POST",
                      body: JSON.stringify({
                        ids: mergeIds,
                        person: null,
                        kind: "group",
                      }),
                    });
                    setMergeIds([]);
                    await refresh();
                  })
                }
              >
                標記為群組
              </button>
            </details>
          </section>
          <main>
            <aside>
              <h2>收件匣</h2>
              <select
                value={platform}
                onChange={(e) => setPlatform(e.target.value)}
              >
                <option value="">所有平台</option>
                {["line", "instagram", "discord"].map((p) => (
                  <option key={p}>{p}</option>
                ))}
              </select>
              {[...groups.values()]
                .filter(
                  (g) =>
                    !platform || g.items.some((c) => c.platform === platform),
                )
                .map((g) => (
                  <button
                    className={
                      "conversation " + (selected === g.key ? "active" : "")
                    }
                    key={g.key}
                    onClick={() => setSelected(g.key)}
                  >
                    <strong>{g.title}</strong>
                    <small>
                      {g.items
                        .map(
                          (c) =>
                            c.platform + (c.kind === "group" ? " · 群組" : ""),
                        )
                        .join(" / ")}
                    </small>
                  </button>
                ))}
              {!groups.size && (
                <p>尚未收到訊息。配對手機或匯入聊天開始使用。</p>
              )}
            </aside>
            <article>
              {group ? (
                <>
                  <h2>{group.title}</h2>
                  <input
                    placeholder="搜尋這段對話"
                    value={query}
                    onChange={(e) => setQuery(e.target.value)}
                  />
                  <div className="messages">
                    {messages
                      .sort((a, b) => a.time - b.time)
                      .map((m) => (
                        <div
                          className={
                            "message " + (m.outgoing ? "outgoing" : "")
                          }
                          key={m.id}
                        >
                          <small>
                            {
                              data.conversations.find(
                                (c) => c.id === m.conversation,
                              )?.platform
                            }{" "}
                            · {m.sender} ·{" "}
                            {new Date(m.time * 1000).toLocaleString()} ·{" "}
                            {m.source === "import"
                              ? "歷史匯入"
                              : m.source === "reply"
                                ? "已交給來源 app"
                                : "通知"}
                          </small>
                          <p>{m.body}</p>
                        </div>
                      ))}
                  </div>
                  <footer>
                    <select
                      value={target}
                      onChange={(e) => setTarget(e.target.value)}
                    >
                      {group.items.map((c) => (
                        <option value={c.id} key={c.id}>
                          {c.platform} · {c.title}
                          {!c.can_reply ? "（目前無法回覆）" : ""}
                        </option>
                      ))}
                    </select>
                    <textarea
                      placeholder="輸入文字回覆；草稿會保存在這台電腦"
                      value={draft}
                      onChange={(e) => {
                        setDraft(e.target.value);
                        localStorage.setItem(
                          "draft:" + selected,
                          e.target.value,
                        );
                      }}
                    />
                    <button
                      disabled={
                        !draft.trim() ||
                        !data.conversations.find((c) => c.id === target)
                          ?.can_reply
                      }
                      onClick={() =>
                        run(async () => {
                          await api("/replies", {
                            method: "POST",
                            body: JSON.stringify({
                              id: crypto.randomUUID(),
                              conversation: target,
                              text: draft,
                            }),
                          });
                          setDraft("");
                          localStorage.removeItem("draft:" + selected);
                          await refresh();
                        })
                      }
                    >
                      交給手機回覆
                    </button>
                    {data.commands
                      .filter((c) => ids.includes(c.conversation))
                      .slice(0, 5)
                      .map((c) => (
                        <p key={c.id}>
                          {
                            {
                              pending: "等待手機",
                              claimed: "手機處理中",
                              handed_off: "已交給來源 app（未確認送達）",
                              failed: "傳送失敗",
                              unknown: "結果不明，請查看原 app",
                            }[c.state]
                          }{" "}
                          {c.detail}
                        </p>
                      ))}
                    <button
                      onClick={() =>
                        run(async () => {
                          if (
                            window.confirm(
                              "刪除選取平台的訊息？此操作無法復原。",
                            )
                          ) {
                            await api("/conversations/" + target, {
                              method: "DELETE",
                            });
                            await refresh();
                          }
                        })
                      }
                    >
                      刪除選取平台紀錄
                    </button>
                  </footer>
                </>
              ) : (
                <div className="empty">
                  <h2>選擇一段對話</h2>
                  <p>跨平台訊息會保留平台標示。歷史匯入不代表完整聊天備份。</p>
                </div>
              )}
            </article>
          </main>
        </>
      )}
    </>
  );
}
createRoot(document.getElementById("root")).render(<App />);
