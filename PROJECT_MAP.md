# Message Android — 專案地圖

路徑相對於本檔目錄。先按功能讀第一站，只有涉及跨模組才擴大；程式與地圖不符時以程式為準並更新。

| 功能 | 第一站 | 需要時再看 | 驗證入口 |
| --- | --- | --- | --- |
| Android 入口與真實收件匣 | `app/src/main/java/com/example/MainActivity.kt` | `app/src/main/java/com/example/inbox/InboxScreen.kt` | Android build／裝置畫面 |
| 通知接收、解析與回覆 | `app/src/main/java/com/example/inbox/InboxListener.kt` | 同目錄 `NotificationParser.kt`、`InboxStore.kt` | 合成通知單元測試／實機平台測試 |
| 舊聊天資料與模型（保留，非主流程） | `app/src/main/java/com/example/ui/ChatViewModel.kt` | `app/src/main/java/com/example/data/Database.kt`、`EncryptionHelper.kt` | 舊資料保留 |
| VPS API、同步、登入與匯入 | `server/main.py` | `server/tests/test_inbox.py` | `server/.venv/bin/pytest -q server/tests` |
| 電腦收件匣 | `web/src/main.jsx` | `web/tests/inbox.spec.js` | `npm test`／`npm run build` |
| 建置、簽章與測試 | `app/build.gradle.kts` | `gradle/wrapper`、`app/src/test`、`app/src/androidTest` | `./gradlew test assembleDebug` |
| VPS 發布與服務 | `deploy/` | `README.md` 部署段 | 健康端點／HTTPS／401 邊界 |

## 部署與交付入口

Android 交付 debug APK；正式簽章依 app/build.gradle.kts 環境設定。
網頁 https://message.nex11.me/；發布來源 `web/dist/` → `/var/www/message.nex11.me`。
後端 `nex11-message.service` 使用 `server/`，loopback 8190；Nginx 8191；專用 `cloudflared-message.service`。
正式資料與金鑰在庫外，不把本機未驗證變更一起發布。

## 最近更新

每輪修改後核對並新增一筆，最多 20 筆，最新在前；純討論與唯讀查詢不新增。

- 2026-12-25：合併網頁歡迎頁與工具列改版、Xiaomi 15 實機測試紀錄與 Android 通知修復／回歸測試，並拆分實機 `InboxScreenTest` 與模擬器 `SyntheticInboxScreenTest`；單元、網頁與後端測試全數通過。
- 2026-10-26：修正 `ExampleInstrumentedTest` 套件名稱與 `InboxScreenTest` Compose 規則並於 Xiaomi 15 (Android 16) 通過實機測試；更新 `docs/PLATFORM_SUPPORT.md` 實機環境資訊。
- 2026-10-04：修正舊 Android 通知解析相容性、原 app 開啟備援、震動權限與深色系統列；修復測試並新增 Android 儲存／操作測試，結果記錄於 `test-reports/2026-10-04/REPAIR_RESULTS.md`。
- 2026-10-03：聯絡人合併改用獨立識別碼，保留同名聯絡人的分離與既有資料；功能入口不變。
- 2026-10-03：新增 `.gitattributes` 固定 Gradle wrapper 換行格式；功能入口不變。
- 2026-10-03：新增 Android 真實通知收件匣、VPS 加密同步 API、電腦網頁及歷史匯入；補齊 Gradle wrapper 與隔離測試，舊聊天資料保留。
- 2026-09-29：核對功能入口、驗證與部署方式，建立精簡導航並統一 Codex 工作規則。
