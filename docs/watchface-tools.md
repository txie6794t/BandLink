# 錶盤工具調查（2026-12-04）

目標：把 `watchfaces/` 的 Dot / Ring / Mono 設計包編成 Band 11 能裝的 .bin，再用 BandLink「錶盤 → 從檔案安裝」裝上去。

## 先知道的事實
- 我們的手環在 Mi Fitness log 裡的型號代碼是 **`miwear.watch.q66gln`**。Band 10 是 `o66`，Band 10 Pro 是 `p67`。所以 Band 11 很可能跟 Band 10 是同一系列的下一代，螢幕一樣是 212×520。
- Band 10 錶盤檔格式（band10-toolkit 反組譯的文件）：
  - 開頭 `5A A5 34 12`，主表頭 0xA8 bytes。
  - 0x10：裝置旗標（Band 10 通常是 `0x00000800`）。
  - 0x28：9 位數字 id。
  - 0x68：名稱（60 bytes）。
  - 這跟 BandLink `WatchfaceFile` 的 v2 判斷一致，所以 BandLink 可以安裝這種檔。
- **風險點**：Band 11 的錶盤可能要不同的裝置旗標，或有其他差異。照 CLAUDE.md，不能把 Band 10 的錶盤直接刷到 Band 11。

## 工具比較

| 工具 | Band 11 | 平台 | 狀態 | 備註 |
|---|---|---|---|---|
| **EasyFace**（m0tral） | README「2021 年後新機型要換檔」清單裡有 "Mi Band 11"，但 release notes 只寫到 Band 10 / 10 Pro | Windows（.msi＋VC++ 2015 x86） | 活躍，最新 Compiler v4.51（2026-11-24） | 要從 release 的 `EasyFace_Gen2_Compiler_Vxx.zip` 換檔；有模擬器（MiWatchEmulator，走 adb） |
| **band10-toolkit**（utsabfdahal） | 沒提到，只針對 Band 10（o66） | Node.js 22＋，TypeScript，MIT | 最後 commit 2026-11-08 | 開源、格式有文件；可用 JSON 描述版面直接打包；作者說用 Notify 裝在實機 Band 10 上過 |
| **Mi Create**（ooflet） | 沒查到 | Windows / Linux | 有 Band 10 支援 | 使用者回報很不穩定（當機、檔案壞掉） |
| Notify for Xiaomi（App） | — | Android | 商業 App | 只是安裝途徑；要跟 BandLink 搶連線，用不到 |

## 建議做法（先驗證格式，再動手環）
1. **拿一個真正的 Band 11 錶盤當對照**：平板的 Mi Fitness 如果從錶盤商店下載過錶盤，App 資料夾裡可能有快取的 .bin。用 adb 找（唯讀）：
   ```
   adb shell "ls -R /sdcard/Android/data/com.xiaomi.wearable/files | grep -iE 'face|\.bin'"
   ```
   找到就拉到 `secrets/`（gitignored，**小米素材不進 repo**）。
2. 用 `python tools/inspect-watchface.py <檔案>` 看表頭：magic、裝置旗標（0x10）、id、名稱。
3. 用 **EasyFace** 選 Mi Band 11（沒有 Band 11 就停，不要選 Band 10）建專案，照 `watchfaces/<name>/layout.md` 擺圖，編出 .bin。
4. 再用 `inspect-watchface.py` 比對自己編的檔跟真正的 Band 11 錶盤：magic 和裝置旗標要一樣。
5. 一樣的話，才用 BandLink 安裝（確認框按下去是你自己決定）。不一樣就停，回來研究。
6. 有變磚風險：第一次只裝最簡單的 Dot，先確認能切回內建錶盤、能刪除，再試其他款。

## 來源
- https://github.com/m0tral/EasyFace 、https://github.com/m0tral/EasyFace/releases
- https://github.com/utsabfdahal/band10-toolkit （docs/format.md、docs/research.md）
- https://mateusznowak.dev/articles/designing-watchfaces-xiaomi-band-10/
- https://ooflet.github.io/docs/quickstart/intro
