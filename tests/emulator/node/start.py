"""The control node as it is released. Only a device's WireGuard config comes from /io instead of from the masters over SSH:
the masters here are two containers (net.sh)."""
import json, runpy, sys
from kiwiserver import control

C = next(v for v in vars(control).values() if isinstance(v, type) and "device_info" in vars(v))


def config(self, name):
    if self.locked():       # as the real one: a closed store knows no device
        return None
    try:
        at = json.load(open("/io/device.json"))
        return open("/io/split.conf" if at["split"] else "/io/full.conf").read() if name == at["name"] else None
    except OSError:
        return None


def add(self, name, group="", user="admin", split=False, public_key="", **more):
    open("/io/phone.pub", "w").write(public_key)
    json.dump({"name": name, "split": bool(split)}, open("/io/device.json", "w"))
    return config(self, name)


def split(self, name, split, user="admin", **more):
    json.dump({"name": name, "split": bool(split)}, open("/io/device.json", "w"))
    return config(self, name)


# /io/stretch there (store.sh --stretch): half a second between the store's link going and the network data's links going, so that
# whoever writes just then is met often, not once in hundreds of rounds
import os, time
from kiwiserver import store
lock = store.Store.lock


def slow_lock(self, *a, **k):
    done = lock(self, *a, **k)
    if os.path.exists("/io/stretch"):
        time.sleep(0.5)
    return done


store.Store.lock = slow_lock
# a control node on an encrypted disk opens its store by itself after a restart: whether the PC under this trial has one must not decide
# what the phone is shown (GitHub's have none), so here nothing opens the store but a person
# a credential reset waits 24 hours: /io/ahead says how many seconds its clock is ahead, and nothing else's
try:
    from kiwiserver import waitperiod
    begin = waitperiod.WaitPeriod.__init__

    def ahead():
        try:
            return time.monotonic() + float(open("/io/ahead").read())
        except (OSError, ValueError):
            return time.monotonic()

    def begins(self, path, clock=None, **k):
        begin(self, path, clock=ahead, **k)

    waitperiod.WaitPeriod.__init__ = begins
except ImportError:         # (a kiwi-server from before it)
    pass
# a machine that waits at boot (/io/boot.json: net.sh, boot_system), in the unlock kit beside the real ones: this made-up network has none installed
try:
    from kiwiserver import unlock
    real_kit = unlock.kit

    def kit(fleet, controller):
        got = real_kit(fleet, controller)
        try:
            extra = json.load(open("/io/boot.json"))
        except OSError:
            return got
        got["machines"] = [m for m in got["machines"] if m["name"] != extra["name"]] + [extra]
        got["sum"] = "%08x%s" % (__import__("zlib").crc32(json.dumps(extra, sort_keys=True).encode()), got["sum"][8:])
        return got

    unlock.kit = kit
except (ImportError, AttributeError):
    pass
if hasattr(C, "_disk_encrypted"):
    C._disk_encrypted = lambda self, *a, **k: False
# (/io/backups there: two machines are in use, as far as the page goes, that nobody installed: lime, whose files were backed up, is gone for
# good, and pear keeps its backups; net.sh, keeps_files)
if os.path.exists("/io/backups"):
    real_info = C.fleet_info

    def fleet_info(self, *a, **k):
        got = real_info(self, *a, **k)
        for h in (got or {}).get("hosts") or []:
            if h["name"] in ("lime", "pear"):
                h["phase"] = "applied"
        return got

    C.fleet_info = fleet_info
# (/io/waits there: cobbler and fig, whose disk waits for a person, are in use as far as the page goes, and pear reports that its disk is encrypted; net.py, waits_disk)
if os.path.exists("/io/waits"):
    waits_info = C.fleet_info

    def waiting_info(self, *a, **k):
        said = os.path.join(self.reports_dir, "pear.txt")
        if not os.path.exists(said):
            os.makedirs(self.reports_dir, exist_ok=True)
            open(said, "w").write("luks=2\nswap=ok\n")
        got = waits_info(self, *a, **k)
        for h in (got or {}).get("hosts") or []:
            if h["name"] in ("cobbler", "fig"):
                h["phase"] = "applied"
        return got

    C.fleet_info = waiting_info
