#!/bin/bash
# The throwaway network Kiwi is tried on: a released control node, two WireGuard masters that take the phone at one
# address, a machine behind both, and the spare control node. Sourced by trial.sh; everything lives in $W.
P=${P:-docker}; W=${W:-/tmp/kiwi-trial}; OLD=${OLD:-2.416.0}; NEW=${NEW:-2.436.0}
IMAGE=ghcr.io/derlocke-ng/kiwi-server-control
N=10.89.1.2; SPARE=10.89.1.3; DNS=10.89.1.4; A=10.89.1.11; B=10.89.1.12; FAR=10.89.1.13
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

net() { $P exec -e PW="$PW" kiwi-node python3 /io/net.py "$@"; }
wait_page() { for _ in $(seq 60); do $P exec "$1" python3 -c "import ssl,urllib.request as u;u.urlopen('$2/healthz',context=ssl._create_unverified_context(),timeout=3)" 2>/dev/null && return; sleep 1; done; echo "$1 does not answer"; $P logs "$1" | tail -20; return 1; }

# node VERSION [first]: the control node of that version, started (again) at the same address
node() {
  $P rm -f kiwi-node >/dev/null 2>&1
  local more=(-e KIWI_CONTROL_HOST=papaya); [ "$2" = first ] && more=(-e KIWI_STARTER=1)
  $P run -d --name kiwi-node --network kiwi-trial --ip $N --security-opt label=disable "${more[@]}" -v "$W/fleet:/fleet" -v "$W/fleet2:/fleet2" -v "$W/io:/io" \
    --entrypoint python3 $IMAGE:$1 /io/start.py serve /fleet/fleet.yaml --listen 0.0.0.0:8740 --https 0.0.0.0:8743 --wait >/dev/null
  wait_page kiwi-node https://127.0.0.1:8743 || return 1
  [ "$2" = first ] || $P exec -d kiwi-node python3 /io/front.py 8743 >/dev/null
}

# the network made by its first run on the older version, its store open
first() {
  mkdir -p "$W"/{fleet,fleet2,io}; cp "$HERE"/node/*.py "$W/io/"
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
      dnsmasq --no-resolv --log-queries --log-facility=/dns --address=/#/10.162.0.$i --address=/control.papaya.home/$N --address=/control-spare.papaya.home/$SPARE \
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
# master M's next WireGuard key: announced (made and told), then switched to (the interface takes it, the phone still let in)
announce() {
  $P exec kiwi-$1 sh -c "wg genkey > /key2; wg pubkey < /key2" > "$W/io/$1.new"
  printf '[{"address": "10.162.0.%s", "old": "%s", "new": "%s"}]' "$2" "$(cat "$W/io/$1.pub")" "$(cat "$W/io/$1.new")" > "$W/io/next.json"
}
switch_key() { $P exec kiwi-$1 wg set wg0 private-key /key2; }
# both masters take the key the phone made
let_in() { for m in a b; do $P exec kiwi-$m wg set wg0 peer "$(cat "$W/io/phone.pub")" allowed-ips 10.162.3.4/32; done; }

# names before the VPN is up: the LAN's name server; the first master by its name (a master at home), at [ADDRESS]
lan_names() { $P build -q -t kiwi-trial-master -f "$HERE/Containerfile" "$HERE" >/dev/null && $P run -d --name kiwi-dns --network kiwi-trial --ip $DNS kiwi-trial-master dnsmasq -k --no-resolv --address=/control.papaya.home/$N --address=/control-spare.papaya.home/$SPARE --address=/a.masters.trial/${1:-$A} --server=1.1.1.1 >/dev/null; }

# the spare control node, with a copy of the network as it is now
spare() {
  net spare
  $P run -d --name kiwi-spare --network kiwi-trial --ip $SPARE --security-opt label=disable -e KIWI_CONTROL_HOST=quince -e KIWI_CONTROL_SPARE=1 -v "$W/fleet2:/fleet" -v "$W/io:/io" \
    $IMAGE:$NEW serve /fleet/fleet.yaml --listen 0.0.0.0:8740 --wait >/dev/null
  wait_page kiwi-spare http://127.0.0.1:8740 && $P exec -d kiwi-spare python3 /io/front.py 8740 >/dev/null
}
# the network lost but for its backup and its recovery key ($W/io), and a new first machine at the same address
lost() { net backup && $P rm -f kiwi-node >/dev/null && mv "$W/fleet" "$W/fleet-lost" && mkdir "$W/fleet" && node $NEW first; }
setup_code() { $P logs kiwi-node 2>&1 | sed -n 's/.*setup code: *\([^ ]*\).*/\1/p' | tail -1; }
down() { $P rm -f kiwi-node kiwi-spare kiwi-a kiwi-b kiwi-far kiwi-dns >/dev/null 2>&1; $P network rm kiwi-trial >/dev/null 2>&1; }
