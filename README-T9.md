# 同文輸入法（九鍵版）

這是[同文輸入法](https://github.com/osfans/trime) 3.3.13（b5cad1a）的個人修改版，2027 年 1 月開始修改，**不是官方版本**，問題請不要回報給官方。授權和原版相同：GPL-3.0-or-later，見 [LICENSE](LICENSE)，原作者的著作權聲明都保留在各檔案裡。

## 改了什麼

- 按鍵多一個選項 `hold_slide_cursor`：按住再滑移動游標，快速滑照常做 `swipe_left`／`swipe_right`。
- 候選列往下滑展開整頁，往上滑收起。
- 設定「虛擬鍵盤」多一個「鍵盤高度」。
- App 識別碼改成 `com.osfans.trime.t9`，可以和官方版同時安裝。
- `rime-t9/` 是搭配的九鍵注音方案、Lua 和主題（詞庫不在裡面）。

## 編譯

推到 `main` 就會在 GitHub Actions 編譯，產出 arm64 的未簽署 APK。
