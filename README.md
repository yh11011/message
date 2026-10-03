# NEX11 Message

Android 收集 LINE、Instagram、Discord 的訊息通知，透過這台 VPS 集中保存；電腦網頁提供跨平台聯絡人合併、搜尋、歷史匯入及文字回覆。

## 開始使用

1. 開啟 https://message.nex11.me/，使用 NEX11 帳號登入。
2. 下載並安裝網頁提供的 debug APK；在 Android app 點選「設定通知存取權限」，授權 NEX11 訊息整理。
3. 在網頁展開「手機配對與連線」，產生五分鐘配對碼，貼到手機完成配對。一個帳號先綁定一台收訊手機。
4. 使用測試對話傳送新訊息，確認收件匣出現正確來源，再開始日常使用。
5. 在「聯絡人合併」確認系統同名建議或手動選取對話。群組保持獨立；無法辨識的對話可手動標記為群組。

訊息來自 Android 通知，不是各平台完整同步 API。關閉通知、隱藏預覽、平台通知內容缺少資訊，或手機未在線，都可能造成缺項。原始對話無穩定 ID 時會保守分開顯示，避免誤合併。

## 回覆與歷史

- 手機及網頁優先使用原始通知提供的文字回覆動作。合併後仍明確選擇平台／原始對話；不支援或通知失效時，從手機開啟原 app。
- 「已交給來源 app」不代表送達。結果不明時請查看原 app，不會自動重送。手機離線時，網頁停用傳送並保留本機草稿。
- LINE 匯入 UTF-8 聊天 `.txt`；目前解析年月日與 24 小時制或上午／下午、tab 分隔的訊息。Instagram 匯入訊息 JSON 或包含訊息 JSON 的 ZIP。Discord 匯入官方資料包 ZIP 中的訊息 JSON，僅補入自己傳出的訊息。
- 先預覽，再確認匯入。可指定既有同平台對話，以及匯出檔中自己的名稱；未指定時保留獨立對話。相同檔案重複匯入不增加副本；不同來源不僅憑相同文字自動去重。
- 上傳限制 20 MB，ZIP 解壓後上限 100 MB、每次最多 100,000 則。原始檔只在記憶體解析，不寫入正式檔案目錄。

## 開發與驗證

Android 使用 JDK 17、Gradle 9.3.1、Android SDK 36.1／Build Tools 36；已提供 Gradle wrapper。設定本機 `local.properties` 的 `sdk.dir`：

```sh
./gradlew test assembleDebug
./gradlew assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest  # 需已授權測試手機
```

debug 使用 Android 標準 debug keystore；正式簽章沿用 `app/build.gradle.kts` 環境設定。若既有安裝簽章不同，應使用原簽章更新，不透過解除安裝清除歷史。

```sh
python3 -m venv server/.venv
server/.venv/bin/pip install -r server/requirements.lock
server/.venv/bin/pytest -q server/tests
cd web
npm ci
npm test              # 隔離的合成訊息瀏覽器測試
npm run build
```

瀏覽器測試需 Playwright Chromium；未安裝時執行 `npx playwright install chromium`。Android 通知解析單元測試使用合成通知；Compose 畫面驗證放在裝置測試，避免把主機模擬器結果當成實機支援證據。

## 架構與保存

- Android 通知入口：`app/src/main/java/com/example/inbox/`。新收件匣使用獨立 SQLite 資料庫，AES-GCM／Android Keystore 加密；舊 Room 資料庫與原始加密格式保留，不混入真實收件匣。新 SQLite v1→v2 有明確 migration，禁用聊天資料自動備份／裝置轉移。
- API：`server/main.py`，`/api/v1/`。包含專用工作階段、一次性配對、裝置同步／增量收件匣、WebSocket 喚醒、聯絡人合併／解除、匯入及回覆命令。手機先持久化命令執行標記，避免重複執行。
- 網頁：`web/src/`。群組不合併進個人私訊；手機與網頁呈現確認後的姓名與平台來源。
- VPS 資料：`/var/lib/nex11-message/inbox.sqlite`；AES-GCM 儲存金鑰：`/etc/nex11-message/storage.key`，分開管理、不進 Git。伺服器受信任且可解密，並非跨裝置端對端加密。
- 撤銷手機後停止同步與回覆；手機解除本機配對保留資料，只允許重新綁定原帳號。網頁刪除對話也刪除其回覆命令，手機下次同步移除已上傳的本機內容，保留去重標記。

## 部署

`deploy/` 提供 systemd／Nginx 範本。後端 `nex11-message.service` 綁定 `127.0.0.1:8190`；專用 Nginx 綁定 `127.0.0.1:8191`，靜態檔位於 `/var/www/message.nex11.me`。`cloudflared-message.service` 使用機器外部管理的私密 Tunnel 設定，僅路由此網域。

先通過測試與建置，commit／push 後複製 `web/dist/` 至發布目錄並重啟後端。不要複製未驗證的其他修改。驗證 `/api/v1/health`、未登入 `/api/v1/inbox` 的 401、HTTPS 首頁、深層連結與靜態檔案。

備份時需一起保留資料庫與金鑰，但分開存取管理；遺失金鑰無法解密。SQLite 使用中的備份應透過 SQLite backup API，不能只複製活躍的資料庫主檔。不要將聊天內容、配對碼、token、金鑰或匯出檔加入 Git／診斷紀錄。
