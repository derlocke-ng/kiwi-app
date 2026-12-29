"""rounds.py N, in the throwaway control node's container (store.sh): the secret store closed while twelve others ask what Kiwi asks and write, then
opened again, by the password and by the recovery key in turn. Ends at the first round that does not open.

A test with invites and a few reads alone passed 60 rounds on kiwi-server 2.449.0, whose fault this is about (/fleet/secrets a real folder, "exists and
is not the secret store's link"): what is asked here has to stay what Kiwi really asks."""
import base64, json, os, random, ssl, sys, threading, time, urllib.request as u
sys.path.insert(0, "/io"); import net
N = int(sys.argv[1]); ctx = ssl._create_unverified_context(); BASE = "https://127.0.0.1:8743"
pw = os.environ["PW"]; key = open("/io/recovery.key").read().strip()
def call(m, p, body=None, tok=None, t=60):
    h = {"Accept": "application/json"}
    if body is not None: h["Content-Type"] = "application/json"
    if tok: h["Authorization"] = "Bearer " + tok
    try:
        with u.urlopen(u.Request(BASE + p, None if body is None else json.dumps(body).encode(), h, method=m), context=ctx, timeout=t) as r: return r.status, json.loads(r.read() or b"{}")
    except u.HTTPError as e:
        raw = e.read()
        try: return e.code, json.loads(raw)
        except ValueError: return e.code, {"raw": raw[:200].decode("utf8", "replace")}
    except Exception as e: return 0, {"raw": repr(e)[:200]}
locked = lambda: call("GET", "/healthz")[1].get("locked")
def wait(want, most=60):
    t = time.time()
    while time.time() - t < most:
        if locked() is want: return time.time() - t
        time.sleep(0.1)
    return None
import collections
fails, times, wrote, said = [], [], [0, 0], collections.Counter()
for r in range(1, N + 1):
    tok = net.token(); stop = threading.Event()
    def busy(i):
        n = 0
        while not stop.is_set():
            n += 1
            asks = [("POST", "/api/invite", {})] + [("GET", x, None) for x in ("/", "/machines", "/services", "/unlock", "/controllers", "/access", "/federation", "/backups", "/accounts", "/recovery",
                "/settings", "/devices", "/activity", "/modules", "/compliance", "/hosts/cobbler", "/api/home", "/api/status", "/api/machines", "/api/unlock", "/api/unlock/kit", "/api/registry", "/api/sshca",
                "/api/watch", "/api/applying", "/api/timeline", "/api/steps", "/api/control/where", "/api/ca", "/api/settings", "/api/machine-table", "/api/find?q=pi")] + [("POST", "/api/unlock/key", {"public": "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAI" + base64.b64encode(os.urandom(32)).decode()[:43]})]
            m, p, b = asks[(i * 3 + n) % len(asks)]
            s, a = call(m, p, b, tok, 30)
            if s != 200: said[(m, p, s, str(a.get('error') or a)[:70])] += 1
            if m == "POST": wrote[0 if s == 200 else 1] += 1
    ts = [threading.Thread(target=busy, args=(i,)) for i in range(12)]; [t.start() for t in ts]
    time.sleep(random.uniform(0.3, 1.2)); s, a = call("POST", "/api/store/close", {}, tok); shut = wait(True, 20); time.sleep(0.5); stop.set(); [t.join() for t in ts]
    folder = os.path.isdir("/fleet/secrets") and not os.path.islink("/fleet/secrets")
    if s != 200 or shut is None: fails.append((r, "close", s, a)); print(r, "NOT CLOSED", s, a, flush=True)
    t0 = time.time(); way = "password" if r % 2 else "recovery"
    if way == "password": s, a = call("POST", "/api/store/open", {"password": pw}, tok)
    else:
        new = "r%d%s" % (r, os.urandom(6).hex()); s, a = call("POST", "/api/recover", {"recovery": key, "new": new, "again": new}, tok)
        if s == 200: pw = new; os.environ["PW"] = new
    ok = wait(False, 30); took = time.time() - t0
    if s != 200 or ok is None: fails.append((r, way, s, a)); print("round %d %s: DOES NOT OPEN %s %s folder=%s" % (r, way, s, json.dumps(a)[:220], folder), flush=True); break
    times.append(took); print("round %d %s: open in %.1f s%s" % (r, way, took, " (a real folder stood there)" if folder else ""), flush=True)
print("ROUNDS %d FAILED %d  writes taken %d refused %d  open: min %.1f median %.1f max %.1f s" % (len(times) + len(fails), len(fails), wrote[0], wrote[1], min(times or [0]), sorted(times or [0])[len(times) // 2], max(times or [0])))
for k, v in said.most_common(12): print('   ', v, *k)
sys.exit(1 if fails or len(times) < N else 0)
