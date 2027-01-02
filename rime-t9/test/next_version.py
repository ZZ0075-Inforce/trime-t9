#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""next_version.py <新版.apk> <輸出.apk>：做一個「再下一版」給更新測試用，主題和詞庫各改一處。還沒對齊、沒簽署。"""
import hashlib, json, sys, zipfile

CHANGES = {
    "shared/t9_zhuyin_app.trime.yaml": lambda b: b.replace("<   中   >".encode(), "下一版".encode()),
    "shared/t9_zhuyin.phrases.dict.yaml": lambda b: b.rstrip() + "\n新版卡車\tㄒㄧㄣ ㄅㄢˇ ㄎㄚˇ ㄔㄜ\t900000\n".encode(),
}
src = zipfile.ZipFile(sys.argv[1])
sums = json.loads(src.read("assets/checksums.json"))
changed = {}
for path, change in CHANGES.items():
    old = src.read("assets/" + path); changed["assets/" + path] = new = change(old)
    assert new != old, path
    sums["files"][path] = hashlib.sha256(new).hexdigest()
sums["sha256"] = hashlib.sha256(json.dumps(sums["files"]).encode()).hexdigest()
changed["assets/checksums.json"] = json.dumps(sums).encode()
with zipfile.ZipFile(sys.argv[2], "w") as out:
    for i in src.infolist():
        if not i.filename.startswith("META-INF/") or i.filename.startswith("META-INF/services"):
            out.writestr(i, changed.get(i.filename) or src.read(i))
