#!/bin/bash
# The throwaway network Kiwi is tried on: a released control node, two WireGuard masters that take the phone at one
# address, a machine behind both, and the spare control node. Sourced by trial.sh; everything lives in $W.
P=${P:-docker}; W=${W:-/tmp/kiwi-trial}; OLD=${OLD:-2.416.0}; NEW=${NEW:-2.460.0}
IMAGE=${IMAGE:-ghcr.io/derlocke-ng/kiwi-server-control}
N=10.89.1.2; SPARE=10.89.1.3; DNS=10.89.1.4; A=10.89.1.11; B=10.89.1.12; FAR=10.89.1.13; MANGO=10.89.1.14; STORE=10.89.1.15; PEAR=10.89.1.16; IDM=10.89.1.17; LIME=10.89.1.18
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

net() { $P exec -e PW="$PW" kiwi-node python3 /io/net.py "$@"; }
wait_page() { for _ in $(seq 60); do $P exec "$1" python3 -c "import ssl,urllib.request as u;u.urlopen('$2/healthz',context=ssl._create_unverified_context(),timeout=3)" 2>/dev/null && return; sleep 1; done; echo "$1 does not answer"; $P logs "$1" | tail -20; return 1; }

# node VERSION [first]: the control node of that version, started (again) at the same address
node() {
  # (on a busy machine the one before is not gone at the first word: its name was still taken, once in many runs)
  local _; for _ in 1 2 3 4 5; do $P rm -f kiwi-node >/dev/null 2>&1; $P container inspect kiwi-node >/dev/null 2>&1 || break; sleep 2; done
  local more=(-e KIWI_CONTROL_HOST=papaya); [ "$2" = first ] && more=(-e KIWI_STARTER=1)
  # (the storage over WebDAV has a certificate of a CA everybody knows: here one that this machine alone knows)
  [ -f "$W/io/tls-dav/ca.pem" ] && more+=(--add-host dav.trial:$STORE -e SSL_CERT_FILE=/io/tls-dav/ca.pem)
  [ -d "$W/io/idm" ] && more+=(--add-host id.papaya.home:$IDM -e IDM=$IDM)
  $P run -d --name kiwi-node --network kiwi-trial --ip $N --security-opt label=disable "${more[@]}" -v "$W/fleet:/fleet" -v "$W/fleet2:/fleet2" -v "$W/io:/io" \
    --entrypoint python3 $IMAGE:$1 /io/start.py serve /fleet/fleet.yaml --listen 0.0.0.0:8740 --https 0.0.0.0:8743 --wait >/dev/null
  wait_page kiwi-node https://127.0.0.1:8743 || return 1
  [ "$2" = first ] || $P exec -d kiwi-node python3 /io/front.py 8743 >/dev/null
}

