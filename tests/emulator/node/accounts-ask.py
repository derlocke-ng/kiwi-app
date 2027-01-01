"""accounts-ask.py KIWI…: kiwi-server's command as it is, but a reset link (accounts FLEET link NAME) is made by the script (reset there) of the accounts app
beside this trial's control node, asked through /io/idm/q as node/start.py asks it."""
import os, secrets, sys, time

argv = sys.argv[1:]
at = argv.index("accounts") if "accounts" in argv else -1
if at < 0 or argv[at + 2:at + 3] != ["link"]:
    os.execvp(argv[0], argv)
ask = "/io/idm/q/" + secrets.token_hex(6)
open(ask + ".new", "w").write(" ".join(["reset"] + [a for a in argv[at + 3:] if not a.startswith("--")]) + "\n")
os.rename(ask + ".new", ask + ".ask")
for _ in range(600):
    if os.path.exists(ask + ".out"):
        print(open(ask + ".out").read())
        sys.exit()
    time.sleep(0.1)
sys.exit("the accounts did not answer")
