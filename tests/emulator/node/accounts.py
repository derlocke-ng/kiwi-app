"""accounts.py PERSON [DEVICE]: the network's admins have accounts from now on, and the phone that restored it is PERSON's, an admin. Run while the control
node is stopped. What only an accounts app can say (it answers, somebody logged in with it) is said here in its place; the change itself is
kiwi-server's own, so the store's keys and what is handed to the phone to open it are the real ones. The app stands in a machine's settings
only, as after a restore whose accounts are not back: nothing answers for it."""
import os, sys
sys.path.insert(0, "/opt/kiwi-server/lib")
import yaml
from kiwiserver import control, store

person = sys.argv[1]
c = control.Control("/fleet/fleet.yaml")
if not c.login(os.environ["PW"]):
    sys.exit("the network password did not open the store")
fleet = yaml.safe_load(open("/fleet/fleet.yaml"))
host = fleet["hosts"]["papaya"]
host[host["role"]].setdefault("accounts", {})
text = yaml.safe_dump(fleet, sort_keys=False).encode()
open("/fleet/fleet.yaml", "wb").write(text)
open("/fleet/fleet.yaml.age", "wb").write(store.encrypt_bytes("/fleet/secrets.recipients", text))
c.accounts_answer = c.has_accounts = lambda: True
c.accounts_been = lambda: {person}
c._roles_put({person: ["admins"]})
phones = sys.argv[2:] or [n for n, _key in c.controllers() if n not in ("laptop-2", "control", "recovery", "emergency")]
if len(phones) != 1:
    sys.exit("which of these is the phone: %s" % phones)
c.set_person(phones[0], person)
if not c.try_recovery(open("/io/recovery.key").read().strip()):
    sys.exit("the recovery key is not this network's")
c.switch_to_accounts()
print(c.network_mode(), sorted(c._open_devices(c._whose())))