# (/io/many there: the 60 machines of net.py's company are in use as far as the page goes, and none of them answers)
if os.path.exists("/io/many"):
    company_info = C.fleet_info

    def many_info(self, *a, **k):
        got = company_info(self, *a, **k)
        for h in (got or {}).get("hosts") or []:
            if h["name"][0] == "m" and h["name"][1:].isdigit():
                h["phase"] = "applied"
        return got

    C.fleet_info = many_info
# (/io/idm/client.json there: real accounts, Kanidm in a container beside this one (net.sh, real_accounts). A released control node asks them over SSH on the
# machine they run on; here the script of the app is asked through /io/idm/q. /io/idm/later: how many seconds later than now a login's second factor is looked at)
if os.path.exists("/io/idm/client.json"):
    import secrets, threading
    from kiwiserver import joinlogin, util

    asks = C._accounts

    def asked(self, argv, words, told, user):
        if words[:1] == ["link"]:       # (whom it tells of a reset link is the control node's own; its command is given to the script by node/accounts-ask.py)
            return asks(self, argv, words, told, user)
        if words[:1] in (["invites"], ["requests"]):        # (the sign-up page's, which does not run here)
            return []
        at = "/io/idm/q/" + secrets.token_hex(6)
        open(at + ".new", "w").write(" ".join(a for a in map(str, argv) if a != "--later") + "\n")
        os.rename(at + ".new", at + ".ask")
        for _ in range(600):
            if os.path.exists(at + ".out"):
                said = open(at + ".out").read()
                with open("/io/idm/looked", "a") as f:
                    f.write("asked %s: %s\n" % (" ".join(map(str, argv)), said.strip()[-300:]))
                if told:
                    self.accounts_anew()
                try:
                    return json.loads(said.strip().splitlines()[-1] if said.strip() else "")
                except ValueError:
                    break
            time.sleep(0.1)
        raise util.KiwiError("the accounts did not answer")

    C._accounts = asked
    C.has_accounts = C.accounts_answer = lambda self, *a, **k: True
    C.accounts_wait = lambda self, *a, **k: ""      # (the machine they run on is never installed here, and they answer all the same)
    C.admin_client = lambda self: None if self.locked() else json.load(open("/io/idm/client.json"))
    C.play_ca = lambda self: "/fleet/secrets/ca/kiwiCA.pem"
    real = joinlogin.JoinLogins.factor

    def looked(self, person):       # (what it was told and what it says, for who reads a run that went wrong)
        got = real(self, person)
        with open("/io/idm/looked", "a") as f:
            f.write("%s enough %s known %s now %d new %s\n" % (person, got[0], self.known_factors(), self.c.clock(), {k: int(self.ticks() - v[1]) for k, v in self._factors_new.items()}))
        return got

    # (in this look alone: what else runs in that moment keeps the time it has)
    ahead_here = threading.local()

    def factor(self, person):
        try:
            ahead_here.by = float(open("/io/idm/later").read())
        except (OSError, ValueError):
            pass
        try:
            return looked(self, person)
        finally:
            ahead_here.by = 0

    joinlogin.JoinLogins.factor = factor
    # its store has no network password any more: the recovery key opens it, as soon as it runs
    begun = C.__init__

    def begins_open(self, *a, **k):
        begun(self, *a, **k)
        self.kiwi = ["python3", "/io/accounts-ask.py"] + list(self.kiwi)
        clock, ticks = self.clock, self.join_logins.ticks
        self.clock = lambda: clock() + getattr(ahead_here, "by", 0)
        self.join_logins.ticks = lambda: ticks() + getattr(ahead_here, "by", 0)

        # (and its hourly look at who logs in how is due at once: a trial is shorter than an hour)
        def opens():
            self.open_with_recovery(open("/io/recovery.key").read().strip())
            time.sleep(2)
            self.join_logins._factors_looked = -1e9
            self.roles_tick(now=True)
        threading.Timer(3, opens).start()

    C.__init__ = begins_open
# (/io/masters there: the master is one the control node logs in to, and the devices are its own, as released: trial.sh, "add")
if not os.path.exists("/io/masters"):
    C.device_config, C.add_device, C.set_device_split = config, add, split
sys.argv = ["kiwiserver"] + sys.argv[1:]
runpy.run_module("kiwiserver", run_name="__main__")
