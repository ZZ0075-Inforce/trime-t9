# 同文輸入法（九鍵版）

這是[同文輸入法](https://github.com/osfans/trime) 3.3.13（b5cad1a）的個人修改版，2027 年 1 月開始修改，**不是官方版本**，問題請不要回報給官方。授權和原版相同：GPL-3.0-or-later，見 [LICENSE](LICENSE)，原作者的著作權聲明都保留在各檔案裡。

## 改了什麼

- 按鍵多一個選項 `hold_slide_cursor`：按住再滑移動游標，快速滑照常做 `swipe_left`／`swipe_right`。
- 候選列可以左右滑動，滑到快底時再向引擎要下一批；右邊的 ⌄ 一樣展開整頁。
- 按鍵多一個選項 `reading_list: true`：打字時，標了這個選項的那一欄按鍵改列目前這個音的可能讀音，點了就只留那個讀音。
- 按鍵多三個選項 `ascii_punct`、`popup_ascii_punct`、`label_symbol_ascii_punct`：切到半形標點時，按鍵、長按選單和角落的小字改用這些，直接送出、不經過引擎。
- 刪除鍵的 `slide_delete`：打到一半時先刪還沒選字的注音，再刪前面的字，往回滑依序救回來；一個表情符號算一個字。
- 沒在打字時，工具列中間列出預測的下一個詞；剛複製的文字和密碼管理器的建議優先。密碼欄、網址欄和無痕模式不預測也不記。
- 剪貼簿頁面改成兩欄卡片，卡片上有圖釘和選單，左右滑動刪除，可以搜尋；沒釘選的項目預設 1 小時後清除，可以在設定改。
- App 和方案的 Lua 之間用引擎的屬性傳話：`t9_readings`（讀音清單）、`t9_pick`（點了哪個讀音）、`t9_predict`（`after:游標前的字` 或 `off`）。
- 修正鍵盤偶爾空白：系統在引擎準備好之前就要鍵盤畫面時，準備好後補上（App 更新後第一次開啟一定會碰到）。
- 設定「虛擬鍵盤」多一個「鍵盤高度」。
- App 識別碼改成 `com.osfans.trime.t9`，可以和官方版同時安裝。
- `rime-t9/` 是搭配的九鍵注音方案、Lua、主題和詞庫，編譯時包進 APK（`app/src/main/assets/shared/` 裡的連結），安裝後第一次啟動自動換上並部署。
- 使用者資料夾裡沒改過的舊設定檔會自動移除，讓 APK 裡的新版生效；改過的設定檔先備份到 `t9_backup/版本號碼/`，改過的詞庫原樣留著，並用通知說明。自己的 `t9_zhuyin.custom.dict.yaml`、`*.custom.yaml` 和學過的詞不會動。見 `BundledSettings.kt`。

## 編譯

推到 `main` 就會在 GitHub Actions 編譯，產出 arm64 的 APK；有設定簽章金鑰時會一併簽署。編譯和測試都通過後，手動執行「Release」，把那一次的 APK 放到 Releases；說明寫在 `rime-t9/releases/版本號碼.md`。

## 詞庫與語法模型

來源和授權寫在 [rime-t9/授權說明.txt](rime-t9/授權說明.txt)。語法模型是子模組 `app/data/rime/octagram-data`，原檔未修改。

## 預測資料

`rime-t9/t9_zhuyin_predict.txt` 由 [rime-octagram-data](https://github.com/lotem/rime-octagram-data) 的 `zh-hant-t-essay-bgw.gram`（作者 lotem，LGPL-3.0）整理而成：挑出常見的詞與詞搭配，改成台灣字形，去掉對岸用語和粗話；句首的詞是另外寫的。這個檔案沿用 LGPL-3.0。
