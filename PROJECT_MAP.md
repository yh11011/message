# Message Android — 專案地圖

路徑相對於本檔目錄。先按功能讀第一站，只有涉及跨模組才擴大；程式與地圖不符時以程式為準並更新。

| 功能 | 第一站 | 需要時再看 | 驗證入口 |
| --- | --- | --- | --- |
| Android 入口 | `app/src/main/java/com/example/MainActivity.kt` | `app/src/main/java/com/example/ui/MainLayout.kt` | Android build 與裝置畫面 |
| 聊天狀態與模型 | `app/src/main/java/com/example/ui/ChatViewModel.kt` | `app/src/main/java/com/example/data/GeminiService.kt` | mock 模型與聊天操作 |
| 儲存及加密 | `app/src/main/java/com/example/data/Database.kt` | `app/src/main/java/com/example/data/EncryptionHelper.kt` | 資料保留與加密測試 |
| 建置、簽章與測試 | `app/build.gradle.kts` | `gradle/libs.versions.toml`、`app/src/test`、`app/src/androidTest` | Gradle test／assembleDebug |

## 部署與交付入口

Android 專案，交付 debug APK 與驗證結果；正式簽章依 app/build.gradle.kts 的環境設定。沒有已核對的網頁部署流程。

## 最近更新

每輪修改後核對並新增一筆，最多 20 筆，最新在前；純討論與唯讀查詢不新增。

- 2026-09-29：核對功能入口、驗證與部署方式，建立精簡導航並統一 Codex 工作規則。