# the network made by its first run on the older version, its store open
first() {
  mkdir -p "$W"/{fleet,fleet2,io}; cp "$HERE"/node/* "$W/io/"
  $P network create --subnet 10.89.1.0/24 kiwi-trial >/dev/null
  node $OLD first || return 1
  net setup "$(setup_code)" && net front && node $OLD && net login
}

# two masters, each at its own address and both at the one that answers names (10.162.254.53), and a machine behind both
masters() {
  local caps=(--network kiwi-trial --cap-add NET_ADMIN --cap-add NET_RAW)
  $P run -d --name kiwi-far --ip $FAR "${caps[@]}" kiwi-trial-master sleep 36000 >/dev/null
  $P exec kiwi-far ip addr add 10.162.0.9/32 dev lo
  local i=0 m ip
  for m in a b; do i=$((i + 1)); [ $m = a ] && ip=$A || ip=$B
    $P run -d --name kiwi-$m --ip $ip "${caps[@]}" --sysctl net.ipv4.ip_forward=1 kiwi-trial-master sleep 36000 >/dev/null
    $P exec kiwi-$m sh -c "wg genkey > /key; wg pubkey < /key" > "$W/io/$m.pub"
    $P exec kiwi-$m sh -c "ip link add wg0 type wireguard && wg set wg0 listen-port 51820 private-key /key && ip addr add 10.162.0.$i/16 dev wg0 &&
      ip addr add 10.162.254.53/32 dev wg0 && ip link set wg0 up && ip route add 10.162.0.9/32 via $FAR && iptables -t nat -A POSTROUTING -o eth0 ! -d 10.162.0.9 -j MASQUERADE &&
      dnsmasq --no-hosts --no-resolv --log-queries --log-facility=/dns --address=/#/10.162.0.$i --address=/control.papaya.home/$N --address=/control-spare.papaya.home/$SPARE \
        --server=/masters.trial/$DNS --listen-address=10.162.0.$i,10.162.254.53 --bind-interfaces" || return 1
    # a machine answers through the master it was asked through
    $P exec kiwi-far sh -c "iptables -t mangle -A PREROUTING -d 10.162.0.9 -m mac --mac-source $($P exec kiwi-$m cat /sys/class/net/eth0/address) -j CONNMARK --set-mark $i;
      ip rule add fwmark $i table 10$i; ip route add default via $ip table 10$i"
  done
  $P exec kiwi-far iptables -t mangle -A OUTPUT -j CONNMARK --restore-mark
  config "10.162.0.0/16, 0.0.0.0/0, ::/0" > "$W/io/full.conf"; config 10.162.0.0/16 > "$W/io/split.conf"
}
config() {
  printf '[Interface]\nPrivateKey = \nAddress = 10.162.3.4/16\nDNS = 10.162.0.1, 10.163.0.2\nMTU = 1280\n\n'
  printf '[Peer]\nPublicKey = %s\nAllowedIPs = %s\nEndpoint = %s:51820\nPersistentKeepalive = 25\n\n' "$(cat "$W/io/a.pub")" "$1" a.masters.trial "$(cat "$W/io/b.pub")" 10.163.0.0/16 $B
}
# the first master as the control node knows it: the key it has in the network's data, and a login for a rotation of that key
real_master() {
  local dir=/home/user/docker/km-vpn-server
  $P exec kiwi-node cat /fleet/secrets/wg-easy/cobbler.json | $P exec -i kiwi-a sh -c "cat > $dir/wg0.json; chown core $dir/wg0.json; jq -r .server.privateKey $dir/wg0.json > /key; wg set wg0 private-key /key"
  $P exec kiwi-a sh -c "wg pubkey < /key" > "$W/io/a.pub"
  $P exec kiwi-node cat /fleet/secrets/admin_ed25519.pub | $P exec -i kiwi-a sh -c "cat > /home/core/.ssh/authorized_keys; chown core /home/core/.ssh/authorized_keys; chmod 600 /home/core/.ssh/authorized_keys; /usr/sbin/sshd"
  # what a master's own run.sh does: the file the control node writes is loaded within seconds (here its key alone, as the
  # phone is no device of the network's data)
  $P exec -d kiwi-a sh -c "while sleep 2; do k=\$(sed -n 's/^PrivateKey = //p' $dir/wg0.conf 2>/dev/null); [ -n \"\$k\" ] && [ \"\$(echo \"\$k\" | wg pubkey)\" != \"\$(wg show wg0 public-key)\" ] && echo \"\$k\" > /k && wg set wg0 private-key /k; done"
  config "10.162.0.0/16, 0.0.0.0/0, ::/0" > "$W/io/full.conf"; config 10.162.0.0/16 > "$W/io/split.conf"
}
# and its VPN server loads the whole file, devices and all, and says so (what a master's own run.sh does): what is added on the phone gets in
loads_devices() {
  $P exec -d kiwi-a sh -c "f=/home/user/docker/km-vpn-server/wg0.conf; while sleep 1; do [ -s \$f ] || continue; s=\$(sha256sum < \$f | cut -c1-64); [ \"\$s\" = \"\$(cat /run/kiwi-wg0.loaded 2>/dev/null)\" ] && continue
    grep -vE '^(Address|PostUp|PostDown|DNS|MTU) ' \$f > /strip && wg syncconf wg0 /strip && echo \$s > /run/kiwi-wg0.loaded; done"
}
# the control node at its place on the VPN, as the names of a real network give it there: a one-time place reaches only what is on the VPN
page_on_vpn() {
  local at; at=$($P exec kiwi-node python3 -c 'import json; print(next(c["address"] for c in json.load(open("/fleet/secrets/wg-easy/cobbler.json"))["clients"].values() if c["name"].split(".")[0] == "papaya"))') && [ -n "$at" ] &&
  $P exec kiwi-a sh -c "iptables -t nat -A PREROUTING -i wg0 -d $at -j DNAT --to-destination $N && pkill dnsmasq; sleep 1; dnsmasq --no-hosts --no-resolv --log-queries --log-facility=/dns --address=/#/10.162.0.1 \
    --address=/control.papaya.home/$at --address=/status.papaya.home/$at --listen-address=10.162.0.1,10.162.254.53 --bind-interfaces"
}
# somebody else's phone with the config that was made for it: its place in the network's data, used from a container
other_phone() {
  $P run -d --name kiwi-anna --network kiwi-trial --cap-add NET_ADMIN --cap-add NET_RAW kiwi-trial-master sleep 36000 >/dev/null &&
  $P exec kiwi-node cat "/fleet/secrets/devices/$1.conf" | $P exec -i kiwi-anna sh -c "umask 077; cat > /c; grep -vE '^(Address|DNS|MTU) ' /c > /strip; ip link add wg0 type wireguard && wg setconf wg0 /strip &&
    ip addr add \$(sed -n 's/^Address = \([0-9.]*\).*/\1/p' /c)/32 dev wg0 && ip link set wg0 up && ip route add 10.162.0.1/32 dev wg0 && ping -c 3 -W 2 10.162.0.1 >/dev/null"
}
# whether the first master lets this device in now, by the network's own list of its peers
on_master() { $P exec kiwi-node python3 -c 'import json,sys
print(next((c["publicKey"] for c in json.load(open("/fleet/secrets/wg-easy/cobbler.json"))["clients"].values() if c["name"] == sys.argv[1]), "none"))' "$1" | { read -r k; $P exec kiwi-a wg show wg0 peers | grep -qxF "$k"; }; }
# whether the first master has the new key now, and the devices' configs as the control node would write them from then on
has_new() { local n; n=$($P exec kiwi-node python3 -c 'import json;print(json.load(open("/fleet/secrets/rotation.json"))["wireguard"]["cobbler"]["new"])'); [ "$($P exec kiwi-a wg show wg0 public-key)" = "$n" ]; }
new_configs() { $P exec kiwi-a wg show wg0 public-key > "$W/io/a.pub"; config "10.162.0.0/16, 0.0.0.0/0, ::/0" > "$W/io/full.conf"; config 10.162.0.0/16 > "$W/io/split.conf"; }
# (the control node's container is made anew with each version: it is told anew where the master is)
# and its SSH host key is the one on record: this master was never installed by it
master_named() {
  $P exec kiwi-node sh -c "grep -q cobbler.papaya.home /etc/hosts || echo '$A cobbler.papaya.home cobbler' >> /etc/hosts
    k=/fleet/secrets/known_hosts; [ ! -f \$k ] || ssh-keygen -R cobbler.papaya.home -f \$k >/dev/null 2>&1; ssh-keyscan cobbler.papaya.home 2>/dev/null >> \$k; chmod 600 \$k"
}
# both masters take the key the phone made
let_in() { for m in a b; do $P exec kiwi-$m wg set wg0 peer "$(cat "$W/io/phone.pub")" allowed-ips 10.162.3.4/32; done; }

# names before the VPN is up: the LAN's name server (--no-hosts: a container has the names its host knows, and one of them hid the trial's own); the first master by its name (a master at home), at [ADDRESS]
lan_names() { $P build -q -t kiwi-trial-master -f "$HERE/Containerfile" "$HERE" >/dev/null && $P run -d --name kiwi-dns --network kiwi-trial --ip $DNS kiwi-trial-master dnsmasq -k --no-hosts --no-resolv $(printf -- "--address=/%s/$N " ${PAGES:-control.papaya.home}) --address=/control-spare.papaya.home/$SPARE --address=/status.papaya.home/$N --address=/mango.home/$MANGO --address=/id.papaya.home/$IDM --address=/a.masters.trial/${1:-$A} --server=1.1.1.1 >/dev/null; }
# said into the report where there is one, so that it is not taken for Kiwi's fault
harness() { if declare -F say >/dev/null; then say "HARNESS $1"; else echo "HARNESS $1"; fi; }
# renamed "NAMES THE NETWORK KNOWS" NAME...: the control page is called the first NAME from now on, its certificate has all of them; what the LAN's DNS
# still leads to it is said apart, as a former name ends in the DNS and in the certificate at its own time
renamed_to() {
  local known=$1; shift
  # LATER=1: the store stays closed, as after any restart
  # (the control node still runs and may write into the CA's folder in that moment: asked again, and a rename that stays out is the trial's fault)
  local t; for t in 1 2 3; do net rename "$@" && break; [ $t = 3 ] && { harness "the page was not renamed"; return 1; }; sleep 4; done
  node $NEW && { [ -n "$LATER" ] || net login >/dev/null; } && { $P rm -f kiwi-dns >/dev/null 2>&1; PAGES="$known" lan_names; } || { harness "the page was not renamed"; return 1; }
  sleep 2; [ -n "$LATER" ] || named "$1"
}
# until the control node says its page's address to anybody: it knows it only with its store open and its machines read, some seconds after a start
named() {
  local i; for i in $(seq 60); do $P exec kiwi-node python3 -c "import json,ssl,sys,urllib.request as u
sys.exit(json.loads(u.urlopen('https://127.0.0.1:8743/api/charge',context=ssl._create_unverified_context(),timeout=5).read()).get('url') != 'https://$1')" 2>/dev/null && return 0; sleep 1; done
  harness "the control node does not say that its page is $1"; return 1
}

# lime's files lie in two backups on pear, as kiwi-server's backup app makes them: real restic, read by kiwi-server's own script over SSH. lime itself does not exist
pear() { $P exec kiwi-pear "$@"; }
keeps_files() {
  net keeper && : > "$W/io/backups" && node $NEW && net login >/dev/null || return 1
  local repo lime pear; read -r repo lime pear < <(net keeper_script) && [ -n "$pear" ] || { harness "pear's script was not made"; return 1; }
  $P run -d --name kiwi-pear --network kiwi-trial --ip $PEAR --security-opt label=disable -v "$W/io:/io" kiwi-trial-master sleep 36000 >/dev/null
  $P exec -i kiwi-pear bash -e -s "$repo" "$lime" > "$W/pear.log" 2>&1 <<'PEAR' || { harness "pear keeps no backups: $(tail -2 "$W/pear.log" | tr '\n' ' ')"; return 1; }
install -m 755 /io/restic.sh /usr/bin/podman; mkdir -p /srv/docker/kiwi "$1" /run; install -m 700 /io/backup-open.sh /srv/docker/kiwi/backup-open.sh
n=/source/mnt/nextcloud; p=$n/anna/files/Photos; mkdir -p "$p/Scans" $n/anna/files_trashbin/files $n/anna/files_versions $n/ben/files $n/appdata_oc1x
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do head -c $((700000 + i)) /dev/urandom > "$p/IMG_$((2000 + i)).jpg"; touch -d "2026-06-$((i + 10)) 12:00" "$p/IMG_$((2000 + i)).jpg"; done
head -c 1234567 /dev/urandom > "$p/Grüße aus Öland.jpg"; head -c 64000 /dev/urandom > "$p/Scans/scan 1.pdf"; echo two > "$p/Scans/scan 2.pdf"
head -c 600000000 /dev/urandom > "$p/Film.mp4"; echo note > $n/anna/files/Notes.md; echo old > $n/anna/files_trashbin/files/old.txt.d1766
r() { restic -r "$1" --no-cache "${@:2}" < /io/repo.pw; }
printf '%s\n%s\n' "$(cat /io/repo.pw)" "$(cat /io/repo.pw)" | restic -r "$1" --no-cache init
for night in "2026-12-25 02:14:00" "2026-12-26 02:14:00"; do r "$1" backup --host "$2" --time "$night" --tag cloud,bulk /source/mnt/nextcloud; rm -f "$p/IMG_2012.jpg"; done
PEAR
  $P exec kiwi-node cat /fleet/secrets/admin_ed25519.pub | $P exec -i kiwi-pear sh -c "cat > /home/core/.ssh/authorized_keys; chown core /home/core/.ssh/authorized_keys; chmod 600 /home/core/.ssh/authorized_keys; /usr/sbin/sshd"
  $P exec kiwi-node sh -c "echo '$PEAR $pear pear' >> /etc/hosts; k=/fleet/secrets/known_hosts; ssh-keyscan $pear 2>/dev/null >> \$k; chmod 600 \$k"
}

# another network, linked with this one: its own CA, one service, and what this network's registry says of it
mango() {
  local d="$W/io/tls-mango"; mkdir -p "$d"
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 30 -subj "/CN=Mango CA" -addext keyUsage=critical,keyCertSign,cRLSign -keyout "$d/ca.key" -out "$d/ca.pem" 2>/dev/null
  openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -subj "/CN=photos.mango.home" -keyout "$d/privkey.pem" -out "$d/r.csr" 2>/dev/null
  printf 'subjectAltName=DNS:photos.mango.home' > "$d/ext"
  openssl x509 -req -in "$d/r.csr" -CA "$d/ca.pem" -CAkey "$d/ca.key" -CAcreateserial -days 30 -extfile "$d/ext" -out "$d/leaf.pem" 2>/dev/null
  cat "$d/leaf.pem" "$d/ca.pem" > "$d/fullchain.pem"
  $P run -d --name kiwi-mango --network kiwi-trial --ip $MANGO --security-opt label=disable -v "$W/io:/io" --entrypoint python3 $IMAGE:$NEW /io/page.py /io/tls-mango "Photos of mango" >/dev/null
  python3 -c 'import json, sys; print(json.dumps([{"network": "mango", "domain": "mango.home", "ca": open(sys.argv[1]).read(), "services": [
    {"label": "Mango photos", "about": "Pictures", "url": "https://photos.mango.home/", "ok": None, "uptime": None, "onion": "", "android": ""}]}]))' "$d/ca.pem" > "$W/io/linked.new" && mv "$W/io/linked.new" "$W/io/linked.json"
}
# the same page as anything but Kiwi gets it: its status, asked by a machine of this network that knows the other's CA
mango_page() { $P exec kiwi-node python3 -c "import ssl,http.client as h,socket
c=h.HTTPSConnection('photos.mango.home',context=ssl.create_default_context(cafile='/io/tls-mango/ca.pem'))
c.sock=c._context.wrap_socket(socket.create_connection(('$MANGO',443),10),server_hostname='photos.mango.home'); c.request('GET','/'); print(c.getresponse().status)"; }

# the spare control node, with a copy of the network as it is now
spare() {
  net spare
  $P run -d --name kiwi-spare --network kiwi-trial --ip $SPARE --security-opt label=disable -e KIWI_CONTROL_HOST=quince -e KIWI_CONTROL_SPARE=1 -v "$W/fleet2:/fleet" -v "$W/io:/io" \
    $IMAGE:$NEW serve /fleet/fleet.yaml --listen 0.0.0.0:8740 --wait >/dev/null
  wait_page kiwi-spare http://127.0.0.1:8740 && $P exec -d kiwi-spare python3 /io/front.py 8740 >/dev/null
}
# the network lost but for its backup and its recovery key ($W/io), and a new first machine at the same address
lost() { net backup && $P rm -f kiwi-node >/dev/null && mv "$W/fleet" "$W/fleet-lost" && mkdir "$W/fleet" && node $NEW first; }
# the offsite storage of the network, lost with every machine: an SFTP account with its newest network backup, which answers
# slowly (six seconds before each session), so that there is a restore to cut off
offsite() {
  net offsite && $P run -d --name kiwi-store --network kiwi-trial --ip $STORE --security-opt label=disable -v "$W/io:/io:ro" kiwi-trial-master sleep 36000 >/dev/null &&
    $P exec -e STORAGE="$1" kiwi-store sh -c 'adduser -D u1 && echo "u1:$STORAGE" | chpasswd && install -d -o u1 /home/u1/kiwi/network && install -o u1 /io/offsite.age /home/u1/kiwi/network/20261229T000000Z.age &&
      printf "#!/bin/sh\nsleep 6\nexec /usr/lib/ssh/sftp-server\n" > /slow && chmod 755 /slow &&
      printf "Port 22\nPasswordAuthentication yes\nPerSourcePenalties no\nSubsystem sftp /slow\n" > /sshd.conf && : > /sshd.log && /usr/sbin/sshd -f /sshd.conf -E /sshd.log'
}
# the same storage over WebDAV
offsite_dav() {
  local d="$W/io/tls-dav"; mkdir -p "$d" && net offsite || return 1
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 30 -subj "/CN=Storage CA" -addext keyUsage=critical,keyCertSign,cRLSign -keyout "$d/ca.key" -out "$d/ca.pem" 2>/dev/null
  openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -subj "/CN=dav.trial" -keyout "$d/privkey.pem" -out "$d/r.csr" 2>/dev/null
  printf 'subjectAltName=DNS:dav.trial' > "$d/ext"
  openssl x509 -req -in "$d/r.csr" -CA "$d/ca.pem" -CAkey "$d/ca.key" -CAcreateserial -days 30 -extfile "$d/ext" -out "$d/leaf.pem" 2>/dev/null
  cat "$d/leaf.pem" "$d/ca.pem" > "$d/fullchain.pem"
  $P run -d --name kiwi-store --network kiwi-trial --ip $STORE --security-opt label=disable -e STORAGE="$1" -v "$W/io:/io:ro" --entrypoint python3 $IMAGE:$NEW /io/dav.py /io/tls-dav >/dev/null
}
# one machine of the lost network still runs and keeps its newest network backup, which kiwi-server's own script hands out, eight seconds late
keeps_backup() {
  net copy_login && $P run -d --name kiwi-store --network kiwi-trial --ip $STORE --security-opt label=disable -v "$W/io:/io:ro" kiwi-trial-master sleep 36000 >/dev/null &&
    $P exec kiwi-store sh -c 'sed -i "s|^root:[^:]*:|root:*:|" /etc/shadow; mkdir -p /usr/local/sbin; install -d -m 700 /var/lib/kiwi-server/backups && cp /io/network.tar /var/lib/kiwi-server/backups/fleet-papaya.tar &&
      sh /io/copy-login.sh < /io/copy-login.lines && sed -i "2i sleep 8" /usr/local/sbin/kiwi-last-copy && /usr/sbin/sshd'
}
# a machine that runs already and takes root with a password: it says in /sshd.log who tried to log in. Its SSH host key may change.
runs_already() {
  $P run -d --name kiwi-lime --network kiwi-trial --ip $LIME kiwi-trial-master sleep 36000 >/dev/null &&
    $P exec -e PASS="$1" kiwi-lime sh -c 'echo "root:$PASS" | chpasswd && printf "Port 22\nPermitRootLogin yes\nPasswordAuthentication yes\nPerSourcePenalties no\n" > /sshd.conf && : > /sshd.log' && lime_key
}
# (the key it shows now, as the control node sees it: a server that did not end went on with the key before)
lime_key() {
  $P exec kiwi-lime sh -c '[ ! -e /run/sshd.pid ] || kill $(cat /run/sshd.pid); sleep 1; rm -f /etc/ssh/ssh_host_*; ssh-keygen -A >/dev/null; /usr/sbin/sshd -f /sshd.conf -E /sshd.log' &&
    $P exec kiwi-node sh -c "ssh-keyscan -t ed25519 $LIME 2>/dev/null | ssh-keygen -l -E sha256 -f -" | cut -d' ' -f2
}
tried() { $P exec kiwi-lime grep -c "assword for" /sshd.log; }
host_key() { $P exec kiwi-store ssh-keygen -l -E sha256 -f /etc/ssh/ssh_host_ed25519_key.pub | cut -d' ' -f2; }
# the control node's machine restarted, and its admins have accounts meanwhile (node/accounts.py), this phone PERSON's: its store is closed
accounts_now() {
  $P stop -t 5 kiwi-node >/dev/null
  $P run --rm --network none --security-opt label=disable -e PW="$RESTORED_PW" -v "$W/fleet:/fleet" -v "$W/io:/io" --entrypoint python3 $IMAGE:$NEW /io/accounts.py "$1" || return 1
  $P start kiwi-node >/dev/null && wait_page kiwi-node https://127.0.0.1:8743
}
# the network's real accounts: Kanidm in the version this kiwi-server ships, asked with its own script; mira is an admin with a password and a one-time code
# nobody requires, and laptop-2 is hers, or an admin's more: real_accounts NAME. The network's admins log in with their accounts from now on
idm() { $P exec kiwi-node python3 /io/idm.py "$@"; }
accounts_sh() { sh "$W/io/idm/accounts.sh" "$@"; }
real_accounts() {
  local d=$W/io/idm image f; mkdir -p "$d/q" "$d/docker/kiwi-kanidm/data" && node $NEW && net login >/dev/null && image=$(idm files "$P" "$d/docker" | tail -1) && [ -n "$image" ] || return 1
  $P run -d --name kiwi-kanidm --network kiwi-trial --ip $IDM --security-opt label=disable -v "$d/data:/data" -v "$d/data:/config" "$image" /sbin/kanidmd server -c /data/server.toml >/dev/null || return 1
  for _ in $(seq 60); do $P exec kiwi-node python3 -c 'import ssl,urllib.request as u; u.urlopen("https://id.papaya.home/status", context=ssl.create_default_context(cafile="/fleet/secrets/ca/kiwiCA.pem"), timeout=3)' 2>/dev/null && break; sleep 1; done
  accounts_sh create mira > "$d/mira.made" && accounts_sh member admins mira on >/dev/null &&
    { [ -z "$1" ] || { accounts_sh create "$1" >/dev/null && accounts_sh member admins "$1" on >/dev/null; }; } &&
  accounts_sh oauth papaya-control-page "Control page" https://control.papaya.home https://control.papaya.home/login/back --pkce --group admins,operators,viewers > "$d/oauth" &&
  idm person mira || { harness "the accounts were not made: $($P logs --tail 3 kiwi-kanidm 2>&1 | tr '\n' ' ')"; return 1; }
  # (the reset link mira's password and code came by counts as open for a day, used or not: here it ran out long ago, and the code is new all the same)
  sed -i 's/^mira [0-9]*$/mira 1000/' "$d/docker/kiwi-kanidm/names/links" || return 1
  # what the control node asks of them, until the trial ends
  ( while sleep 0.3; do for f in "$d"/q/*.ask; do [ -e "$f" ] || continue; sh "$d/accounts.sh" $(cat "$f") > "${f%.ask}.tmp" 2>>"$W/accounts.log"; rm -f "$f"; mv "${f%.ask}.tmp" "${f%.ask}.out"; done; done ) </dev/null >/dev/null 2>&1 &
  $P stop -t 5 kiwi-node >/dev/null
  $P run --rm --network none --security-opt label=disable -e PW="$PW" -v "$W/fleet:/fleet" -v "$W/io:/io" --entrypoint python3 $IMAGE:$NEW /io/accounts.py "${1:-mira}" laptop-2 || { harness "the network did not change to accounts"; return 1; }
  idm_client && node $NEW && for _ in $(seq 30); do net ask GET /healthz | grep -q '"locked": *true' || return 0; sleep 1; done; harness "the store stays closed"; return 1
}
idm_client() { $P run --rm --network none --security-opt label=disable -v "$W/io:/io" --entrypoint python3 $IMAGE:$NEW /io/idm.py client; }
setup_code() { $P logs kiwi-node 2>&1 | sed -n 's/.*setup code: *\([^ ]*\).*/\1/p' | tail -1; }
down() { $P rm -f kiwi-node kiwi-spare kiwi-a kiwi-b kiwi-far kiwi-dns kiwi-mango kiwi-store kiwi-anna kiwi-kanidm kiwi-lime >/dev/null 2>&1; $P network rm kiwi-trial >/dev/null 2>&1; }

# a machine that waits at boot for its LUKS password, on the phone's Wi-Fi (the emulator's 10.0.2.2 is this host): an SSH server that takes root with the
# phone's key and runs one command only. Its first word on standard input is the password; the right one, and it goes away as a machine that boots on
boot_system() {
  $P run -d --name kiwi-boot -p 2222:22 -e BOOTPW="$BOOTPW" kiwi-trial-master sleep 36000 >/dev/null &&
  $P exec kiwi-boot sh -c 'sed -i "s|^root:[^:]*:|root:*:|" /etc/shadow; mkdir -p /root/.ssh; echo "$BOOTPW" > /pw
    printf "%s\n" "#!/bin/sh" "got=\$(cat); echo \"\$SSH_ORIGINAL_COMMAND\" >> /asked" "[ \"\$got\" = \"\$(cat /pw)\" ] || { echo \"cryptsetup failed, bad password or options?\"; exit 1; }" "touch /opened; setsid sh -c \"sleep 1; kill \\\$(cat /run/sshd.pid)\" >/dev/null 2>&1 </dev/null &" "exit 0" > /unlock; chmod 755 /unlock' &&
  $P exec kiwi-boot cat /etc/ssh/ssh_host_ed25519_key.pub | python3 -c 'import json,os,sys; json.dump({"name": "papaya", "addresses": ["10.0.2.2"], "port": 2222, "host_key": " ".join(sys.stdin.read().split()[:2]),
    "password": os.environ["BOOTPW"], "ready": True, "dropbear": "", "pq": True, "boot": None}, open(os.environ["W"] + "/io/boot.json", "w"))'
}
# it waits (again): with the phone's key as the control node was given it
boot_waits() {
  local key; key=$($P exec kiwi-node python3 -c 'import sys; sys.path.insert(0, "/opt/kiwi-server/lib")
from kiwiserver import config, unlock
print(next(iter(unlock.controller_keys(config.Fleet.load("/fleet/fleet.yaml")).values()), ""))'); [ -n "$key" ] || { echo "HARNESS the phone gave the control node no key for the boot systems"; return 1; }
  echo "command=\"/unlock\",restrict $key" | $P exec -i kiwi-boot sh -c 'cat > /root/.ssh/authorized_keys; chmod 600 /root/.ssh/authorized_keys; rm -f /asked /opened; /usr/sbin/sshd'
}
