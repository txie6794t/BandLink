# 階段 1 移植地圖：連線 → 認證 → 讀電量

> 來源：Gadgetbridge commit `e550703`（2026-11-29），已 clone 在 `reference/Gadgetbridge/`（不進 git）。
> 下面路徑都省略 `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/`。

## ⚠️ 重要更正：Band 11 走「傳統藍牙 SPP」，不是 BLE

`devices/xiaomi/watches/MiBand11Coordinator.java` 繼承 `MiBand10Coordinator`，
而 Band 10 的 `getConnectionType()` 回傳 **`BT_CLASSIC`**。
→ 連線用 `BluetoothDevice.createRfcommSocketToServiceRecord(SPP UUID 0x1101)`，
  不是 GATT。CLAUDE.md 寫的「BLE 收發與封包分段」實際上是 **SPP 封包**（V1 握手 → 切到 V2）。

其他 Band 11 已知事實（GB 原始碼）：
- 廣播名稱：`^Xiaomi Smart Band 11 [0-9A-F]{4}$`
- 螢幕 212×520，跟 Band 10 同家族；GB 標為 experimental

## 連線流程（GB 的實作順序）

```
1. RFCOMM 連上 SPP (UUID 00001101-0000-1000-8000-00805f9b34fb)
2. 用 SppPacketV1 送 Version 讀取請求（channel=Version, opcode=READ, plain）
3. 收到版本回應；payload[0] >= 2 → 切換到 SppProtocolV2
   （5 秒沒回應也視為收到空版本，繼續）
4. V2：送 SessionConfig（OPCODE_START_SESSION_REQUEST, seq 0）
5. 手環回 SessionConfig → 開始加密握手
6. 認證（XiaomiAuthService）：
   a. 手機產生 16 byte 隨機 nonce → Command{type=1, subtype=26, auth.appVerify.nonce}
   b. 手環回 type=1/subtype=26，含 watch nonce + hmac
   c. 金鑰衍生：computeAuthStep3Hmac(authKey, phoneNonce, watchNonce) → 64 bytes
        [0..16)  decryptionKey   [16..32) encryptionKey
        [32..36) decryptionNonce [36..40) encryptionNonce
      （HKDF 風格：HMAC-SHA256，key=phoneNonce||watchNonce，info="miwear-auth"）
   d. 驗證手環 hmac = HMAC(decryptionKey, watchNonce||phoneNonce)，不符 → key 錯
   e. 回 Command{type=1, subtype=27, auth.appConfirm{
        encryptedNonces = HMAC(encryptionKey, phoneNonce||watchNonce),
        encryptedDeviceInfo = AES-CCM(encryptionKey, CompanionDevice{...}) }}
   f. 手環回 type=1/subtype=27 → 認證成功
7. 之後 protobuf 指令走 channel=ProtobufCommand，V2 用 AES-CTR(key, iv=key) 加解密
8. 讀電量：Command{type=2, subtype=1} → 回應 system.power.battery
```

## 要移植的檔案（依順序）

| # | GB 檔案 | 用途 | 狀態 |
|---|---|---|---|
| 1 | `GBProtobufGenerator/src/main/proto/xiaomi*.proto` | protobuf 定義 | ✅ 已移植到 `android/proto/` |
| 2 | `service/devices/xiaomi/XiaomiChannelHandler.java` | Channel 列舉 | ✅ `xiaomi/Channel.java` |
| 3 | `service/devices/xiaomi/XiaomiSppPacketV1.java` | V1 封包（只用來問版本） | ✅ `xiaomi/SppPacketV1.java` |
| 4 | `service/devices/xiaomi/XiaomiSppPacketV2.java` | V2 封包編解碼（含加密） | ✅ `xiaomi/SppPacketV2.java` |
| 5 | `service/devices/xiaomi/XiaomiSppV2SendWindow.java` | V2 送出視窗 / ACK | ✅ `xiaomi/SppV2SendWindow.java` |
| 6 | `service/devices/xiaomi/XiaomiSppProtocolV2.java` | V2 協定（ACK/NACK/重送） | ✅ 併入 `xiaomi/BandConnection.java` |
| 7 | `service/devices/xiaomi/XiaomiAuthService.java` | 認證、金鑰衍生、AES-CCM/CTR | ✅ `xiaomi/XiaomiAuth.java` |
| 8 | `service/devices/xiaomi/XiaomiSppSupport.java` | 收包緩衝、channel 分派 | ✅ 併入 `xiaomi/BandConnection.java` |
| 9 | `service/btbr/AbstractBTBRDeviceSupport` 等 | RFCOMM socket 讀寫執行緒 | ✅ 自己寫的精簡版在 `BandConnection.java` |
| 10 | `service/devices/xiaomi/services/XiaomiSystemService.java` | 電量（type 2 / subtype 1） | ✅ 電量 + 裝置資訊（2/2） |

GB 依賴、我們要換掉的：`GBDevice`、`TransactionBuilder`、`GBApplication` prefs、
`GB.hexdump`、slf4j、commons-lang3（`ArrayUtils.addAll` 自己寫）、
bouncycastle 的 shaded 版（改用一般 `org.bouncycastle`，已加進 dependencies）。

## 狀態（2026-12-04）

全部移植完成，13 個單元測試通過（封包編解碼、CRC、模擬握手）。

**實機驗證通過（v0.2.1，Samsung 主手機 ↔ Band 11，韌體 4.200.086）**：
- RFCOMM：第一種方式（secure，SDP 查 SPP UUID）就能連上。手環提供的服務 UUID：
  SPP `00001101-…`、`00001124-…`（HID）、`cc353442-be58-4ea2-876e-11d8d6976366`。
- 版本回應 payload `03 02 12` → 走 **SPP V2**；session config 交換正常。
- 認證 1/26 → 1/27 成功，代表 key 正確、金鑰衍生與 AES-CTR 都對。
- 裝置資訊 model `M2617B1`、fw `4.200.086`；電量 100%，充電狀態 2（GB 定義：1=充電中，2/3=未充電）。
- 認證後手環會主動送 type 17 subtype 7（行程/鬧鐘，`XiaomiScheduleService`）
  和 type 10 subtype 3（天氣，`XiaomiWeatherService`），目前忽略。
- 第一次連線 4 種方式全部失敗（`read ret: -1`），30 秒後重按就成功 → 推測當時手環還被別的裝置佔著，
  不是連線方式的問題。

## 除錯

- 手機開「藍牙 HCI 窺探記錄」，Wireshark 比對 GB 跟自製 App 的 RFCOMM 封包。
- 同一時間只能一個 App 連手環：測自製 App 前，Gadgetbridge 要先中斷連線。
