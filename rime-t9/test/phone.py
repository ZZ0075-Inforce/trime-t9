#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""在 Android 模擬器上安裝 APK，照鍵盤位置實際點按，檢查打出來的字並截圖。"""
import base64, io, re, subprocess, sys, time
from PIL import Image

PKG = "com.osfans.trime.t9"
IME = f"{PKG}/com.osfans.trime.ime.core.TrimeInputMethodService"
D = 2.625  # density 420
results, shots = [], []


def adb(*a, ok=False, binary=False):
    p = subprocess.run(["adb", *a], capture_output=True, timeout=120)
    if p.returncode and not ok:
        print("adb", a, p.stdout[-500:], p.stderr[-500:])
    return p.stdout if binary else p.stdout.decode("utf8", "replace")


def sh(c, ok=False):
    return adb("shell", c, ok=ok)


def shot(name):
    im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
    shots.append((name, im))
    return im


FIELD = "input tap 500 215"


def shown():
    return "mInputShown=true" in sh("dumpsys input_method")


def bounds(im):
    """鍵盤底色是 #141414，從下往上找到輸入法區域的頂端和底端。"""
    dark = lambda p: all(abs(c - 0x14) <= 2 for c in p)
    rows = [y for y in range(im.height) if dark(im.getpixel((3, y))) and dark(im.getpixel((im.width - 4, y)))]
    top = min(rows, default=im.height - 400)
    print("輸入法頂端", top, "底端列數", len(rows))
    return top + round(44 * D), top + round((44 + 250) * D)


def text():
    for _ in range(3):
        sh("uiautomator dump /sdcard/u.xml", ok=True)
        x = sh("cat /sdcard/u.xml")
        m = re.findall(r'text="([^"]*)"[^>]*class="android.widget.(?:EditText|AutoCompleteTextView)"', x)
        if m:
            return m[0]
        time.sleep(1)
    print("找不到輸入欄", x[:1500])
    return None


def windows():
    sh("uiautomator dump --windows /sdcard/w.xml", ok=True)
    return sh("cat /sdcard/w.xml", ok=True)


def check(name, got, want):
    good = got == want
    results.append(good)
    print(("通過" if good else "失敗"), name, "得到", repr(got), "應為", repr(want), flush=True)


def ok(name, good, note=""):
    results.append(bool(good)); print("通過" if good else "失敗", name, note, flush=True)


