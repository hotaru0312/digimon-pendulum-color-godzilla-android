# 超數碼暴龍機 COLOR 哥斯拉版 (Digimon Pendulum COLOR: Godzilla Edition — Wear OS & Android)

專為 **Samsung Galaxy Watch Ultra**（480×480 圓形滿版觸控螢幕）及 **Samsung Galaxy S25 Ultra**（全螢幕滿版觸控）打造的 **超數碼暴龍機 COLOR 哥斯拉版 (70th Edition)** Android / Wear OS 遊戲。

## 核心特色
- **100% 原作 UI 與真實點陣素材**：
  - 移除塑膠機殼外框、虛擬 A/B/C 掣及底部數據面板，改為**滿版全螢幕直接觸控**（Watch Ultra 自動切換為圓形弧線 8 功能鍵佈局）。
  - 8 個原作功能圖示（體重計、肉、訓練、戰鬥、大便、電燈、治療膠布、怪獸呼喚）、G細胞肉、蛋白質膠囊、大便與沖水波浪、高樓訓練大廈、冷凍櫃（Cold Mode）、生病／受傷圖示，以及 `READY` / `COUNT!` / `WARNING` / `BATTLE` / `CLEAR` / `JOGRES` 橫幅全部直接取自 Bandai 官方說明書與原作點陣資源。
  - 收錄全部 **58 隻角色**（57 隻可育成角色 + 超級機械哥斯拉 Mode Change）、170 張多動作點陣、57 張官方 Cut-In 特寫、42 張官方日／黃昏／夜／G侵蝕背景、每隻數碼獸／哥斯拉專屬攻擊飛彈及 35 段真實暴龍機音效。
- **完整原作玩法與進化合體表**：
  - 完整實裝 G細胞侵蝕系統（藍／紅 G細胞影響戰力及進化路線）、352 組 Jogress 合體配對、22 關 Quest 模式（Stage 1–20、Stage F、Stage Ω）、定時野生怪獸突襲（附哥斯拉進行曲蜂鳴音效）、搖擺計數（Pendulum 加速度計感應手腕／手機搖擺或連點畫面），以及 Watch Ultra ↔ S25 Ultra 同 Wi-Fi 連線對戰／合體。
- **背景實時運作與手錶／電話震動通知**：
  - 內建 `VPetBackgroundService` 與 Doze 喚醒排程（`BootReceiver`），熄芒或收起 App 後仍會實時推進育成時間。
  - 當數碼獸**肚餓**、**屙大便**、**體力歸零**、**入睡未熄燈**、**生病／受傷**、**完成進化**、**野生怪獸突襲**或**瀕死危險**時，手錶與手機會即時彈出震動通知並附上對應點陣圖示。

## 觸控操作說明
- **直接點擊上下 8 個原作功能圖示**：即時打開對應選單（狀態／圖鑑、餵肉／蛋白質、搖擺訓練、Quest 闖關／連線對戰／Jogress 合體、沖廁所、開熄燈／冷凍睡眠、生病／受傷治療）。
- **點擊選單項目**：直接確認該行選項；點擊 `+` 箭咀或向左／上滑動可切換下一頁；向右／下滑動或點擊上下空白處返回待機畫面。
- **待機畫面單擊**：查看時鐘（點擊右下 `SET` 可調校時間）；**待機長按（約 1 秒）**：打開音量、亮度、背景切換及存檔選單。
- **`COUNT!` 搖擺訓練／戰鬥或瀕死救援**：直接搖晃 Galaxy Watch Ultra 手腕／Galaxy S25 Ultra 手機，或連續點擊螢幕均可計數。

## 直接安裝與編譯
- 預先簽署好的 APK 已附於 repo 根目錄：`DigimonPendulumColor_Godzilla_Watch_S25U.apk`
  - **Galaxy S25 Ultra**：直接下載 APK 點擊安裝，首次開啟時允許「通知」權限。
  - **Galaxy Watch Ultra**：透過無線偵錯連接後執行 `adb install -r DigimonPendulumColor_Godzilla_Watch_S25U.apk`。
- 重新編譯指令：
  ```bash
  ./build_apk.sh
  ```
