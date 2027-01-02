"""net.py setup CODE | ask METHOD PATH [json] | login | front | second A B | spare | rotate [finish|undo] | wireguard [switch|back|finish] | ways | backup | all_admins  -- beside the throwaway control node, in its container.

The network lives for one run. Its password comes in PW, its first controller's key (laptop-2) rests in /io."""
import base64, http.cookiejar, json, os, re, shutil, ssl, subprocess, sys, time, urllib.error, urllib.parse, urllib.request

B, X, KEY = "https://127.0.0.1:8743", ssl._create_unverified_context(), "/io/laptop-2.key"
ANSWERS = {"timezone": "Etc/UTC", "keyboard": "us", "locale": "en_US.UTF-8", "domain": "papaya.home", "mesh": "10.162.0.0/16",
           "admin_key": "generate", "store_keys": "combined", "lan_subnet": "10.89.1.0/24", "lan_gateway": "10.89.1.1",
           "master_where": "vps", "exit": "riseup", "exit_country": "Germany", "master_name": "cobbler", "master_disk": "auto",
           "this_preset": "cloud", "master_address": "203.0.113.7"}


def call(method, path, body=None, token=None):
    head = dict({"Content-Type": "application/json"}, **({"Authorization": "Bearer " + token} if token else {}))
    r = urllib.request.Request(B + path, method=method, data=None if body is None else json.dumps(body).encode(), headers=head)
    try:
        with urllib.request.urlopen(r, context=X, timeout=200) as a:
            return a.status, json.loads(a.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")


def token():
    challenge = base64.b64decode(call("POST", "/api/controller/hello", {"name": "laptop-2"})[1]["challenge"])
    return subprocess.run(["age", "-d", "-i", KEY], input=challenge, capture_output=True, check=True).stdout.decode()


def setup(code):
    from kiwiserver import store
    secret, public = store.keygen(True)
    status, said = call("POST", "/api/setup", {"code": code, "answers": ANSWERS, "password": os.environ["PW"], "controller": {"name": "laptop-2", "key": public}})
    if status != 200:
        sys.exit("%s %s" % (status, said))
    open(KEY, "w").write(secret)
    open("/io/recovery.key", "w").write(said["recovery_key"])


def page():
    """The control page, logged in with the network password."""
    o = urllib.request.build_opener(urllib.request.HTTPSHandler(context=X), urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    fields = dict(re.findall(r'<input type="hidden" name="(\w+)" value="([^"]*)"', o.open(B + "/login").read().decode()), password=os.environ["PW"])
    return o, o.open(urllib.request.Request(B + "/login", data=urllib.parse.urlencode(fields).encode(), headers={"Origin": B})).url


def login():
    """The secret store opened as the page's own login does it."""
    print(page()[1])


def all_admins():
    """Controllers' roles off, on the page: what a person may do after a restore from a backup that names nobody's controllers."""
    o, _ = page()
    csrf = re.search(r'name="csrf" value="([^"]+)"', o.open(B + "/controllers").read().decode()).group(1)
    print(o.open(urllib.request.Request(B + "/controllers/roles", data=urllib.parse.urlencode({"csrf": csrf, "on": ""}).encode(), headers={"Origin": B})).url)


def front():
    """A certificate of the network's CA for the names of the page, for front.py."""
    from kiwiserver import certs
    # (/io/names: what the page is called by now, after `rename`)
    pages = open("/io/names").read().split() if os.path.exists("/io/names") else ["control.papaya.home"]
    certs._ensure_names_cert("/fleet/secrets/ca", "front", pages + ["control-spare.papaya.home", "status.papaya.home"], 90, 3650, None, False)
    os.makedirs("/io/tls", exist_ok=True)
    for name in ("fullchain.pem", "privkey.pem"):
        shutil.copy("/fleet/secrets/ca/hosts/front/" + name, "/io/tls/" + name)


def nobody_seen():
    """The list of the machines that reported once, empty: where it was missing the control node (2.450.0) has every machine in it as one that may have,
    and a rotation would wait for those of this made-up network, which are never installed."""
    json.dump({}, open("/fleet/control/agents-seen.json", "w"))


def rotate(at=""):
    """A step of the CA's rotation as the page starts it, waited for, and the page's own certificate as it is after it."""
    nobody_seen()
    who = token()
    status, said = call("POST", "/api/jobs", {"action": "rotate-ca", "hosts": [], "at": at}, who)
    if status != 200:
        sys.exit("%s %s" % (status, said))
    for _ in range(120):
        job = call("GET", "/api/jobs/" + said["job"], token=who)[1]
        if job.get("state") not in ("running", "waiting"):
            break
        time.sleep(1)
    front()
    print(job.get("state"), job.get("error") or "", call("GET", "/api/ca")[1]["ca"].count("BEGIN CERTIFICATE"), "CA")
    sys.exit(job.get("state") != "ok")


def wireguard(at=""):
    """A step of the first master's WireGuard key's rotation, as the page starts it, waited for."""
    who = token()
    status, said = call("POST", "/api/jobs", {"action": "rotate-wireguard", "hosts": [], "module": "cobbler", "at": at}, who)
    if status == 400 and said.get("reason") == "switch-waits":     # (the phone that is away has not fetched it: the very case tried)
        status, said = call("POST", "/api/jobs", {"action": "rotate-wireguard", "hosts": [], "module": "cobbler", "at": "switch-anyway"}, who)
    if status != 200:
        sys.exit("%s %s" % (status, said))
    for _ in range(120):
        job = call("GET", "/api/jobs/" + said["job"], token=who)[1]
        if job.get("state") not in ("running", "waiting"):
            break
        time.sleep(1)
    print("wireguard", at or "announce", job.get("state"), job.get("error") or "")
    sys.exit(job.get("state") != "ok")


def written(change):
    """The network file changed, and encrypted where the control node reads it when it starts."""
    import yaml
    from kiwiserver import store
    fleet = yaml.safe_load(open("/fleet/fleet.yaml"))
    change(fleet)
    text = yaml.safe_dump(fleet, sort_keys=False).encode()
    open("/fleet/fleet.yaml", "wb").write(text)
    open("/fleet/fleet.yaml.age", "wb").write(store.encrypt_bytes("/fleet/secrets.recipients", text))


def rename(*names):
    """The control page is called names[0] from the control node's next start on; its certificate has all of them."""
    def change(fleet):
        host = fleet["hosts"]["papaya"]
        host.setdefault(host["role"], {}).setdefault("control", {})["control_hostname"] = names[0]
    written(change)
    open("/io/names", "w").write(" ".join(names))
    shutil.rmtree("/fleet/secrets/ca/hosts/front", ignore_errors=True)
    front()


def reset(what=""):
    """How the credential reset stands, as the other controller sees it; `stop`: that one stops it."""
    who = token()
    seen = call("GET", "/api/credential-reset", token=who)[1]
    if what:
        status, seen = call("POST", "/api/credential-reset/" + what, {"by": seen.get("by"), "at": seen.get("at")}, who)
        if status != 200:
            sys.exit("%s %s" % (status, seen))
    print(seen.get("state"), seen.get("by", "-"))


def recover(key, new):
    """A new network password by a recovery key: exit 1 where the control node refuses that key."""
    status, said = call("POST", "/api/recover", {"recovery": open(key).read().strip() if key.startswith("/") else key, "new": new, "again": new}, token())
    print(status, said.get("error") or "")
    sys.exit(status != 200)


def second(a, b):
    """A second master in use beside the first, at the addresses of the two containers."""
    def change(fleet):
        fleet["hosts"]["cobbler"]["master"]["vpn-server"]["wg_host"] = a
        fleet["hosts"]["cobbler-b"] = {"role": "master", "target": "debian", "disk": "auto", "master": {
            "vpn-client": {"vpn_provider": "riseup"}, "mesh_subnet": "10.163.0.0/16", "vpn-server": {"wg_host": b}}}
    written(change)


def stores(*names):
    """These machines keep the network backup: applied once as far as the record goes."""
    def change(fleet):
        fleet.setdefault("defaults", {})["backup"] = dict(fleet.get("defaults", {}).get("backup") or {}, hosts=list(names))
    written(change)
    from kiwiserver import fleetstate
    fleetstate.change("/fleet", lambda state: state.setdefault("applied", {}).update({n: int(time.time()) for n in names}))


def last_job():
    """The newest job as the control node has it, and the end of its log."""
    j = call("GET", "/api/jobs", token=token())[1]["jobs"][0]
    print({k: j.get(k) for k in ("action", "state", "hosts", "reason", "error", "fingerprints")})
    print(call("GET", "/api/jobs/%s/log" % j["id"], token=token())[1].get("text", "")[-900:])


def master_at(a):
    """The one master at the address of its container."""
    def change(fleet):
        fleet["hosts"]["cobbler"]["master"]["vpn-server"]["wg_host"] = a
    written(change)


def keeper():
    """Two machines more: lime with Nextcloud, whose files are backed up, and pear that keeps its backups."""
    def change(fleet):
        fleet["hosts"]["lime"] = {"role": "node", "node": {"modules": ["vpn-client", "reverse-proxy", "cloud", "backup"], "cloud": {"nextcloud_datadir": "/mnt/nextcloud"},
                                                           "backup": {"servers": ["https://backup.pear.papaya.home"]}}}
        fleet["hosts"]["pear"] = {"role": "node", "node": {"docker_dir": "/srv/docker", "modules": ["vpn-client", "reverse-proxy", "backup-server"],
                                                           "backup-server": {"data_dir": "/srv/store"}}}
    written(change)


def travels():
    """pear with a Tang server that is publicly available, applied once as far as the record goes, and two laptops bound to it: plum is chosen for away from home.
    (A name of its own: the control node has a Tang server already.)"""
    from kiwiserver import fleetstate

    def change(fleet):
        fleet["hosts"]["pear"] = {"role": "node", "target": "ucore", "disk": "auto", "node": {
            "modules": ["vpn-client", "tang"], "tang": {"rings": {"shed": "7500"}, "public": {"shed": "7590"}}}}
        fleet["clients"] = {"berry": {"unlock": {"rings": ["shed"]}}, "plum": {"unlock": {"rings": ["shed"], "away": "automatic"}}}
    written(change)
    fleetstate.change("/fleet", lambda state: state.setdefault("applied", {}).update(pear=int(time.time())))


def away_of(name):
    """How this laptop unlocks away from home, as its page has it: what is chosen, and its words."""
    r = urllib.request.Request(B + "/desktops/" + name, headers={"Accept": "application/json", "Authorization": "Bearer " + token()})
    with urllib.request.urlopen(r, context=X, timeout=60) as a:
        place = json.loads(a.read())["place"]
    row = next(r for p in place["parts"] for r in p.get("rows") or [] if r.get("title") == "Away from home")
    print(row["choice"]["value"], dict(row["choice"]["options"])[row["choice"]["value"]])


def signs_in():
    """papaya runs Nextcloud, which signs people in with the network's accounts, as far as the control node's own file says. Nobody answers there: what ends for
    somebody who leaves stays due."""
    def change(fleet):
        host = fleet["hosts"]["papaya"]
        part = host[host["role"]]
        part["modules"] = list(dict.fromkeys((part.get("modules") or []) + ["cloud"]))
    written(change)
    os.makedirs("/fleet/secrets/accounts", mode=0o700, exist_ok=True)
    with open("/fleet/secrets/accounts/papaya-cloud.json", "w") as f:
        json.dump({"client": "papaya-cloud", "secret": "made-up", "url": "https://id.papaya.home"}, f)


def waits_disk():
    """fig, whose disk opens through pear's Tang server and waits for Unlock disk after a restart (At boot is On demand), which wakes by Wake-on-LAN and is
    installed over the network by pear (whose own disk is encrypted, as it reports); both applied as far as the record goes."""
    from kiwiserver import fleetstate

    def change(fleet):
        fleet["hosts"]["pear"] = {"role": "node", "target": "ucore", "disk": "auto", "node": {"modules": ["vpn-client", "tang", "netboot"], "tang": {"rings": {"shed": "7500"}}},
                                   "unlock": {"rings": ["home"]}, "network": {"dhcp": False, "address": "10.89.1.40/24", "gateway": "10.89.1.1", "mac": "52:54:00:81:00:24"}}
        fleet["hosts"]["fig"] = {"role": "node", "target": "ucore", "disk": "auto", "network": {"wol": True, "mac": "52:54:00:81:00:21"}, "unlock": {"rings": ["shed"], "at_boot": "on-demand"}, "node": {"modules": ["vpn-client"]}}
    written(change)
    fleetstate.change("/fleet", lambda state: state.setdefault("applied", {}).update(pear=int(time.time()), fig=int(time.time())))
    open("/io/waits", "w").close()


def sent_as():
    """The newest job a person started (the control node starts its own too: Boot SSH keys, a network backup): what it does, where, and what it was told
    besides (that only the control node's own record of it has)."""
    j = next(j for j in call("GET", "/api/jobs", token=token())[1]["jobs"] if j.get("user") != "control")
    kept = [os.path.join(d, j["id"] + ".json") for top in ("/fleet", "/run", "/var") for d, _, names in os.walk(top) if j["id"] + ".json" in names]
    print(j.get("action"), ",".join(j.get("hosts") or []), " ".join(filter(None, (json.load(open(kept[0])).get("ask", {}).get(k) for k in ("at", "module")))) or "-" if kept else "no record of it")


def empty_disk(name):
    """Whether this machine was added with Use empty disk: True or None, or that there is no such machine."""
    import yaml
    host = yaml.safe_load(open("/fleet/fleet.yaml"))["hosts"].get(name)
    print("no such machine" if host is None else host.get("auto_data_disk"))


def rows_of(path):
    """A place's rows as the control node has them now, to compare with the phone."""
    r = urllib.request.Request(B + path, headers={"Accept": "application/json", "Authorization": "Bearer " + token()})
    with urllib.request.urlopen(r, context=X, timeout=60) as a:
        place = json.loads(a.read())["place"]
    for p in place["parts"]:
        for r in p.get("rows") or []:
            print("%s | %s | %s | %s" % (p.get("title"), r.get("title"), r.get("sub"), [x[0] for x in r.get("pills") or []]))


def company():
    """60 machines more at six sites, m01 .. m60, each with Nextcloud and Git; the group crew opens a few of them, the last ones too."""
    def change(fleet):
        for i in range(1, 61):
            fleet["hosts"]["m%02d" % i] = {"role": "node", "target": "ucore", "node": {"modules": ["vpn-client", "reverse-proxy", "cloud", "git"]},
                                           "network": {"dhcp": True, "site": ("berlin", "hamburg", "bremen", "leipzig", "kassel", "trier")[i % 6]}}
    written(change)
    # (the running control node takes that file as one sent to it, and what was not saved then gives way: m04's keys, once in nine runs)
    for _ in range(60):
        if "m60" in json.dumps(call("GET", "/api/machines", token=token())[1]):
            break
        time.sleep(1)
    else:
        sys.exit("the control node does not take the 60 machines")
    for i in range(1, 61):
        kiwi("enroll", "/fleet/fleet.yaml", "m%02d" % i)
    # (by the control node itself, which runs beside this: a group written by a command was gone again with its next look at its files)
    opens_ = sorted(["cloud.m%02d" % i for i in range(1, 61, 3)] + ["git.m60"])
    for _ in range(12):
        # (the machines above were written beside the running control node: its next look at its files may still take a group away again)
        has = {w["name"]: sorted(w["reach"]) for w in call("GET", "/api/access", token=token())[1]["who"]}
        if has.get("crew") == opens_:
            time.sleep(6)
            has = {w["name"]: sorted(w["reach"]) for w in call("GET", "/api/access", token=token())[1]["who"]}
            if has.get("crew") == opens_:
                break
        said = call("POST", "/api/access", {"who": {"crew": {"reach": opens_}}, **({} if "crew" in has else {"new": "crew"})}, token())
        print("crew:", said[0], str(said[1])[:200])
        time.sleep(5)
    opens("crew")


def takes(*paths):
    """How long the control node takes for each of these, asked as a controller asks."""
    who = token()
    for p in paths:
        r = urllib.request.Request(B + p, headers={"Accept": "application/json", "Authorization": "Bearer " + who})
        at = time.time()
        try:
            with urllib.request.urlopen(r, context=X, timeout=120) as a:
                said = "%s, %d kB" % (a.status, len(a.read()) // 1000)
        except (urllib.error.URLError, OSError) as e:
            said = str(e)[:80]
        print("%6.1f s  %s  %s" % (time.time() - at, p, said))
    # a controller that joins by an invite, and goes again
    from kiwiserver import store
    code = re.search(r"join=([^&\" ]+)", json.dumps(call("POST", "/api/invite", {}, who)[1])).group(1)
    at = time.time()
    try:
        said = call("POST", "/api/join", {"code": code, "name": "probe", "key": store.keygen(True)[1], "client": "trial"})
    except OSError as e:
        said = str(e)[:80]
    print("%6.1f s  /api/join  %s" % (time.time() - at, said))
    print("jobs:", [(j.get("action"), j.get("state"), len(j.get("hosts") or [])) for j in call("GET", "/api/jobs", token=who)[1]["jobs"]][:6])
    call("DELETE", "/api/controllers/probe", token=who)


def opens(group):
    """What a group may open, as the control node has it: one line, sorted."""
    got = call("GET", "/api/access", token=token())[1]
    who = next(w for w in got["who"] if w["name"] == group)
    print(" ".join(sorted(who["reach"])), "| closed:", " ".join(sorted(who.get("block") or [])))


def keeper_script():
    """What an apply would put on pear: its script that reads a backup, and the password of lime's repository there, in /io."""
    import unittest.mock
    import jinja2
    import shlex
    from kiwiserver import backup, cli
    fleet, roles, ms = cli.load(unittest.mock.Mock(fleet="/fleet/fleet.yaml", porcelain=True))
    for h in fleet.hosts.values():
        cli.rolesmod.resolve_settings(roles[h.role], h, ms)
    runtime, repo, image, pw = backup.repository(fleet.hosts["pear"], fleet.hosts["lime"])
    env = jinja2.Environment(loader=jinja2.FileSystemLoader("/opt/kiwi-server/modules"))
    env.filters["shquote"] = lambda x: shlex.quote(str(x))
    script = env.get_template("backup-server/backup-open.sh.j2").render(data_path=repo.rsplit("/", 1)[0], runtime="podman", restic_image=image, container_prefix="kn")
    open("/io/backup-open.sh", "w").write(script)
    open("/io/repo.pw", "w").write(pw)
    print(repo, fleet.hosts["lime"].hostname, fleet.hosts["pear"].hostname)


def kiwi(*argv):
    r = subprocess.run([sys.executable, "-m", "kiwiserver", *argv], capture_output=True, text=True, stdin=subprocess.DEVNULL, cwd="/fleet")
    if r.returncode:
        sys.exit("%s: %s" % (argv[0], (r.stderr or r.stdout)[-600:]))


def places():
    """The control node on the VPN, and the group of the phones' one-time places, as the applies of both machines leave them: here no
    machine is ever applied, so the group's mark says that nobody has to take it any more."""
    kiwi("enroll", "/fleet/fleet.yaml", "papaya")
    json.dump({"made": 0}, open("/fleet/control/join-group.json", "w"))
    for _ in range(4):
        # (the control node runs beside this, and where it reads its files anew in this moment, the group is gone again: once in many runs)
        if "kiwi-join" not in open("/fleet/fleet.yaml").read():
            kiwi("access", "/fleet/fleet.yaml", "kiwi-join", "--new", "control.papaya", "--peers", "no", "--internet", "no", "--admin", "no")
            written(lambda fleet: None)
        time.sleep(5)
    sys.exit("kiwi-join" not in open("/fleet/fleet.yaml").read())


def backup():
    """The network backup as a controller saves it."""
    r = urllib.request.Request(B + "/backups/network.tar", headers={"Authorization": "Bearer " + token()})
    with urllib.request.urlopen(r, context=X, timeout=200) as a:
        open("/io/network.tar", "wb").write(a.read())


def offsite():
    """That network backup as its offsite storage gets it, encrypted once more for the recovery key: kiwi-server's own function."""
    from kiwiserver import backup as mod
    open("/io/offsite.age", "wb").write(mod.for_offsite("/fleet", open("/io/network.tar", "rb").read()))


def copy_login():
    """What a machine that keeps network backups gets of the control node: kiwi-server's own script and the line that lets a first machine in
    with the recovery key and the network password, for net.sh to run there."""
    from kiwiserver import copylogin, store
    line = copylogin.pair(store.copy_key_from(open("/io/recovery.key").read()), os.environ["PW"])[1]

    def there(_target, script, lines):
        open("/io/copy-login.sh", "w").write(script)
        open("/io/copy-login.lines", "wb").write(lines)
    copylogin.install(None, None, line, runner=there)


def applied(name):
    """The control page's machine applied with the page's name, as far as the names go: noted by kiwi-server's own function. Said is which
    former names it goes on serving, because a device may know no other."""
    from kiwiserver import config, fleetstate, names
    fleet = config.Fleet.load("/fleet/fleet.yaml")
    fleetstate.change("/fleet", lambda state: names.applied(state, fleet, name))
    print(*names.former(fleet, name))


def spare():
    """The spare's copy of the network, laid where kiwi-server puts it: its own functions, only SSH is left out."""
    from kiwiserver import charge, spare as mod
    work, at = "/dev/shm/w", "/fleet2/spare"
    os.makedirs(work, exist_ok=True)
    digest = mod.stage("/fleet", work)
    shutil.rmtree(at, ignore_errors=True)
    os.makedirs(at)
    shutil.copytree(work + "/out", at + "/" + digest)
    open(at + "/now", "w").write(digest + "\n")
    json.dump({"control": "papaya", "spare": "quince", "url": "https://control.papaya.home", "page": "https://control-spare.papaya.home",
               "digest": digest, "number": charge.read("/fleet")["number"], "at": int(time.time())}, open(at + "/about.json", "w"))
    print("the spare's copy:", mod.received("/fleet2")["wrong"] or "whole")


# pages of the control page that are no place: Kiwi has a screen of its own for each (KiwiApp.kt, openPlace; PageScreens.kt, machineOwn)
KIWIS_OWN = re.compile(r"/credential-reset|/hosts/[a-z0-9-]+(\?[^#]*)?#(rebuild|remove|move)|/hosts/[a-z0-9-]+/(move|media)(\?.*)?|/recover|/controllers/(recovery|move)"
                       r"|/machines/add|/backups/[a-z0-9-]+|/jobs/.+|/hosts/[a-z0-9-]+/settings(\?.*)?|/login")


# what a page leaves to each side to draw and Kiwi knows (PlaceSlots.kt has the same, a test holds them together)
KIWI_SLOTS = set("picture details logins next-step sshca-sign use-code next notices said hoster documents extras ordered sentence switch progress".split())


def slots_of(x):
    if isinstance(x, dict):
        return ([str(x.get("name"))] if x.get("kind") == "slot" else []) + [s for v in x.values() for s in slots_of(v)]
    return [s for v in x for s in slots_of(v)] if isinstance(x, list) else []


def ways():
    """Every button that leads on from the control page's places, followed: each has to be a place, a file or Kiwi's own screen."""
    who = token()
    todo = [(a["to"], "the menu") for a in call("GET", "/api/areas", token=who)[1]["nav"]]
    seen, lost = set(), []
    many = {}
    while todo and len(seen) < 1000:
        to, where = todo.pop(0)
        path = to.partition("#")[0]
        if KIWIS_OWN.fullmatch(to):
            continue
        if to.partition("#")[2] in ("rebuild", "remove"):
            lost.append((to, where))
        # a few of each kind: a day of the audit log, a filter or an entry of a list leads on as the next one does
        # (the audit log's address names every entry opened so far: its keys count once)
        kind = re.sub(r"[0-9][0-9a-f-]*", "0", path.partition("?")[0]) + "?" + "&".join(sorted({q.partition("=")[0] for q in path.partition("?")[2].split("&")}))
        many[kind] = many.get(kind, 0) + (path not in seen)
        if path in seen or many[kind] > 4:
            continue
        seen.add(path)
        r = urllib.request.Request(B + path, headers={"Accept": "application/json", "Authorization": "Bearer " + who})
        try:
            with urllib.request.urlopen(r, context=X, timeout=60) as a:
                said = json.loads(a.read()) if "json" in a.headers.get("Content-Type", "") else {}
        except urllib.error.HTTPError as e:
            if e.code == 406:
                lost.append((to, where))
            continue
        lost += [("the slot " + s, path) for s in slots_of(said) if s not in KIWI_SLOTS]
        for do, act in ((said.get("acts") if isinstance(said, dict) else None) or {}).items():
            on = (act or {}).get("href") or ""
            # (what + adds is Kiwi's own: PageScreens.kt, PAGE_ROUTES)
            if on.startswith("/") and act.get("type") == "page" and not do.startswith("add:"):
                todo.append((on, "%s, %s" % (path, do)))
    print("%d pages of %d kinds, %d buttons to nowhere%s" % (len(seen), len(many), len(lost), ", more not followed" if todo else ""))
    for to, where in lost:
        print("nowhere:", to, "from", where)
    sys.exit(bool(lost or todo) or len(seen) < 12)


if __name__ == "__main__":
    what, more = sys.argv[1], sys.argv[2:]
    if what == "ask":
        status, said = call(more[0], more[1], json.loads(more[2]) if len(more) > 2 else None, token())
        print(status, json.dumps(said, indent=1))
    else:
        {"setup": setup, "login": login, "front": front, "rename": rename, "reset": reset, "recover": recover, "second": second, "keeper": keeper, "travels": travels, "signs_in": signs_in, "rows_of": rows_of, "last_job": last_job, "stores": stores, "empty_disk": empty_disk, "waits_disk": waits_disk, "sent_as": sent_as, "away_of": away_of, "company": company, "takes": takes, "opens": opens, "keeper_script": keeper_script, "master_at": master_at, "places": places, "spare": spare, "rotate": rotate, "wireguard": wireguard, "ways": ways, "backup": backup, "offsite": offsite, "copy_login": copy_login, "applied": applied, "all_admins": all_admins}[what](*more)
