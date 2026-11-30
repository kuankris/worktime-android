# 工時 WorkTime：Android 版

iOS 版的 Android 原生改寫，用 Kotlin + Jetpack Compose 寫成，最低支援 Android 8.0。資料只存在手機裡，不需要伺服器或帳號。

## 功能（和 iOS 版對應）
| iOS 版 | Android 版 |
|---|---|
| 上下班打卡、休息、午休自動扣除 | 相同 |
| 圓環即時工時、預計下班、加班時數 | 相同 |
| 出勤紀錄、補登、編輯、刪除 | 相同（點紀錄開啟編輯，可在裡面刪除） |
| 週／月統計、加班費試算 | 相同 |
| 工作地點：搜尋地址、地圖選點、目前位置，最多 20 個 | 相同，最多 100 個；地圖用 OpenStreetMap，不需要 API 金鑰 |
| 抵達／離開自動打卡（App 關著也會） | 相同，用 Google Play 服務的地理圍欄 |
| 滿工時通知 | 相同 |
| Siri／捷徑「上班打卡」「下班打卡」 | 長按 App 圖示出現「上班打卡」「下班打卡」 |
| 匯出 CSV | 相同，用分享選單傳到 LINE、Email、雲端硬碟 |

## 用 Android Studio 打開（約 10 分鐘）

1. 到 https://developer.android.com/studio 下載安裝 **Android Studio**（免費，Mac 和 Windows 都可以）。
2. 打開 Android Studio › **Open**，選這個 `WorkTimeAndroid` 資料夾。
3. 第一次打開會自動下載 Gradle 和套件（需要網路，可能要幾分鐘），右下角跑完就好。
   - 如果跳出 Android Gradle Plugin 或 Gradle 版本建議升級，照它的提示升級即可。
4. 上方工具列的裝置選單可以選模擬器，或接上自己的 Android 手機，按 ▶︎ 執行。
   - 用實體手機：到手機「設定 › 關於手機」連點「版本號碼」7 次開啟開發人員選項，再到「開發人員選項」打開「USB 偵錯」。

> 這份程式碼是照 iOS 版逐一改寫，還沒有實際編譯過。第一次編譯如果出現錯誤，把錯誤訊息貼給 Claude 就能修正。

## 產生安裝檔（APK）分給大家
1. Android Studio 選單 **Build › Generate Signed App Bundle / APK**，選 **APK**。
2. 第一次要建立一把簽章金鑰（Create new…），密碼和金鑰檔請自己保存好，之後更新版本都要用同一把。
3. 選 **release**，完成後會得到 `app-release.apk`。
4. 把 APK 用 LINE、Google 雲端硬碟或 Email 傳給同事。對方打開檔案，允許「安裝不明來源的應用程式」就能安裝。

Google 預計 2027 年起在全球要求開發者驗證身分，未驗證的 App 會比較難安裝。到時候可以申請免費的「有限發布帳號」（最多 20 台裝置），或付一次費用註冊 Google Play 開發者帳號。

## 不裝 Android Studio：用 GitHub 免費編譯，產生下載連結

1. 到 https://github.com 註冊或登入，右上角「＋」› **New repository**，名稱填 `worktime-android`，選 **Public**（要讓別人能從連結下載，必須是公開的；程式碼裡沒有密碼或個人資料），按 **Create repository**。
2. 在新的 repository 頁面按 **uploading an existing file**，把解壓縮後 `WorkTimeAndroid` 資料夾**裡面的所有檔案和資料夾**拖進去（包含 `.github` 資料夾），按 **Commit changes**。
   - 看不到 `.github` 這種「.」開頭的隱藏資料夾：Mac 在 Finder 按 `Command + Shift + .`；Windows 在檔案總管「檢視」勾選「隱藏的項目」。
3. 上傳後會自動開始編譯。點上方 **Actions** 分頁，等「編譯並發布 APK」出現綠色勾勾（大約 5–10 分鐘）。
4. 完成後，下載連結就是：

   `https://github.com/你的帳號/worktime-android/releases/latest/download/WorkTime.apk`

   把這個連結傳給大家，在 Android 手機上點開就會直接下載，打開檔案、允許「安裝不明來源的應用程式」就能安裝。之後每次上傳新版，同一個連結都會下載到最新版。

如果出現紅色叉叉，點進去把錯誤訊息複製給 Claude 修正，改好的檔案再上傳一次就會重新編譯。

> 這種 APK 用的是測試版簽章，每次編譯的簽章都不一樣，所以安裝新版前要先刪掉舊的 App（紀錄會一起刪掉，記得先匯出 CSV）。要長期發給大家用，建議改用 Android Studio 產生正式簽章的 release APK（見上方說明）。

## 第一次使用
1. **設定 › 設定工作地點**：搜尋地址或公司名稱，或拖動地圖讓中間的大頭針對準公司入口；人在公司時也可以按「移到我目前的位置」。
2. 打開「抵達 / 離開工作地點自動打卡」。
3. 定位權限選「**使用應用程式時允許**」，接著系統會帶你到設定頁，請改成「**一律允許**」。
4. 允許通知。
5. 小米、OPPO、vivo、華為、三星等手機會限制背景執行：到系統設定 › 應用程式 › 工時 › 電池，設成「不限制」，自動打卡才會穩定。

## 檔案說明
| 檔案 | 內容 |
|---|---|
| `WorkTimeApp.kt` | App 啟動：讀資料、建立通知頻道、登記工作地點 |
| `MainActivity.kt` | 主畫面、處理長按圖示的打卡捷徑 |
| `data/Models.kt` | 資料結構、工時與加班費計算、格式化 |
| `data/Store.kt` | 資料儲存（JSON 檔）與打卡動作 |
| `location/GeofenceManager.kt` | 登記工作地點地理圍欄、取得目前位置 |
| `location/GeofenceReceiver.kt` | 進出工作地點時自動打卡；開機後重新登記 |
| `notify/Notifier.kt` | 通知與滿工時提醒 |
| `ui/TodayScreen.kt` | 今日頁 |
| `ui/HistoryScreen.kt` | 紀錄頁 |
| `ui/StatsScreen.kt` | 統計頁 |
| `ui/SettingsScreen.kt` | 設定頁、權限、CSV 匯出 |
| `ui/ShiftEditorDialog.kt` | 補登與編輯表單 |
| `ui/WorkplaceEditorScreen.kt` | 工作地點編輯：搜尋地址、地圖選點 |
| `ui/Components.kt`、`ui/Theme.kt` | 共用元件、顏色 |

App 圖示用的是 A「進度環」，已經做成 Android 的自適應圖示（含 Android 13 的主題圖示）。
