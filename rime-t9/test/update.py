# SPDX-License-Identifier: GPL-3.0-or-later
"""從 t9.3（設定檔放在自己選的資料夾）更新到設定檔包進 APK 的版本，再更新一次。由 phone.py 呼叫。

環境變數 OLD_APK 是 t9.3，NEXT_APK 是之後的版本（設定檔改過的），都和新版用同一把測試金鑰簽。
OLD_SETTINGS 是 t9.3 那時候交給使用者的資料夾。"""
import os, re, time
from xml.etree import ElementTree

TREE = "/sdcard/Documents/rime-t9"
THEME, TAIWAN, CUSTOM = "t9_zhuyin_app.trime.yaml", "t9_zhuyin.taiwan.dict.yaml", "t9_zhuyin.custom.dict.yaml"
LEARNED = "t9_zhuyin_predict_user.txt"
SETTINGS = ["t9_zhuyin.schema.yaml", "t9_zhuyin_classic.schema.yaml", THEME, "t9_zhuyin.dict.yaml", "t9_zhuyin.base.dict.yaml",
            "t9_zhuyin.phrases.dict.yaml", "t9_zhuyin_predict.txt", "lua/t9_zhuyin_data.lua", "lua/t9_zhuyin_keys.lua",
            "lua/t9_zhuyin_predict.lua", "lua/t9_zhuyin_preedit.lua", "zh-hant-t-essay-bgw.gram"]
OWN = ("ㄈㄟˊㄓㄞˊㄎㄨㄞˋㄌㄜˋㄕㄨㄟˇ", "肥宅快樂水")


def click(g, *names, tries=6):
    """點畫面上的按鈕，名稱擇一；同名的先選真的可以按的。"""
    for _ in range(tries):
        x = g["windows"](); nodes = []
        try: nodes = list(ElementTree.fromstring(x[x.index("<?xml"):].strip()).iter("node"))
        except (ValueError, ElementTree.ParseError): pass
        for name in names:
            found = [n for n in nodes if re.fullmatch(name, n.get("text") or n.get("content-desc") or "", re.I)]
            found.sort(key=lambda n: ("Button" not in n.get("class", ""), n.get("clickable") != "true"))
            if found:
                a, b, c, d = map(int, re.findall(r"\d+", found[0].get("bounds"))); g["sh"](f"input tap {(a + c) // 2} {(b + d) // 2}"); time.sleep(2)
                print("點", name, found[0].get("class"), (a, b, c, d)); return True
        time.sleep(1.5)
    print("找不到", names, [n.get("text") for n in nodes if n.get("text")][:60]); g["shot"]("找不到" + names[0]); return False


def before_update(g):
    """裝 t9.3，照使用者的做法：設定檔在自己選的資料夾，改過主題和台灣用語詞庫，也加了自己的詞。"""
    sh, adb = g["sh"], g["adb"]
    old = os.environ["OLD_SETTINGS"]
    theme = open(f"{old}/{THEME}", encoding="utf8").read(); assert "<   中   >" in theme
    open(f"{old}/{THEME}", "w", encoding="utf8").write(theme.replace("<   中   >", "我改過的"))
    open(f"{old}/{TAIWAN}", "a", encoding="utf8").write("喵嗚測試\tㄇㄧㄠ ㄨ ㄘㄜˋ ㄕˋ\t900000\n")
    open(f"{old}/{CUSTOM}", "a", encoding="utf8").write(f"{OWN[1]}\t100000\n")
    sh(f"mkdir -p {TREE}"); adb("push", f"{old}/.", TREE)
    g["install"](os.environ["OLD_APK"], {"selected_theme": "t9_zhuyin_app.trime"})
    sh(g["MAIN"]); time.sleep(8); g["shot"]("設定精靈")
    steps = click(g, "Select external data directory.*")
    time.sleep(2); g["shot"]("選資料夾")
    if steps and not click(g, "Documents", tries=3): click(g, "Show roots"); click(g, "Android SDK.*", "sdk.*", "Internal storage"); steps = click(g, "Documents")
    steps = steps and click(g, "rime-t9") and click(g, "Use this folder") and click(g, "Allow")
    time.sleep(8); g["shot"]("選好了")
    if not steps: g["ok"]("選好資料夾", False); g["finish"]()
    sh(f"am force-stop {g['PKG']}"); g["select"](); sh(g["MAIN"]); time.sleep(5); g["shot"]("t9.3 的 App"); print(sh(f"ls {g['RIME']} {g['RIME']}/lua"))


def has(g, path):
    return "yes" in g["sh"](f"[ -e '{path}' ] && echo yes", ok=True)


def type_own(g, name):
    g["zhuyin"](OWN[0]); g["tap"]("space"); time.sleep(.5); g["check"](name, g["text"](), OWN[1]); g["wipe"]()


