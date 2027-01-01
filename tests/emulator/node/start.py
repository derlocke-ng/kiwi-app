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
# (/io/masters there: the master is one the control node logs in to, and the devices are its own, as released: trial.sh, "add")
if not os.path.exists("/io/masters"):
    C.device_config, C.add_device, C.set_device_split = config, add, split
sys.argv = ["kiwiserver"] + sys.argv[1:]
runpy.run_module("kiwiserver", run_name="__main__")
