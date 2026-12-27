#!/usr/bin/env python3
"""ui.py ls | tap TEXT [n] | edit N TEXT | write N TEXT | has TEXT | is TEXT | shot NAME  -- Kiwi's screen on the emulator, by its words."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

W = os.environ.get("W", "/tmp/kiwi-trial")


def sh(*a):
    return subprocess.run(["adb", "shell", *a], capture_output=True, text=True).stdout


def nodes():
    for _ in range(5):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml >/dev/null 2>&1")
        x = sh("cat /sdcard/u.xml")
        try:
            root = ET.fromstring(x[x.index("<?xml"):])
        except (ValueError, ET.ParseError):
            time.sleep(1)       # something on the screen moves: it is dumped once it rests
            continue
        out = []
        for n in root.iter("node"):
            b = list(map(int, re.findall(r"\d+", n.get("bounds"))))
            text = n.get("text") or ("[" + n.get("content-desc") + "]" if n.get("content-desc") else "")
            out.append((text, n.get("class").split(".")[-1], ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2), n))
        return out
    return []


def found(text):
    all_ = nodes()
    return [x for x in all_ if x[0] == text] or [x for x in all_ if text.lower() in x[0].lower()]


def field(n):
    return [x for x in nodes() if x[1] == "EditText"][n]


def edit(n, text):
    x, y = field(n)[2]
    sh("input", "tap", str(x), str(y))
    time.sleep(1)
    for i in range(0, len(text), 5):         # typed whole, letters get lost
        sh("input", "text", text[i:i + 5])
        time.sleep(0.05)


def clear(n):
    """Emptied from wherever the tap put the cursor, both ways: a long key wraps, and End is only its line's end."""
    x, y = field(n)[2]
    sh("input", "tap", str(x), str(y))
    time.sleep(1)
    sh("input", "keyevent", *(["67"] * 100 + ["112"] * 100))
    time.sleep(1)


what, more = sys.argv[1], sys.argv[2:]
if what == "ls":
    for text, kind, at, n in nodes():
        if text or kind in ("EditText", "CheckBox", "Switch"):
            print(at, "" if kind == "TextView" else kind, repr(text), "CHECKED" if n.get("checked") == "true" else "", "" if n.get("enabled") == "true" else "DISABLED")
elif what == "has":
    sys.exit(not found(more[0]))
elif what == "is":       # the very words, nothing that only holds them ("Close", not "[Close]")
    sys.exit(not [x for x in nodes() if x[0] == more[0]])
elif what == "tap":
    hits = found(more[0])
    if not hits:
        sys.exit("not on the screen: " + more[0])
    x, y = hits[int(more[1]) if len(more) > 1 else 0][2]
    sh("input", "tap", str(x), str(y))
elif what == "edit":
    edit(int(more[0]), more[1])
elif what == "write":       # what stands there replaced, and read back: a busy runner loses a letter now and then
    n, text = int(more[0]), more[1]
    for _ in range(3):
        if field(n)[0]:
            clear(n)
        edit(n, text)
        time.sleep(1)
        there = field(n)[0]
        # a password shows as dots: its length is all there is to see
        if there == text or set(there) == {"\u2022"} and len(there) == len(text):
            sys.exit()
    sys.exit("the field does not take it whole")
elif what == "shot":
    os.makedirs(W + "/shots", exist_ok=True)
    open("%s/shots/%s.png" % (W, more[0]), "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
