# BandLink

**小米手環 11／11 NFC** 的 Android App，用來取代官方的 Mi Fitness（小米運動健康）。
介面簡單，附 40 款自製錶盤。

> 這是個人做的非官方 App，跟小米沒有關係。自行承擔使用風險。

## 下載

到 **[Releases](../../releases/latest)** 下載最新的 `BandLink-x.x.apk`，在手機上點開安裝。
如果手機跳出「不允許安裝不明來源的 App」，照提示允許瀏覽器或檔案管理員安裝。

- 需要 **Android 12 以上**
- 小米手環 11 和 11 NFC 都可以用（作者只在 11 NFC 上實測過）

## 開始用之前：取得 auth key

手環要有一組 **auth key** 才能連線。小米只在官方 App 配對時才會產生它，
所以要先用 Mi Fitness 配對一次，再從它的紀錄檔把 key 拿出來。

1. 在任何一支 Android 手機或平板上安裝 **Mi Fitness**，登入小米帳號、配對手環，讓它同步一次。
   - 悠遊卡、韌體更新也只能在 Mi Fitness 裡做，建議找一台備用平板專門放它。
2. 在電腦上安裝 [Android platform-tools](https://developer.android.com/tools/releases/platform-tools)（adb），
   那支手機開啟「USB 偵錯」，用 USB 接上電腦。
3. 在這個專案的資料夾執行（Windows）：
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\tools\get-authkey.ps1
   ```
   它會把 Mi Fitness 的紀錄檔拉下來，找出 32 位的 key，存到 `secrets\authkey.txt`。
   如果不用腳本，也可以自己把 `/sdcard/Android/data/com.xiaomi.wearable/files/log/` 拉下來，搜尋
   `encryptKey`、`authKey` 或 `token` 後面的 32 位 16 進位字串（有好幾組時用最新那組）。
4. 把 key 存在安全的地方（密碼管理器）。**不要公開，也不要傳給別人。**
5. 讓 Mi Fitness 退場：強制停止 App、關掉那支手機的藍牙。**同一時間只能有一個 App 連手環。**

### ⚠️ 絕對不要

- **不要在 Mi Fitness 裡「解除綁定」**：key 會作廢，要重新配對。
- **不要把手環恢復原廠設定**：key 會作廢，悠遊卡也可能出問題。

## 設定 BandLink

1. 打開 BandLink，到「關於 → 裝置設定」，填入：
   - 手環的 **MAC 位址**：在 Mi Fitness 的裝置資訊裡，或手機「設定 → 藍牙」的手環詳細資料裡
   - **auth key**：上一步拿到的 32 位字串
2. 按連線。第一次連不上就再按一次（手環可能還被別的手機連著）。
3. 建議把 BandLink 的電池設成「**不受限制**」，背景才不會被系統關掉（三星：設定 → 應用程式 → BandLink → 電池）。

## 功能

- 連線、電量、自動對時、斷線自動重連、開機自動啟動
- 即時心率、今日步數／卡路里／站立
- 通知轉發（可以選要轉發哪些 App）
- 天氣（自動定位或自己選城市）送到手環
- 錶盤：40 款自製錶盤一鍵安裝，也可以切換、刪除手環上的錶盤
- 手環設定：選單排序、健康監測、個人資料與目標、勿擾、找手環等
- 主畫面上的手環圖會即時畫出手環現在的錶盤

## 自己建置

需要 Android Studio（或 JDK 17 以上 + Android SDK）。在 Windows 上：

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\gradle.ps1 assembleDebug
```

錶盤是用 Python 畫的（`tools/watchface/`，需要 Pillow）：`python tools/watchface/build.py`。

## 授權

- 本專案以 **GNU AGPL-3.0** 授權（見 [LICENSE](LICENSE)），因為裡面有從
  [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) 移植的程式碼。
- 其他第三方來源列在 [NOTICE.md](NOTICE.md)。
- 「小米」「Xiaomi」是小米公司的商標；本專案沒有使用小米的程式碼、圖示、字型或錶盤素材。
