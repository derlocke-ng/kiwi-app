"""idm.py files PODMAN FOLDER | client | person NAME | code NAME: the network's real accounts beside the throwaway control node (net.sh, real_accounts): Kanidm as the app
`accounts` of this kiwi-server runs it, and the script that kiwi-server asks it with. NAME has a password and a one-time code, which nothing requires."""
import base64, hashlib, hmac, json, os, shutil, ssl, struct, sys, time, urllib.request
import yaml

D, CA = "/io/idm/", "/fleet/secrets/ca/kiwiCA.pem"
what, who = sys.argv[1], (sys.argv[2:] + [""])[0]


def code(secret):
    """(SHA-256: what Kanidm makes)"""
    h = hmac.new(base64.b64decode(secret), struct.pack(">Q", int(time.time()) // 30), hashlib.sha256).digest()
    o = h[-1] & 15
    return str((struct.unpack(">I", h[o:o + 4])[0] & 0x7fffffff) % 10 ** 6).zfill(6)


if what == "files":
    import jinja2
    from kiwiserver import certs
    os.makedirs(D + "data", exist_ok=True)
    certs._ensure_names_cert("/fleet/secrets/ca", "idm", ["id.papaya.home"], 90, 3650, None, False)
    for name in ("fullchain.pem", "privkey.pem"):
        shutil.copy("/fleet/secrets/ca/hosts/idm/" + name, D + "data/" + name)
        os.chmod(D + "data/" + name, 0o644 if name == "fullchain.pem" else 0o600)
    open(D + "data/server.toml", "w").write('bindaddress = "0.0.0.0:443"\ndb_path = "/data/kanidm.db"\ntls_chain = "/data/fullchain.pem"\n'
                                            'tls_key = "/data/privkey.pem"\ndomain = "id.papaya.home"\norigin = "https://id.papaya.home"\n')
    images = {v["key"]: v.get("default") for v in yaml.safe_load(open("/opt/kiwi-server/modules/accounts/module.yaml"))["settings"]}
    text = jinja2.Environment().from_string(open("/opt/kiwi-server/modules/accounts/accounts.sh.j2").read()).render(
        internal=True, hostname="papaya.home", runtime=who, docker_dir=sys.argv[3], container_prefix="kiwi", part="kanidm", container_ip=os.environ["IDM"],
        id_host="id.papaya.home", tools_image=images["tools_image"], second_factor=False, password_min_length=10, ldap=False, self_rename=False, brand="Kiwi", signup=False)
    open(D + "accounts.sh", "w").write(text.replace(":8443", ":443"))
    print(images["image"])
elif what == "client":
    got = json.loads(open(D + "oauth").read().strip().splitlines()[-1])
    json.dump({"client": got["client"], "secret": got["secret"], "issuer": "https://id.papaya.home/oauth2/openid/" + got["client"]}, open(D + "client.json", "w"))
elif what == "person":
    def api(path, body):
        q = urllib.request.Request("https://id.papaya.home/v1/credential/" + path, json.dumps(body).encode(), {"Content-Type": "application/json"})
        return json.load(urllib.request.urlopen(q, context=ssl.create_default_context(cafile=CA), timeout=30))
    link = open(D + who + ".made").read()
    session = api("_exchange_intent", link.split("token=")[1].split('"')[0].split()[0])[0]
    pw = base64.b32encode(os.urandom(15)).decode().lower()
    api("_update", [{"password": pw}, session])
    made = next(iter(api("_update", ["totpgenerate", session])["mfaregstate"].values()))
    secret = base64.b64encode(bytes(made["secret"])).decode()
    api("_update", [{"totpverify": [int(code(secret)), "phone"]}, session])
    api("_commit", session)
    json.dump({"pw": pw, "totp": secret}, open(D + who + ".json", "w"))
elif what == "code":
    print(code(json.load(open(D + who + ".json"))["totp"]))
