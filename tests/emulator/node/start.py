"""The control node as it is released. Only a device's WireGuard config comes from /io instead of from the masters over SSH:
the masters here are two containers (net.sh)."""
import json, runpy, sys
from kiwiserver import control

C = next(v for v in vars(control).values() if isinstance(v, type) and "device_info" in vars(v))


def config(self, name):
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


def coming(self, config):
    """The masters whose key is being rotated, as net.sh wrote them (new_key): the real one reads them from the network file."""
    try:
        return [e for e in json.load(open("/io/next.json")) if e["old"] in config or e["new"] in config]
    except OSError:
        return []

C.device_config, C.add_device, C.set_device_split, C.device_vpn_next = config, add, split, coming
sys.argv = ["kiwiserver"] + sys.argv[1:]
runpy.run_module("kiwiserver", run_name="__main__")
