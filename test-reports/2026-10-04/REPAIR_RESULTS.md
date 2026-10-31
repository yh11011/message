# APP 功能驗證與維修 — 2026-10-04（Asia/Taipei）

本檔接續初始 `RESULTS.md`，記錄工作目錄修正後的最新驗證。基底 commit：`5514282adca71fd8976c479abe6712fc3dffc1c0`；修改尚未提交或發布。

## 修正

1. 通知解析原本使用 API 30 才提供的方法，可能使 Android 7–10 崩潰；改用 AndroidX NotificationCompat，並把空白附件內容顯示成附件提示。
2. 通知沒有 contentIntent 時，「開啟原 app」原本誤判成功；現在回傳失敗，讓畫面執行原 app 啟動備援。
3. 補上舊聊天模組震動所需的 VIBRATE 權限。
4. 主畫面固定深色主題，但系統列依系統淺色主題使用深色圖示；現在明確使用深色背景適用的系統列樣式。
5. Android instrumentation 的套件名稱修正為實際 applicationId。
6. 網頁測試 mock 現在依 after 游標回傳增量訊息，消除重複資料造成的測試失敗。
7. 本機 local.properties 修正 SDK 路徑冒號跳脫；此設定不提交。

## 驗證結果與功能範圍

| 功能 | 驗證方式 | 結果 |
| --- | --- | --- |
| 啟動、配對提示、空白配對碼停用 | Android 隔離模擬器操作測試、啟動畫面檢視 | 通過 |
| 本機訊息列表、搜尋、平台篩選 | 合成 LINE／Discord 訊息與 Compose 操作 | 通過 |
| 無通知回覆動作時禁止回覆、原 app 不存在時提示 | Compose 操作與通知動作單元測試 | 通過 |
| 有效回覆 PendingIntent、動作取消、缺少開啟動作 | Robolectric 合成通知 | 通過；只驗證交付動作，不宣稱送達 |
| 解除本機配對、保留 owner 識別 | 隔離模擬器操作 | 通過 |
| 通知排除其他 app／群組摘要、跨平台分離與去重 | Robolectric 通知解析 | 通過 |
| MessagingStyle 發送者、本人訊息、附件 | Android API 24、28、34 的 Robolectric 測試 | 通過 |
| 加密保存、重複訊息去重、重開資料庫、上傳旗標 | 真正 AndroidKeyStore／SQLite 隔離模擬器測試 | 通過 |
| 回覆指令 claim、重啟後不重複回覆、回報旗標 | 隔離模擬器儲存測試 | 通過 |
| 快取、對話映射、刪除已上傳紀錄時保留待同步訊息 | 隔離模擬器儲存測試 | 通過 |
| v1→v2 資料庫升級保留歷史與映射 | 隔離模擬器儲存測試 | 通過 |
| 網頁合併對話、回覆目標、不可回覆狀態、重新載入草稿、同名聯絡人分離、登入邊界 | Playwright 合成 API | 3 項通過 |
| 後端配對、同步去重、撤銷、匯入、合併、回覆回報、登入與歷史保留 | pytest 臨時資料庫 | 前輪 11 項通過；後端未修改 |
| 正式服務健康與未登入存取邊界 | 不帶憑證的唯讀 GET | health=200；inbox/device inbox=401 |
| 真實手機配對／授權、LINE／Instagram／Discord 真實通知、VPS 雙向同步與回覆送達 | 需要專用測試帳號與對話 | 待使用者提供平台、裝置與配對狀態後執行 |

Android 單元測試共 11 項通過；隔離裝置 instrumentation 共 8 項通過。測試裝置：`emulator-5580`，全新 `Message_Test`，API 36.1 x86_64；目前連接的私人手機沒有安裝、卸載、改設定或讀取聊天資料。

## 執行與證據

- `gradlew.bat test assembleDebug lintDebug --console=plain`：成功，`android-delivery-build.log`。
- `gradlew.bat assembleDebugAndroidTest --console=plain`：成功，`android-safe-test-build.log`。
- 明確指定 emulator-5580 安裝 app 與測試 APK，執行 `adb -s emulator-5580 shell am instrument -w -e syntheticData true com.aistudio.omnichat.vkbytz.test/androidx.test.runner.AndroidJUnitRunner`。結果：`android-delivery-instrumentation.log`。
- 合成資料測試必須同時符合模擬器與 `syntheticData=true`，否則在任何清除資料動作前拒絕執行；不要在日常手機執行這組測試。
- 網頁：`web-repair-test.log`；正式服務唯讀：`live-readonly-probes.json`。
- Android Lint：0 errors、53 warnings；仍有棄用 API、樣式／可維護性等警告，未宣稱零警告。
- 初期新增測試有編譯／定位與附件 fixture 錯誤，已修正；失敗日誌保留，最後結果以 delivery 檔案為準。
- 模擬器冷啟動與建置同時進行時曾出現 System UI ANR，截圖保留為 `emulator-system-ui-anr.png`；選擇等待後恢復，後續 instrumentation 通過。這是 System UI 異常，沒有據此判定 Message APP 崩潰。

## 最新 debug APK

位置：`app/build/outputs/apk/debug/app-debug.apk`。

SHA256：`820FD25BBD67397BC1E8A383242169F174511FC0E300F82472BDB2C972327327`。

目前已完成可隔離驗證的維修與測試；尚未完成真實平台端到端驗證，也未將修正部署至正式服務。