def words(g, when):
    type_own(g, when + "自訂詞還在")
    g["zhuyin"]("ㄕˋ"); g["tap"]("space"); time.sleep(.5); g["check"](when + "學過的字還是排第一", g["text"](), g["favourite"]); g["wipe"]()
    g["zhuyin"]("ㄇㄧㄠˉㄨˉㄘㄜˋㄕˋ"); g["tap"]("space"); time.sleep(.5); g["check"](when + "改過的詞庫還在用", g["text"](), "喵嗚測試"); g["wipe"]()
    g["tap_at"](*g["xy"](8.5, 0)); time.sleep(.3); g["check"](when + "半形標點的選擇還在", g["text"](), "?"); g["wipe"]()


def renew(g, apk, name):
    """直接蓋過去安裝，不打開 App，也不按部署，點輸入欄就用。"""
    print(g["adb"]("install", "-r", apk)); t = time.time()
    g["sh"]("input keyevent 3"); g["name_field"](); print("部署", g["deployed"]()); time.sleep(5)
    print("安裝完到能用", round(time.time() - t), "秒"); print(g["sh"](f"dumpsys package {g['PKG']} | grep -m2 version"))
    print("輸入法", g["sh"]("settings get secure default_input_method").strip()); g["focus"](name); g["wipe"]()
    return g["shot"](name)


def after_update(g):
    sh, ok, check, wipe, read = g["sh"], g["ok"], g["check"], g["wipe"], g["read"]
    D, W, top, H = g["D"], g["W"], g["top"], g["H"]
    x, y = g["KEY"]["space"]; space = (round(x - 30 * D), round(y - 4 * D), round(x + 30 * D), round(y + 18 * D))
    # t9.3：打出會留下來的東西
    g["name_field"](); wipe(); g["switch_punct"](); before = g["shot"]("更新前")
    type_own(g, "更新前 自訂詞")
    g["zhuyin"]("ㄕˋ"); g["tap"]("space"); time.sleep(.5); first = g["text"](); wipe()
    for _ in range(4): g["zhuyin"]("ㄕˋ"); g["tap_at"](4 * D + 34 * D * 1.5, g["bar"]); time.sleep(.3)
    g["favourite"] = (g["text"]() or " ")[0]; wipe()
    ok("更新前 學會別的字", g["favourite"] not in (first, " "), (first, g["favourite"]))
    g["type_words"]("ㄐㄧㄣˉㄊㄧㄢˉ", "ㄋㄧˇㄏㄠˇ"); time.sleep(1); wipe(); learned = read(f"{g['RIME']}/{LEARNED}")
    ok("更新前 預測有學到東西", b"\t" in learned, len(learned))
    edited, custom = read(f"{TREE}/{THEME}"), read(f"{TREE}/{CUSTOM}")
    # 更新到設定檔包進 APK 的版本
    after = renew(g, g["APK"], "更新後"); version = re.search(r"versionName=(\S+)", sh(f"dumpsys package {g['PKG']}")).group(1)
    ok("更新後用的是新主題", not g["same"](before, after, space)); words(g, "更新後 ")
    check("App 資料夾裡的舊設定收走了", [f for f in SETTINGS if has(g, f"{g['RIME']}/{f}")], [])
    for _ in range(20):
        left = [f for f in SETTINGS if has(g, f"{TREE}/{f}")]
        if not left: break
        time.sleep(3)
    check("rime-t9 裡的舊設定也收走了", left, [])
    ok("改過的主題有備份", edited == read(f"{TREE}/t9_backup/{version}/{THEME}") and b"\xe6\x88\x91\xe6\x94\xb9\xe9\x81\x8e" in edited)
    ok("自訂詞庫一個字都沒動", custom == read(f"{TREE}/{CUSTOM}") == read(f"{g['RIME']}/{CUSTOM}") and OWN[1].encode() in custom)
    ok("預測學到的還在", read(f"{g['RIME']}/{LEARNED}").startswith(learned))
    ok("有通知改過的檔案", THEME in sh("dumpsys notification --noredact"))
    print(sh(f"ls -R {TREE} | head -60"))
    # 再下一版：設定檔改過
    later = renew(g, os.environ["NEXT_APK"], "下一版")
    ok("下一版換上新主題", not g["same"](after, later, space)); words(g, "下一版 ")
    g["zhuyin"]("ㄒㄧㄣˉㄅㄢˇㄎㄚˇㄔㄜˉ"); g["tap"]("space"); time.sleep(.5); check("下一版的新詞打得出來", g["text"](), "新版卡車"); wipe()
    ok("自訂詞庫還是沒動", custom == read(f"{TREE}/{CUSTOM}"))
