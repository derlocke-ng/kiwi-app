#!/usr/bin/env python3
"""ui.py ls | tap TEXT [n] | tick TEXT | edit N TEXT | write N TEXT | has TEXT | is TEXT | shot NAME | page [JS] | press TEXT  -- Kiwi's screen on the emulator, by its words."""
import json, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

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


WORDS = "location.pathname.split('/')[1] + ' ' + document.readyState + ': ' + document.body.innerText"


def page(js=WORDS):
    """The words of the page in Kiwi's web view as the web view itself has them (a test build lets adb ask): the screen's own reading
    often has nothing of a page that was just loaded anew, and a login page is kept out of pictures."""
    import base64, json, socket, urllib.request
    pid = sh("pidof", "io.github.derlocke_ng.kiwi").split()
    if not pid:
        return "(Kiwi does not run)"
    subprocess.run(["adb", "forward", "tcp:9333", "localabstract:webview_devtools_remote_" + pid[0]], capture_output=True)
    try:
        at = [t for t in json.load(urllib.request.urlopen("http://127.0.0.1:9333/json", timeout=10)) if t.get("type") == "page"]
        if not at:
            return "(no page)"
        s = socket.create_connection(("127.0.0.1", 9333), 10)
        s.sendall(("GET %s HTTP/1.1\r\nHost: 127.0.0.1:9333\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: %s\r\n\r\n" % (
            "/" + at[0]["webSocketDebuggerUrl"].split("/", 3)[3], base64.b64encode(os.urandom(16)).decode())).encode())
        f = s.makefile("rb")
        while f.readline().strip():
            pass
        ask = json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {"returnByValue": True, "expression": js}}).encode()
        mask = os.urandom(4)
        s.sendall(bytes([0x81, 0xFE]) + len(ask).to_bytes(2, "big") + mask + bytes(c ^ mask[i % 4] for i, c in enumerate(ask)))
        while True:
            n = f.read(2)[1] & 127
            n = int.from_bytes(f.read(2), "big") if n == 126 else int.from_bytes(f.read(8), "big") if n == 127 else n
            got = json.loads(f.read(n))
            if got.get("id") == 1:
                return got["result"]["result"].get("value") or "(nothing)"
    except (OSError, ValueError, KeyError, IndexError) as e:
        return "(not known: %r)" % e


what, more = sys.argv[1], sys.argv[2:]
if what == "page":
    print(" ".join(page(*more[:1]).split()))
    sys.exit()
if what == "press":         # a button of the page, tapped where the page has it: the screen's own reading may have nothing of it
    at = page("(function(){var b=[].slice.call(document.querySelectorAll('button,a,input[type=submit]')).filter(function(e){"
              "return (e.innerText||e.value||'').trim()===%s && e.offsetParent})[0]; if(!b) return 'none'; b.scrollIntoView({block:'center'});"
              "var r=b.getBoundingClientRect(), d=devicePixelRatio; return 'at '+Math.round((r.left+r.width/2)*d)+' '+Math.round((r.top+r.height/2)*d)})()" % json.dumps(more[0])).split()
    view = [n for _, kind, _, n in nodes() if kind == "WebView"]
    if at[:1] != ["at"] or not view:
        sys.exit("not on the page: " + more[0])
    left, top = re.findall(r"\d+", view[0].get("bounds"))[:2]
    sh("input", "tap", str(int(left) + int(at[1])), str(int(top) + int(at[2])))
    sys.exit()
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
elif what == "tick":        # the box in the row of these words
    row, boxes = [x for x in nodes() if x[0] == more[0]], [x for x in nodes() if x[1] == "CheckBox"]
    if not row or not boxes:
        sys.exit("no row or no box: " + more[0])
    x, y = min(boxes, key=lambda b: abs(b[2][1] - row[0][2][1]))[2]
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
