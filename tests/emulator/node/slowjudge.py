"""The judgement's last step (cli.since_apply) half a second later, between its last look at the network and writing it: milliseconds otherwise.
Each one that comes to write with the store closed is counted in /tmp/late: without any, a clean run proves nothing."""
p = "/opt/kiwi-server/lib/kiwiserver/cli.py"
s = open(p).read()
a = "        if state and kept:\n            try:\n"
assert s.count(a) == 1, "since_apply looks different in this version: the stretch does not fit, look at it before trusting a clean run"
open(p, "w").write(s.replace(a, "        if state and kept:\n            time.sleep(0.5)\n            if not os.path.isdir(r.out_dir):\n                open(\"/tmp/late\", \"a\").write(\"late\\n\")\n            try:\n"))
