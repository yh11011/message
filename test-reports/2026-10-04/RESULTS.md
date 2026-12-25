# 測試結果 — 2026-10-04（Asia/Taipei）

受測版本：`5514282adca71fd8976c479abe6712fc3dffc1c0`。執行前 Git 工作目錄乾淨；此次未修改產品程式或測試程式。

| 項目 | 結果 | 證據 |
| --- | --- | --- |
| Android 單元／Robolectric 測試 | 5 項通過，0 失敗 | `android-unit-results/`、`android-fresh.log` |
| Android debug APK 建置 | 成功；建置輸出為 UP-TO-DATE | `android.log` |
| 後端 pytest | 11 項通過，1 個棄用警告 | `server.log`、`server.xml` |
| 網頁 Playwright | 2 項通過、1 項失敗 | `web-test.log`、`web-error-context.md` |
| 網頁 production build | 成功 | `web-build.log` |
| Android 實機 instrumentation／通知與回覆 | 未執行 | 偵測到連接手機；本輪未安裝 APK 或操作私人資料 |

## 執行命令與環境

- Windows PowerShell、JDK 17.0.18、Gradle wrapper 9.3.1；Android SDK 已有 android-36.1。
- `./gradlew.bat test assembleDebug --console=plain`：退出碼 0；單元測試由快取取得。
- `./gradlew.bat testDebugUnitTest --rerun-tasks --console=plain`：退出碼 0，32 個工作實際執行，耗時 1 分 2 秒，確認此次重新執行測試。
- `server/.venv/Scripts/python.exe -m pytest -q server/tests --junitxml=test-reports/2026-10-04/server.xml`：退出碼 0，測試使用臨時資料庫與合成資料。
- 在 `web/` 執行 `npm.cmd test`：退出碼 1，headless Chromium、localhost 測試伺服器、模擬 API。
- 在 `web/` 執行 `npm.cmd run build`：退出碼 0。

## 失敗與警告

網頁失敗案例：`merged conversation keeps platform target and preserves an offline draft`，位置 `web/tests/inbox.spec.js:73`。`getByText("測試訊息", { exact: true })` 匹配到兩個元素，Playwright strict mode 報錯；畫面中的 LINE 與 IG 測試訊息各重複兩次。

靜態核對發現測試 mock 每次呼叫 `/inbox` 都回傳相同訊息，未處理 `after`；前端輪詢以追加方式處理增量資料。正式後端 `server/main.py` 依 `seq > after` 過濾。這是測試 mock 與 API 合約不一致的線索，尚不能由此判定正式環境有同樣缺陷。該案例後續的平台選擇與離線草稿驗證未完成，需修正模擬資料後重跑。

後端警告：Starlette TestClient 使用 httpx 的方式被標示棄用。Android 測試編譯警告：NotificationParserTest 使用已棄用的 StatusBarNotification 建構子。兩者未造成此次測試失敗。

## APK 交付與範圍

APK：`app/build/outputs/apk/debug/app-debug.apk`，12,185,616 bytes。

SHA256：`6886E12B7C1B0D0E1DD5B1AC264F793DBADE5C96958F27B7982AC56C01A6A223`。

此次 assembleDebug 使用既有有效輸出，APK 最後修改時間為 2026-10-03 22:48:24。沒有發布到 VPS、沒有正式簽章或實機端到端驗證。整體結果為「部分通過」，不宣稱全數測試成功。
