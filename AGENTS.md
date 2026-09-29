# Message Android — 專案工作守則

開工先讀同目錄的 `PROJECT_MAP.md`，依功能入口定位；共同合作方式、獨立判斷及交付規則由 `~/.codex/AGENTS.md` 管理。此檔只補充本專案規則。

## 特殊規則

- 此庫實際為 Kotlin／Compose Android app，舊 README 的 AI Studio Web 指令不可直接套用。
- 聊天內容、模型 key 與簽章資料不提交；測試不傳送真實私人對話。資料庫變更須保留歷史資料。
- 目前缺少 gradlew 與 wrapper；先核對可用 Gradle／JDK／SDK，不宣稱可直接跑 ./gradlew。

## 驗證與交付

具備相容 Gradle 與 Android SDK 時使用 `gradle test assembleDebug`；測試入口 app/src/test、app/src/androidTest。缺少工具時回報具體缺項，不假裝已驗證。

Android 專案，交付 debug APK 與驗證結果；正式簽章依 app/build.gradle.kts 的環境設定。沒有已核對的網頁部署流程。