def finish():
    """印出結果和截圖，結束。"""
    log = adb("logcat", "-d")
    crash = [l for l in log.splitlines() if "FATAL EXCEPTION" in l or ("AndroidRuntime" in l and PKG in l) or "Fatal signal" in l]
    print("當機記錄", len(crash)); print("\n".join(crash[:20]))
    print("\n".join(l for l in log.splitlines() if re.search(r"(?i)rime|lua|theme", l) and re.search(r" [EF] ", l))[:4000])
    print(f"通過 {sum(results)} / {len(results)}")
    # 截圖縮小後拼成一張，寫進記錄
    w = 300
    ims = [i.resize((w, i.height * w // i.width)) for _, i in shots]
    sheet = Image.new("RGB", (w * 6 + 50, (ims[0].height + 10) * ((len(ims) + 5) // 6)), "white")
    for k, i in enumerate(ims): sheet.paste(i, ((w + 10) * (k % 6), (i.height + 10) * (k // 6)))
    b = io.BytesIO(); sheet.save(b, "JPEG", quality=70)
    print("截圖順序", [n for n, _ in shots]); s = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(s), 4000): print("IMG:" + s[i:i + 4000])
    key = next((i for n, i in shots if n in ("今天", "剪貼簿", "更新後")), shots[-1][1]).crop((0, top - round(80 * D), W, bottom) if "W" in globals() else None); b = io.BytesIO(); key.save(b, "JPEG", quality=80); s = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(s), 4000): print("KEY:" + s[i:i + 4000])
    sys.exit(0 if all(results) and not crash else 1)


# ---- 安裝與設定 ----
APK, PART = sys.argv[1], sys.argv[3] if len(sys.argv) > 3 else ""
FILES = f"/data/media/0/Android/data/{PKG}/files"
RIME = f"{FILES}/rime"
MAIN = f"am start -n {PKG}/com.osfans.trime.ui.main.MainActivity"
PREFS = {"profile_data_storage_mode": "APP_STORAGE"}


def read(path):
    return adb("exec-out", "cat", path, ok=True, binary=True)


def prefs_xml(prefs):
    rows = "".join(f'<string name="{k}">{v}</string>\n' for k, v in prefs.items())
    return f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n{rows}</map>\n"


def put_prefs():
    for base in (f"/data/user/0/{PKG}", f"/data/user_de/0/{PKG}"):
        sh(f"mkdir -p {base}/shared_prefs")
        adb("push", "/tmp/p.xml", f"{base}/shared_prefs/{PKG}_preferences.xml")
        sh(f"chown -R {uid}:{uid} {base}/shared_prefs; restorecon -R {base}/shared_prefs")


def install(apk, prefs):
    """第一次安裝，寫好 App 設定。"""
    global uid
    print(adb("install", "-r", apk))
    adb("root"); time.sleep(3); adb("wait-for-device")
    uid = re.search(r"userId=(\d+)|uid=(\d+)", sh(f"dumpsys package {PKG}"))
    uid = next(g for g in uid.groups() if g)
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", ok=True)
    open("/tmp/p.xml", "w").write(prefs_xml(prefs))
    put_prefs(); adb("logcat", "-c")


def deployed(seconds=90):
    """等引擎把詞庫編好。"""
    last = None
    for _ in range(seconds // 3):
        size = sh(f"stat -c %s {RIME}/build/t9_zhuyin.table.bin", ok=True).strip()
        if size.isdigit() and size == last: return True
        last = size; time.sleep(3)
    return False


def select():
    print(sh(f"ime enable {IME}"), sh(f"ime set {IME}"))
    sh("settings put secure show_ime_with_hard_keyboard 1")


if PART == "update":
    from update import before_update
    before_update(globals())
else:
    # 新手機：只裝 APK，不放任何設定檔，也不選主題
    install(APK, PREFS); select()
for start in ("am start -a android.settings.APP_SEARCH_SETTINGS",):
    # 鍵盤第一次叫出來時引擎才啟動，接著自己部署
    print(sh(start, ok=True)); t = time.time(); print("部署", deployed(), round(time.time() - t), "秒"); time.sleep(5)
    im = shot("idle")
    if text() is not None:
        print("輸入欄在", start); break
if not shown():
    sh(FIELD); time.sleep(5); im = shot("idle")
print("目前輸入法", sh("settings get secure default_input_method"))
top, bottom = bounds(im)
if not re.search("mInputShown=true", sh("dumpsys input_method")):
    # 鍵盤沒出來：印出原因就停，不要在桌面上亂點
    log = adb("logcat", "-d", "-v", "brief")
    pid = sh(f"pidof {PKG}").strip()
    print("鍵盤沒有出現，pid", pid)
    keep = [l for l in log.splitlines() if PKG in l or "AndroidRuntime" in l or re.search(r"(?i)trime|exception|^\s+at |DEBUG", l) or (pid and f"({pid:>5})" in l)]
    print("\n".join(l[:400] for l in keep[-400:]))
    b = io.BytesIO(); shot("沒有鍵盤").resize((360, 800)).save(b, "JPEG", quality=70); s = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(s), 4000): print("IMG:" + s[i:i + 4000])
    sys.exit(1)
print("鍵盤範圍", top, bottom, "螢幕", im.size)
W, H = im.width, bottom - top
COL = {0: 8.5, 1: 28, 2: 50, 3: 72, 4: 91.5}
xy = lambda px, row: (round(W * px / 100), round(top + H * (row + .5) / 5))
bar = top - round(22 * D)
KEY = {k: xy(COL[c], r) for k, (r, c) in {
    "ㄅ": (0, 1), "ㄍ": (0, 2), "ㄓ": (0, 3), "del": (0, 4), "ㄆ": (1, 1), "ㄎ": (1, 2), "ㄔ": (1, 3), "clear": (1, 4),
    "ㄇ": (2, 1), "ㄏ": (2, 2), "ㄕ": (2, 3), "@": (2, 4), "：": (3, 0), "ㄈ": (3, 1), "tone": (3, 2), "ㄖ": (3, 3)}.items()}
KEY.update({"123": xy(6, 4), "emoji": xy(17.5, 4), "，": xy(28.5, 4), "space": xy(50, 4), "。": xy(74.5, 4), "enter": xy(91.5, 4)})
qy = lambda px, row: (round(W * px / 100), round(top + H * (row + .5) / 4))
for i, c in enumerate("qwertyuiop"): KEY[c] = qy(5 + 10 * i, 0)
for i, c in enumerate("asdfghjkl"): KEY[c] = qy(10 + 10 * i, 1)
KEY["shift"] = qy(7.5, 2)
GROUP = {z: g for g, zs in {"ㄅ": "ㄅㄉㄚ", "ㄍ": "ㄍㄐㄞ", "ㄓ": "ㄓㄗㄢㄦ", "ㄆ": "ㄆㄊㄛ", "ㄎ": "ㄎㄑㄟ", "ㄔ": "ㄔㄘㄣㄧ", "ㄇ": "ㄇㄋㄜ", "ㄏ": "ㄏㄒㄠㄡ", "ㄕ": "ㄕㄙㄤㄨ", "ㄈ": "ㄈㄌㄝ", "ㄖ": "ㄖㄥㄩ"}.items() for z in zs}
TONES = {"ˇ": 1, "ˋ": 2, "ˊ": 3, "˙": 4}


def tap(*names):
    for n in names:
        sh("input tap %d %d" % KEY[n]); time.sleep(.25)


def zhuyin(s):
    """照 SwiftKey 的打法：一聲按空白，其他按聲調鍵。"""
    for c in s:
        if c in TONES: tap(*["tone"] * TONES[c])
        elif c == "ˉ": tap("space")
        else: tap(GROUP[c])


def swipe(n, dx, dy=0, ms=120):
    x, y = KEY[n] if isinstance(n, str) else n
    sh(f"input swipe {x} {y} {x + dx} {y + dy} {ms}"); time.sleep(1.2)


def hold_slide(n, dx):
    x, y = KEY[n]
    c = [f"input motionevent DOWN {x} {y}", "sleep 0.6"] + [f"input motionevent MOVE {x + dx * i // 8} {y}" for i in range(1, 9)] + [f"input motionevent UP {x + dx} {y}"]
    sh("; ".join(c)); time.sleep(.6)


def wipe():
    tap("clear"); sh("input keyevent KEYCODE_MOVE_END"); sh("for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do input keyevent 67; done"); time.sleep(.5)


def focus(why):
    print("焦點", why, sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp|mInTouchMode'; dumpsys input_method | grep -E 'mCurFocusedWindow=|mServedView|mServedInputConnection|mInputShown|mCurClient='", ok=True).split("\n"))


# ---- 實際操作 ----
def dump(tag, since=None):
    log = adb("logcat", "-d", "-v", "time")
    pid = sh(f"pidof {PKG}", ok=True).strip()
    keep = [l for l in log.splitlines() if PKG in l or "AndroidRuntime" in l or re.search(r"(?i)exception|InputMethodManagerService|ImeTracker", l) or (pid and f"({pid:>5})" in l)]
    print(tag, "pid", pid); print("\n".join(l[:300] for l in keep[-150:]))


def height():
    r = re.findall(r"touchable region|mInputShown=(\w+)", sh("dumpsys input_method"))
    im = shot("重開")
    return min((y for y in range(im.height) if all(abs(c - 0x14) <= 2 for c in im.getpixel((3, y))) and all(abs(c - 0x14) <= 2 for c in im.getpixel((im.width - 4, y)))), default=None)


def set_theme(pkg, theme):
    """換主題，兩個儲存區都寫。"""
    u = re.search(r"(?:userId|uid)=(\d+)", sh(f"dumpsys package {pkg}"))[1]
    open("/tmp/o.xml", "w").write(prefs_xml({**PREFS, "selected_theme": theme})); sh(f"am force-stop {pkg}")
    for base in (f"/data/user/0/{pkg}", f"/data/user_de/0/{pkg}"):
        sh(f"mkdir -p {base}/shared_prefs"); adb("push", "/tmp/o.xml", f"{base}/shared_prefs/{pkg}_preferences.xml")
        sh(f"chown -R {u}:{u} {base}/shared_prefs; restorecon -R {base}/shared_prefs")


def top_app():
    m = re.search(r"mCurrentFocus=.* (\S+)/", sh("dumpsys window"))
    return m[1].split(".")[-1] if m else "?"


def drawn():
    """鍵盤真的畫出來了，不是一片空白：底色 #141414 要夠多。"""
    im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
    column = [im.getpixel((3, y)) for y in range(im.height)]
    return sum(all(abs(c - 0x14) <= 2 for c in p) for p in column) > 200 * D


def restarts():
    """App 被系統關掉後，點輸入欄，鍵盤每次都要出來。拿未修改的同文和系統鍵盤對照。"""
    official, latin = "com.osfans.trime", "com.android.inputmethod.latin"
    service = "com.osfans.trime.ime.core.TrimeInputMethodService"
    search = ("設定搜尋", "am start -a android.settings.APP_SEARCH_SETTINGS", "com.android.settings.intelligence")
    contact = ("新增聯絡人", "am start -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact", "com.android.contacts")
    t9, stock, system = ("九鍵版", PKG, service, "t9_zhuyin_app.trime"), ("未修改的 3.3.13", official, service, "trime"), ("系統鍵盤", latin, ".LatinIME", None)
    if len(sys.argv) > 2:
        adb("install", "-r", sys.argv[2]); set_theme(official, "trime")
        sh(f"am start -n {official}/com.osfans.trime.ui.main.MainActivity"); time.sleep(25)
        rows = [(contact, stock), (contact, t9), (search, stock), (search, t9), (contact, system), (search, system)]
    else:
        rows = [(contact, t9), (search, t9)]
    for (page, start, app), (name, pkg, cls, theme) in rows:
        if theme: set_theme(pkg, theme)
        sh(f"ime enable {pkg}/{cls}; ime set {pkg}/{cls}"); time.sleep(3)
        marks = []
        for i in range(25 if (page, name) == ("新增聯絡人", "九鍵版") else 10):
            sh(f"input keyevent 3; am force-stop {app}"); time.sleep(1); adb("logcat", "-c")
            sh(f"kill -9 $(pidof {pkg})", ok=True); time.sleep(i % 2 * 2)
            sh(start); time.sleep(5)
            mark = "自" if shown() else "－"
            if mark == "－":
                for k in (1, 2):
                    if app == search[2]: sh(FIELD)
                    else:
                        sh("uiautomator dump /sdcard/u.xml", ok=True)
                        m = re.search(r'text="First name"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]', sh("cat /sdcard/u.xml"))
                        if m: x1, y1, x2, y2 = map(int, m.groups()); sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                    time.sleep(3)
                    if shown(): mark = "點" * k; break
                else:
                    # 是頁面自己叫鍵盤收起來，還是鍵盤真的沒出來
                    hid = "onRequestHide at ORIGIN_CLIENT_HIDE_SOFT_INPUT" in "".join(l for l in adb("logcat", "-d").splitlines() if app in l)
                    mark = "頁面收起" if hid else f"沒（{top_app()}）"
                    if not hid and pkg == PKG: diagnose("重開後沒有鍵盤")
            if pkg == PKG and mark[0] in "自點" and not drawn():
                time.sleep(4)
                if not drawn(): mark = "空白"; len([m for m in marks if m == "空白"]) or diagnose("鍵盤是空白的")
            marks.append(mark)
        print("結果", page, name, " ".join(marks), flush=True)
        if pkg == PKG: results.append(not any(m[0] in "沒空" for m in marks))
        shot(page + name)
    set_theme(PKG, "t9_zhuyin_app.trime"); sh(f"ime enable {IME}; ime set {IME}")


def percent():
    sh(FIELD); time.sleep(3); a = height()
    x = sh(f"cat /data/user/0/{PKG}/shared_prefs/{PKG}_preferences.xml").replace("</map>", '<int name="keyboard_height_percent" value="130" />\n</map>')
    open("/tmp/p.xml", "w").write(x); sh(f"am force-stop {PKG}"); put_prefs(); sh(f"ime enable {IME}; ime set {IME}")
    sh("input keyevent 3; am force-stop com.android.settings.intelligence; am start -a android.settings.APP_SEARCH_SETTINGS"); time.sleep(6); sh(FIELD); time.sleep(4); b = height()
    want = round(250 * D * .3); good = a and b and abs((a - b) - want) <= 8; results.append(bool(good))
    print("通過" if good else "失敗", "鍵盤高度 130%：增加", a and b and a - b, "像素，應為", want)


def same(a, b, box):
    return a.crop(box).tobytes() == b.crop(box).tobytes()


def tap_at(px, py):
    sh(f"input tap {round(px)} {round(py)}"); time.sleep(.6)


def pick(word, n):
    """點候選列裡的某個詞；讀不到文字時照位置點第 n 個（前面都是三個字的詞）。"""
    m = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]' % word, windows())
    print("候選", word, m and m.groups())
    if m: x1, y1, x2, y2 = map(int, m.groups()); tap_at((x1 + x2) / 2, (y1 + y2) / 2)
    else: tap_at((4 + 82 * (n - 1) + 30) * D, bar)


def reading(n):
    """左排的第 n 格（從 0 算），一次看得到 5 格。"""
    tap_at(W * .085, top + H * .8 * (n + .5) / 5)


def sideways():
    """候選列左右滑，滑到後面還能選；往下滑不再展開；⌄ 展開整頁。"""
    strip, keys = (0, bar - round(18 * D), W - round(44 * D), bar + round(18 * D)), (0, top + 20, W, bottom)
    zhuyin("ㄕ"); time.sleep(.5); a = shot("候選")
    swipe((W // 3, bar), 20, 400, 200); ok("候選列往下滑不再展開", same(a, shot("往下滑"), keys))
    swipe((W * 2 // 3, bar), -W // 2, 0, 300); b = shot("候選往左滑"); ok("候選列可以左右滑", not same(a, b, strip) and same(a, b, keys))
    for _ in range(12): swipe((W * 2 // 3, bar), -W // 2, 0, 80)
    c = shot("候選滑到後面"); tap_at(W * .4, bar); got = text()
    ok("滑到後面的候選選得到", got and len(got) == 1 and not same(b, c, strip), repr(got)); wipe()
    zhuyin("ㄕ"); time.sleep(.5); a = shot("候選"); tap_at(W - 50, bar); ok("⌄ 展開整頁", not same(a, shot("候選展開"), keys))
    tap_at(W - 50, bar); ok("⌃ 收起", same(a, shot("候選收起"), keys)); wipe()


def readings():
    """左排：先選好前面的詞，再用讀音限定後面的字；標點在沒打字時回來。"""
    left = (0, top, round(W * .17), top + round(H * .8))
    idle = shot("左排沒打字"); zhuyin("ㄐㄧㄣˉㄊㄧㄢˉㄅㄠˉ"); time.sleep(.5); a = shot("左排讀音")
    ok("打字時左排改列讀音", not same(idle, a, left))
    pick("今天", 2); b = shot("選了今天"); ok("選了前面的詞，左排換成下一個音", not same(a, b, left))
    reading(2); c = shot("限定ㄅㄠ"); tap("space"); time.sleep(.5); check("左排點ㄅㄠ", text(), "今天包"); wipe()
    zhuyin("ㄐㄧㄣˉㄊㄧㄢˉㄅㄠˉ"); time.sleep(.5); pick("今天", 2); reading(2); reading(1)
    shot("改成ㄉㄡ"); tap("space"); time.sleep(.5); check("左排改點ㄉㄡ", text(), "今天都"); wipe()
    ok("沒打字時左排是標點", same(idle, shot("左排回標點"), left)); reading(0); check("左排的標點", text(), "？"); wipe()


def diagnose(why):
    """卡住時看是誰在忙、鍵盤的主執行緒停在哪裡。"""
    print("卡住：", why); pid = sh(f"pidof {PKG}", ok=True).strip(); shot("卡住")
    print(sh("top -b -n 1 -m 12 | head -20", ok=True))
    if pid:
        sh(f"kill -3 {pid}", ok=True); time.sleep(3)
        trace = sh("cat $(ls -t /data/anr/* | head -1)", ok=True)
        for name in ('"main"', '"Rime', '"DefaultDispatcher', '"Thread'):
            for block in [b for b in trace.split("\n\n") if b.startswith(name)][:4]: print(block[:2500], "\n")
    print("\n".join(l[:300] for l in adb("logcat", "-d").splitlines() if f" {pid} " in l and not re.search(r"loading|saving|creating|building", l))[-7000:])


def name_field():
    """新增聯絡人的名字欄：一般的文字欄。設定搜尋那一欄自己說不要建議，所以那裡不預測。"""
    sh("am force-stop com.android.contacts; am start -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact"); time.sleep(6)
    for i in range(12):
        sh("uiautomator dump /sdcard/u.xml", ok=True)
        m = re.search(r'text="First name"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]', sh("cat /sdcard/u.xml"))
        if m: break
        if i == 2: diagnose("聯絡人頁沒有出來")
        time.sleep(3)
    if i: print("聯絡人頁等了", i, "次")
    x1, y1, x2, y2 = map(int, m.groups()); at = ((x1 + x2) // 2, (y1 + y2) // 2, x1 + 30)
    # 像人一樣點一下欄位：聯絡人頁有時叫出了鍵盤，自己的欄位卻沒有焦點，鍵盤送的字收得到，實體鍵的退格收不到
    tap_at(*at[:2]); time.sleep(3)
    return at


def prediction():
    """沒在打字時列出下一個詞，點了接上去；空白鍵照樣是空白。"""
    name_field(); wipe()
    zhuyin("ㄐㄧㄣˉㄊㄧㄢˉ"); tap("space"); time.sleep(.8); a = shot("預測"); tap_at(74 * D, bar); got = text()
    ok("點預測的詞接上去", got and re.fullmatch("今天[一-鿿]{1,4}", got), repr(got)); shot("預測下一個")
    tap("space"); time.sleep(.5); check("預測時按空白是空白", text(), (got or "") + " "); wipe()
    time.sleep(.6); b = shot("句首預測"); tap_at(74 * D, bar); got = text()
    ok("清空後列出句首的詞", got and re.fullmatch("[一-鿿]{1,4}", got), repr(got)); wipe()


def motion(at, *steps):
    """按下後照 steps（橫向 dp）一段一段滑，不放開超過長按的時間，最後放開。"""
    x, y = at
    c = [f"input motionevent DOWN {x} {y}"] + [f"input motionevent MOVE {x + round(s * D)} {y}" for s in steps] + [f"input motionevent UP {x + round(steps[-1] * D)} {y}"]
    print("滑動用時", sh("date +%s%N; " + c[0] + "; " + c[1] + "; date +%s%N; " + "; ".join(c[2:])).split()); time.sleep(.8)


def type_words(*words):
    for w in words: zhuyin(w); tap("space"); time.sleep(.3)


def slide_delete():
    """退格鍵：左滑刪、往右救回來，打到一半的注音先刪；點一下和按住照舊。"""
    today, hello = "ㄐㄧㄣˉㄊㄧㄢˉ", "ㄋㄧˇㄏㄠˇ"
    wipe(); type_words(today, hello); check("滑動前", text(), "今天你好")
    motion(KEY["del"], -20, -32, -82); check("退格鍵左滑刪三個字", text(), "今"); wipe()
    type_words(today, hello); motion(KEY["del"], -20, -32, -82, -27); check("滑過頭往右救回兩個字", text(), "今天你"); wipe()
    type_words(today); zhuyin(hello); motion(KEY["del"], -20, -32); shot("組字時滑一格"); check("組字時滑一格，前面的字不動", text(), "今天"); tap("clear"); wipe()
    type_words(today); zhuyin(hello); motion(KEY["del"], -20, -32, -200, -340, -200, 30); shot("組字時滑到底再救回")
    tap("space"); time.sleep(.5); check("注音和前面的字都救得回來", text(), "今天你好"); tap("del"); time.sleep(.3); check("點一下退格刪一個字", text(), "今天你")
    wipe(); type_words(today, hello, today); x, y = KEY["del"]; sh(f"input swipe {x} {y} {x} {y} 1800"); time.sleep(.8); check("按住退格連續刪", text() in ("", "First name"), True); wipe()


def switch_punct():
    """⋯ 裡按一下全形／半形標點，再回鍵盤。"""
    tap_at(W - 22 * D, bar); time.sleep(1); shot("選單的標點開關")
    x = windows()
    m = re.search(r'text="([^"]*標點[^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]', x)
    print("標點開關", m and m.groups())
    if m: x1, y1, x2, y2 = map(int, m.groups()[1:]); tap_at((x1 + x2) / 2, (y1 + y2) / 2 - 10 * D)
    else: tap_at(W * .375, top + H * .45)
    time.sleep(.8); shot("按了標點開關"); tap_at(22 * D, bar); time.sleep(.6)


def half_punct():
    """半形標點：鍵面和打出來的字一起換，左排照樣列讀音，重開後記得。"""
    left = (0, top, round(W * .17), top + round(H * .8)); col = lambda r: xy(8.5, r)
    wipe(); full = shot("全形標點"); switch_punct(); half = shot("半形標點")
    ok("左排鍵面換成半形", not same(full, half, left)); y = KEY["，"][1]; row = lambda k: (KEY[k][0] - round(12 * D), y - round(20 * D), KEY[k][0] + round(12 * D), y + round(20 * D))
    ok("逗號和句號的鍵面也換", not same(full, half, row("，")) and not same(full, half, row("。")))
    for at in (col(0), col(1), col(2), col(3), KEY["，"], KEY["。"]): tap_at(*at)
    check("打出來是半形", text(), "?!...:,."); wipe()
    zhuyin("ㄋㄧˇㄏㄠˇ"); tap("，"); time.sleep(.5); check("打到一半按半形逗號", text(), "你好,"); wipe()
    zhuyin("ㄐㄧㄣˉㄊㄧㄢˉㄅㄠˉ"); time.sleep(.5); shot("半形時的讀音"); pick("今天", 3); reading(2); tap("space"); time.sleep(.5); check("半形時左排照樣選讀音", text(), "今天包"); wipe()
    tap("ㄖ"); time.sleep(.5); shot("半形時讀音下面的標點"); reading(3); time.sleep(.4); got = text(); ok("讀音下面的問號也是半形", got and re.fullmatch(r"[^?]\?", got), repr(got)); wipe()
    x, y = KEY["："]; sh(f"input motionevent DOWN {x} {y}; sleep 0.7"); shot("半形時長按冒號"); sh(f"input motionevent UP {x} {y}"); time.sleep(.5)
    got = text(); ok("長按冒號跳出的也是半形", got in ("、", ";", "&quot;&quot;", "~"), repr(got)); wipe()
    sh(f"am force-stop {PKG}"); sh(f"ime enable {IME}; ime set {IME}"); name_field(); wipe(); tap_at(*col(0)); check("重開後記得是半形", text(), "?"); wipe()
    switch_punct(); ok("再按一次變回全形", same(full, shot("變回全形"), left))
    for at in (col(0), col(1), col(2), col(3), KEY["，"], KEY["。"]): tap_at(*at)
    check("全形打出來不變", text(), "？！…：，。"); wipe()


def clips():
    return sh(f"sqlite3 /data/user/0/{PKG}/databases/clipboard.db 'select text,pinned from t_data order by pinned desc,time desc'").split()


def copy(word, at):
    """打一個字，長按選起來，再複製。"""
    wipe(); sh(f"input text {word}"); time.sleep(.6); sh(f"input swipe {at[2]} {at[1]} {at[2]} {at[1]} 900"); time.sleep(1); shot("選取" + word); sh("input keyevent 278"); time.sleep(1)


def open_clipboard():
    tap_at(22 * D, bar); time.sleep(1)


def clipboard():
    """剪貼簿：兩欄、釘選、滑動刪除、搜尋、貼上、1 小時後清除。"""
    card = lambda col, row: (W * (.25 + .5 * col), top + (4 + 46 + 92 * row) * D)
    at = name_field()
    swipe("space", -200)
    for w in ("apple", "banana", "cherry"): copy(w, at)
    wipe(); swipe("space", 200); print("剪貼簿內容", clips()); tap("clear"); open_clipboard(); shot("剪貼簿")
    px, py = card(1, 0); tap_at(W - (4 + 5 + 17) * D, top + (4 + 5 + 34 + 6 + 17) * D); time.sleep(.8); shot("釘選")
    got = clips(); ok("釘選的排最前面", got[:1] == ["banana|1"], got)
    px, py = card(1, 0); 
    for i in range(3):  # 虛擬手機忙的時候，滑太快會收不到
        swipe((round(px - 60), round(py)), -W // 2, 0, 150 + 150 * i); time.sleep(.8); got = clips()
        if len(got) < 3: break
    print("滑了", i + 1, "次"); ok("滑動刪除", got == ["banana|1", "apple|0"], got); shot("滑動刪除")
    size = 44 * D; tap_at(W - size * 2.5, bar); time.sleep(1); im = shot("搜尋"); ok("搜尋時還有鍵盤", shown())
    swipe("space", -200); tap("q"); time.sleep(.5); shot("搜尋不到"); ok("搜尋的字沒有打進輸入欄", text() == "First name", repr(text()))
    swipe(qy(92.5, 2), -round(75 * D), 0, 200); tap("a"); time.sleep(.5); shot("搜尋到"); tap_at(88 * D, bar - 55 * D); check("點搜尋結果貼上", text(), "banana")
    wipe(); swipe("space", 200); open_clipboard(); px, py = card(0, 0); tap_at(px - 60, py); time.sleep(.6); check("點卡片貼上", text(), "banana")
    old = int(time.time() * 1000) - 2 * 3600 * 1000; wipe(); sh(f"am force-stop {PKG}")
    print(sh(f"sqlite3 /data/user/0/{PKG}/databases/clipboard.db 'update t_data set time={old}'")); sh(f"ime enable {IME}; ime set {IME}"); name_field()
    got = clips(); ok("過了 1 小時只留釘選的", got == ["banana|1"], got)


def typing():
    global x, y
    wipe(); zhuyin("ㄋㄧˇㄏㄠˇ"); shot("你好"); tap("space"); time.sleep(.5); check("你好，空白選字", text(), "你好")
    wipe(); zhuyin("ㄐㄧㄣˉㄊㄧㄢˉ"); shot("今天"); tap("space"); time.sleep(.5); check("一聲按空白", text(), "今天")
    shot("before-slide"); hold_slide("space", -130); tap("，"); time.sleep(.5); got = text()
    print("按住空白往左滑 130 像素後插入逗號：", got); results.append(got in ("，今天", "今，天")); print("通過" if results[-1] else "失敗", "按住空白滑動移游標")
    wipe(); tap("ㄅ", "space"); shot("注音符號")
    tap("clear"); x, y = KEY["ㄍ"]; sh(f"input swipe {x} {y} {x} {y} 700"); time.sleep(.6); shot("長按")
    sh(f"input tap {x} {y - 160}"); time.sleep(.5); tap("space"); time.sleep(.5); shot("長按後"); wipe()
    sideways(); readings()
    wipe(); swipe("space", -200); shot("英文"); tap("a", "b") if "b" in KEY else tap("a"); tap("shift", "s"); time.sleep(.3)
    x, y = KEY["shift"]; sh(f"input tap {x} {y} & sleep 0.12; input tap {x} {y}"); time.sleep(.5); shot("大寫鎖定"); tap("d", "f"); time.sleep(.5)
    check("英文、單次大寫、鎖定大寫", text(), "aSDF")
    swipe("space", 200); shot("回注音"); wipe(); zhuyin("ㄨㄛˇ"); tap("space"); time.sleep(.5); check("滑回注音再打", text(), "我")
    sh(f"input tap {W - round(22 * D)} {bar}"); time.sleep(1.5); shot("選單")
    sh("input keyevent 4"); time.sleep(1)
    prediction(); slide_delete(); half_punct()


# 分兩半，可以在兩台虛擬手機上同時跑
def update():
    from update import after_update
    after_update(globals())


PARTS = {"typing": (typing,), "pages": (clipboard, restarts, percent), "update": (update,)}

try:
    for part in PARTS[PART]: part()
except Exception as e:
    import traceback; traceback.print_exc(); results.append(False)

finish()
