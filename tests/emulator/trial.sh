#!/bin/bash
# trial.sh APK [restore]: Kiwi tried on the running emulator (adb) against a released kiwi-server: joined, the control node
# updated with its store closed, one address with two masters while one dies, split tunnel, and the spare's takeover.
# With "restore" only this instead: the network is lost, and comes back from its network backup on a new first machine; with
# "restore-offsite" (SFTP) and "restore-webdav" from its offsite storage, with "restore-machine" from another machine of it: that first
# machine asks there itself, after a wrong password and a wrong recovery key, and the phone's connection breaks meanwhile.
# With "faults1" (silent, slow) or "faults2" (busy, refuses the phone, shows another CA): every screen meanwhile (faults.txt).
# With "rotate": the network's CA rotated while Kiwi is closed, once seen by its background look and once missed as a whole.
# With "rekey": a master's WireGuard key rotated while Kiwi is out of sight, its VPN on; with "rekey-missed" away from home
# and unheard, and the phone comes home.
# With "lock": Kiwi's own lock: wrong tries and the wait, a fingerprint, the phone restarted, a finger added, the screen lock.
# With "behind": what a locked Kiwi leaves in the list of recent apps and on the clipboard.
# With "lock-update": Kiwi before that ($OLD_APK), with each lock it had, updated to this one.
# With "open-backup": a machine's backup opened, folder by folder, and its files in the phone's Downloads (kiwi-server 2.457 and newer).
# With "long-lists": a network of 60 machines: its lists searched and shown on, its map by site, its rules saved (kiwi-server 2.457 and newer).
# With "second-factor": a phone joins by a login with a one-time code at the real accounts (Kanidm), before and after the code is a day old.
# With "reset-link": reset links made in Kiwi, the person told or not, and the phone of one for whom somebody else made one (kiwi-server 2.460 and newer).
# With "by-login": a phone that got no code: it finds the network, joins by its person's login, and is put out by another device.
# With "add": a phone and a controller added in Kiwi, each let in by the master; then a new phone from its one QR code, away from home.
# Needs docker and WireGuard in the kernel. What it saw is in $W/shots and $W/report.txt.
. "$(dirname "$0")/net.sh"
export W PW=${PW:-$(openssl rand -hex 6)}; LOCK=$(openssl rand -hex 5); bad=0; mkdir -p "$W/shots"
U() { python3 "$HERE/ui.py" "$@"; }
say() { echo "$*" | tee -a "$W/report.txt"; }
# its last word: without it run.sh knows that the trial stopped on the way
ended() { touch "$W/ended"; exit $bad; }
# what is typed whole or not at all: the emulator that lost letters three times says nothing about Kiwi
typed() { U write "$@" || { say "HARNESS the phone did not take what was typed"; return 1; }; }
check() { local name=$1; shift; if "$@"; then say "ok    $name"; else say "WRONG $name"; bad=1; U shot "wrong-$(echo "$name" | tr -c 'a-z0-9\n' -)"; U ls | head -40; fi; }
# the busy emulator's launcher "isn't responding", said over Kiwi before that was turned off: let it be
let_be() { U has "isn't responding" && U tap Wait; }
until_seen() { local b=$SECONDS; until U has "$1"; do [ $((SECONDS - b)) -gt "${2:-30}" ] && return 1; let_be; sleep 1; done; }
gone_from() { local b=$SECONDS; while U has "$1"; do [ $((SECONDS - b)) -gt "${2:-30}" ] && return 1; sleep 1; done; }
# reach TEXT [n]: tapped where it is, looked for further down the screen too
reach() { local i; for i in 1 2 3 4 5 6; do U has "$1" && { U tap "$@"; return; }; adb shell input swipe 540 1450 540 450 300; sleep 1; done; U tap "$@"; }
# (on a shorter screen the menu's last entries are below its edge: Android 8 on a 1080 x 1920 one)
menu() { U tap More; sleep 2; U has "$1" || { adb shell input swipe 540 1300 540 500 300; sleep 1; }; U tap "$1" -1; sleep 4; }

# Kiwi may show notes: Android's question comes once the network is read, over whatever is looked at by then
quiet_notes() { [ "$(adb shell getprop ro.build.version.sdk)" -lt 33 ] || adb shell pm grant io.github.derlocke_ng.kiwi android.permission.POST_NOTIFICATIONS; }

# join APK [LINK SECONDS]: with an invite, or with this code, which brings the VPN along
join() {
  adb install "$1" >/dev/null || return 1
  quiet_notes
  local link=$2; [ -n "$link" ] || link=$(net ask POST /api/invite '{}' | grep -oE 'join=[^" ]+' | head -1)
  adb shell "am start -a android.intent.action.VIEW -d 'kiwi://${JOINS_AT:-control.papaya.home}/#$link' io.github.derlocke_ng.kiwi" >/dev/null
  until_seen "Name of this phone" 40 || return 1
  # (what opens Kiwi is chosen first)
  U tap "Kiwi's password"; sleep 1; adb shell input swipe 540 1450 540 750 300; sleep 1
  # (the second field comes with the first one's letters)
  U edit -1 "$LOCK"; adb shell input keyevent 4; sleep 1; typed -1 "$LOCK" || return 1; adb shell input keyevent 4; sleep 1
  reach "Join as controller" -1; sleep 6
  # (Android asks for its yes to the VPN first)
  [ -z "$2" ] || { until_seen "Connection request" 30 && U tap OK; }
  until_seen "Setup steps" "${3:-40}"
}

# pressed once more where it did not answer, as a person would; why it did not is said
found_by_name() {
  local i; for i in 1 2 3; do U tap Find -1; until_seen "Is it this network?" 25 && return 0
    U tap Details; sleep 1; say "      not found ($i): $(U ls | grep -iE "exception|unable|timed|refused|resolve|failed" | head -2 | cut -c1-200 | tr '\n' ' ')"; adb shell "ping -c1 -W2 status.papaya.home" 2>&1 | head -1 | sed 's/^/      /' | tee -a "$W/report.txt"; U tap Details; done; return 1
}
# no invite and no code: the network is found by its status name, and its CA's mark compared, before anything of it is kept
uses() {
  adb install "$1" >/dev/null || return 1
  quiet_notes; adb shell monkey -p io.github.derlocke_ng.kiwi -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  until_seen "Use a network" 40 || return 1; U tap "Use a network"; sleep 2
  typed -1 status.papaya.home || return 1; adb shell input keyevent 4; sleep 1; found_by_name || return 1
  # (the mark is of the CA's file as it stands, as the control page shows it)
  local mark; mark=$($P exec kiwi-node sha256sum /fleet/secrets/ca/kiwiCA.pem | cut -c1-8)
  U shot login-compare; U ls | tr -d ' ' | grep -qi "$mark" || { say "      the code shown is not the CA's ($mark)"; return 1; }
  U tap Same; until_seen "Manage this network" 40 || reach "Manage this network"
}
# (without accounts the network password on the page is the login, and the yes)
joins_by_login() {
  U has "Name of this phone" || reach "Manage this network"; until_seen "Name of this phone" 20 || return 1
  U tap "Kiwi's password"; sleep 1; adb shell input swipe 540 1450 540 750 300; sleep 1
  U edit -1 "$LOCK"; adb shell input keyevent 4; sleep 1; typed -1 "$LOCK" || return 1; adb shell input keyevent 4; sleep 1
  reach "Log in with account" -1; until_seen "Network password" 40 || return 1; U shot login-page
  say "      the page: $(U page | cut -c1-160)"
  # what a page's "Use passkey" asks: a web view has none, and Kiwi says so instead of nothing at all
  U page "navigator.credentials.get({publicKey: {}}).catch(function(){}); 'asked'" >/dev/null; until_seen "A passkey does not work" 10 || { say "      a passkey is asked for, and Kiwi says nothing"; return 1; }
  U edit -1 not-the-password; adb shell input keyevent 66; page_says "Wrong password" 30 || { say "      a wrong password is not told: $(U page | cut -c1-200)"; return 1; }
  # (the screen's reading has the page's field again a little later than the page)
  local b=$SECONDS; until U ls | grep -q EditText; do [ $((SECONDS - b)) -gt 40 ] && { say "      the page says so, and its field cannot be read on the screen"; return 1; }; adb shell input swipe 540 900 540 800 100; sleep 2; done
  joined && { say "      a wrong password let it in"; return 1; }
  U edit -1 "$PW"; adb shell input keyevent 66; until_seen "Setup steps" 60 && U shot login-in && joined
}
page_says() { local b=$SECONDS; until U page | grep -qF "$1"; do [ $((SECONDS - b)) -gt "$2" ] && return 1; sleep 1; done; }
# the phone's name among the controllers, as the other one sees them (*Not me* is an account's: without accounts nobody stands behind a login)
joined() { JOINED=$(net ask GET /api/controllers | sed 1s/^...// | python3 -c 'import json,sys; print(" ".join(x["name"] for x in json.load(sys.stdin)["controllers"] if x.get("removable")))'); [ -n "$JOINED" ]; }
put_out() {
  net ask DELETE "/api/controllers/$JOINED" | head -1 | grep -q ^200 || { say "      the control node did not remove $JOINED"; return 1; }
  local b=$SECONDS; while U has "Setup steps"; do [ $((SECONDS - b)) -gt 90 ] && return 1; adb shell input swipe 540 700 540 1500 200; sleep 5; done
  sleep 2; U shot login-out; until_seen "Join as controller again" 30
}

store_after_update() {
  until_seen "Open secret store" 60 || return 1
  U shot store-closed; U tap "Open secret store"; sleep 2; U edit 0 "$PW"; U shot store-password; U tap Open
  gone_from "The secret store is closed" 40 && until_seen "Setup steps" 30
}

vpn_on() {
  # Android's question stays open while Kiwi's activity is made anew twice (dark mode off and on): its yes still counts
  menu VPN; until_seen "Add this phone" 30
  # (there before it can be used, while the page still reads: tapped until the control node has the phone's key)
  local i; for i in 1 2 3 4 5 6; do U tap "Add this phone"; sleep 5; [ -s "$W/io/phone.pub" ] && break; done; let_in
  adb shell cmd uimode night no >/dev/null; sleep 3; adb shell cmd uimode night yes >/dev/null; sleep 3
  U tap OK; sleep 8
  U has "Your Internet goes through" || { U tap "Full tunnel"; sleep 3; U has "Change to" && U tap Change; sleep 8; }
  U shot vpn
  adb shell "ping -c 3 -W 2 10.162.0.9" | grep -q " 0% packet loss" && U has "Your Internet goes through cobbler."
}
name_server() { adb shell dumpsys connectivity | grep -oE 'InterfaceName: tun[^}]*DnsAddresses: \[[^]]*\]' | head -1 | tee -a "$W/report.txt" | grep -qE 'DnsAddresses: \[ ?/?10\.162\.254\.53,? ?\]'; }

# lines NAME PORT COUNT down|back MOST: a line every 0.2 s from the phone to the machine behind both masters. The first
# master dies after 6 s (down), or is just there again (back). Every line has to arrive, and no pause may last longer than MOST.
lines() {
  local port=$2 t m
  $P exec -d kiwi-far sh -c "sleep 600 | nc -l -p $port > /got$port"
  for m in a b; do $P exec -d kiwi-$m sh -c "timeout $((60 + $3 / 5)) tcpdump -i wg0 -n -tt -l tcp port $port > /cap$port 2>/dev/null"; done; sleep 1
  timeout $(($3 / 5 + 60)) adb shell "(i=0; while [ \$i -lt $3 ]; do echo \$i; i=\$((i+1)); sleep 0.2; done) | nc 10.162.0.9 $port" & local w=$!
  sleep 6; [ "$4" = down ] && $P exec kiwi-a ip link set wg0 down; t=$(date +%s.%N); wait $w; sleep 1
  $P exec kiwi-far cat /got$port > "$W/$1.got"; for m in a b; do $P exec kiwi-$m cat /cap$port > "$W/$1.$m"; done
  python3 - "$W/$1" "$t" "$port" "$3" "$5" "$4" <<'PY' | tee -a "$W/report.txt"; return "${PIPESTATUS[0]}"
import re, sys
name, t, port, want, most, how = sys.argv[1], float(sys.argv[2]), sys.argv[3], int(sys.argv[4]), float(sys.argv[5]), sys.argv[6]
got, rows, seen = len(open(name + ".got").read().split()), [], {}
for m in "ab":
    x = [(float(l.split()[0]) - t, m) for l in open(name + "." + m) if re.search(r"> 10\.162\.0\.9\.%s:.*length [1-9]" % port, l)]
    seen[m] = len(x)
    rows += x
    print("      through", m, len(x), "packets", "from %.1f to %.1f s" % (x[0][0], x[-1][0]) if x else "")
rows.sort()
pause = max((b[0] - a[0] for a, b in zip(rows, rows[1:])), default=999)
print("      %d of %d lines, longest pause %.2f s" % (got, want, pause))
sys.exit(not (got == want and pause <= most and seen["a"] and seen["b"]))
PY
}
master_back() { $P exec kiwi-a ip link set wg0 up; }

# the first master, dialled by its name, gets a new address (a master at home whose line got another one): the old one goes
# silent, the name leads to the new one, and the phone follows it by itself
moved_by_name() {
  local new=10.89.1.21 b n
  $P exec kiwi-a sh -c "ip addr add $new/24 dev eth0 && iptables -I INPUT -d $A -p udp --dport 51820 -j DROP &&
    iptables -I OUTPUT -s $A -p udp --sport 51820 -j DROP && iptables -I INPUT -d $new -p udp --dport 51820 -j ACCEPT" || return 1
  $P rm -f kiwi-dns >/dev/null; lan_names $new || return 1
  b=$SECONDS
  until n=$($P exec kiwi-a iptables -L INPUT -n -v -x | grep -F " $new " | awk '{print $1}'); [ "${n:-0}" -gt 0 ]; do
    [ $((SECONDS - b)) -gt 300 ] && return 1; sleep 2
  done
  say "      at the new address after $((SECONDS - b)) s"
  sleep 10; adb shell "ping -c 3 -W 2 10.162.0.9" | grep -q " 0% packet loss"
}

# the phone starts while the first master's name is found nowhere (no network yet, say): the VPN comes up with the
# second one all the same, and takes the first one as soon as its name answers
named_late() {
  local b n
  $P stop -t 1 kiwi-dns >/dev/null || return 1
  adb reboot; sleep 5; timeout 240 adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'
  adb shell input keyevent 82; b=$SECONDS
  until adb shell dumpsys connectivity 2>/dev/null | grep -q 'InterfaceName: tun'; do
    [ $((SECONDS - b)) -gt 45 ] && { $P start kiwi-dns >/dev/null; return 1; }
    sleep 2
  done
  say "      up $((SECONDS - b)) s after the start, the first master's name not found"
  sleep 20; $P start kiwi-dns >/dev/null || return 1
  n=$($P exec kiwi-a iptables -L INPUT -n -v -x | grep -F " 10.89.1.21 " | awk '{print $1}'); b=$SECONDS
  until m=$($P exec kiwi-a iptables -L INPUT -n -v -x | grep -F " 10.89.1.21 " | awk '{print $1}'); [ "${m:-0}" -gt "${n:-0}" ]; do
    [ $((SECONDS - b)) -gt 120 ] && return 1; sleep 2
  done
  say "      the first master taken $((SECONDS - b)) s after its name answered"
  sleep 5; adb shell "ping -c 3 -W 2 10.162.0.9" | grep -q " 0% packet loss"
}

split() { U tap "Split tunnel"; sleep 3; U has "Change to" && U tap Change; sleep 8; U shot split; U has "Your Internet goes through" && return 1; adb shell "ping -c 3 -W 2 10.162.0.9" | grep -q " 0% packet loss"; }

takeover() {
  spare && $P stop -t 1 kiwi-node >/dev/null; local b=$SECONDS
  until_seen "Use quince" 90 || return 1
  say "      offered after $((SECONDS - b)) s"; U shot spare-offered; U tap "Use quince"; sleep 2; U edit 0 "$PW"; U shot spare-password; adb shell input keyevent 66; b=$SECONDS
  gone_from "The control node does not answer" 90; gone_from "Use quince" 10; until_seen Overview 60 || return 1
  say "      on the new control node after $((SECONDS - b)) s"; sleep 5; U shot spare-taken
  $P exec kiwi-spare python3 -c "import ssl,urllib.request as u; print(u.urlopen('https://127.0.0.1/api/charge',context=ssl._create_unverified_context()).read().decode())" | tee -a "$W/report.txt" | grep -q '"acting"'
}

# the VPN without Kiwi being opened, after what ended its process: up again, and it carries
back_by_itself() {
  local b=$SECONDS
  until adb shell dumpsys connectivity 2>/dev/null | grep -q 'InterfaceName: tun' && adb shell "ping -c 2 -W 2 10.162.0.9" | grep -q " 0% packet loss"; do
    [ $((SECONDS - b)) -gt 90 ] && { adb logcat -d | grep -E "NotAllowedException|kiwi.*(FATAL|Exception)" | tail -5 | tee -a "$W/report.txt"; return 1; }
    sleep 2
  done
  say "      up $((SECONDS - b)) s after it"
  ! adb shell dumpsys activity activities | grep -m1 topResumed | grep -q derlocke
}
restarted() {
  adb reboot; sleep 5; timeout 240 adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'
  adb shell input keyevent 82; back_by_itself
}
updated() { adb shell input keyevent 3; adb install -r "$1" >/dev/null && back_by_itself; }
by_itself() {     # Auto-connect on: its switch is at the right of its row
  adb shell monkey -p io.github.derlocke_ng.kiwi -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; until_seen "Password or PIN" 30 || return 1
  U edit 0 "$LOCK"; U tap Unlock; until_seen Overview 60 || return 1; sleep 3; menu VPN; until_seen "Auto-connect" 20 || return 1
  adb shell input tap 980 "$(U ls | grep -m1 "'Auto-connect'" | sed 's/^([0-9]*, \([0-9]*\)).*/\1/')"; sleep 5; U shot auto-connect
  adb shell dumpsys activity services io.github.derlocke_ng.kiwi | grep -q 'AutoService'
}

# every area of the menu once, as it looks and as it reads
walk() {
  local area at
  for area in Activity Devices Accounts "Access rules" "Linked networks" Backups "Recovery plan" "Disk unlock" Controllers "Network settings" "Module sources" Compliance; do
    menu "$area"; at=$(echo "$area" | tr 'A-Z ' 'a-z-'); U shot "area-$at"; { echo "== $area"; U ls; } >> "$W/areas.txt"
  done
}

# faults: what Kiwi says on every screen while the control node's front plays a fault (front.py), and that it comes back
AREAS=(Activity Devices Accounts "Access rules" "Linked networks" Backups "Recovery plan" "Disk unlock" Controllers "Network settings" "Module sources" Compliance)
other_ca() {
  local d="$W/io/tls-other"; mkdir -p "$d"
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 30 -subj "/CN=Another CA" -keyout "$d/ca.key" -out "$d/ca.pem" 2>/dev/null
  openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -subj "/CN=control.papaya.home" -keyout "$d/privkey.pem" -out "$d/r.csr" 2>/dev/null
  printf 'subjectAltName=DNS:control.papaya.home,DNS:control-spare.papaya.home,DNS:status.papaya.home' > "$d/ext"
  openssl x509 -req -in "$d/r.csr" -CA "$d/ca.pem" -CAkey "$d/ca.key" -CAcreateserial -days 30 -extfile "$d/ext" -out "$d/leaf.pem" 2>/dev/null
  cat "$d/leaf.pem" "$d/ca.pem" > "$d/fullchain.pem"; rm -f "$d/ca.key"
}
# what the screen says, then any question or error in a window closed, so the walk goes on
seen() { local at; at=$(echo "$2" | tr 'A-Z ' 'a-z-'); U shot "$1-$at"; { echo "== $1 · $2"; U ls; } >> "$W/faults.txt"; U is Close && { U tap Close; sleep 1; }; true; }
screens() {
  local f=$1 wait=$2 area
  # the bar's own (a machine's page has an Overview tab too): the last of its words on the screen
  for area in Overview Machines Services; do U tap "$area" -1; sleep "$wait"; seen "$f" "$area"; done
  for area in "${AREAS[@]}"; do menu "$area"; sleep "$wait"; seen "$f" "$area"; done
  # what is sent: Check now on Overview, and on a machine's page
  U tap Overview -1; sleep 2; U tap "Check now" && { sleep "$wait"; seen "$f" "check now"; }
  U tap Machines -1; sleep 3; U tap cobbler && { sleep "$wait"; seen "$f" "machine"; U tap "Check now" && { sleep "$wait"; seen "$f" "machine check now"; }; adb shell input keyevent 4; sleep 2; }
}
# back after the fault is gone: unlocked again where Kiwi locked itself, then Overview as it was
back_after() {
  echo none > "$W/io/fault"; sleep 15
  if U has "Password or PIN"; then U edit 0 "$LOCK"; U tap Unlock; sleep 8; fi
  U is Close && U tap Close
  U tap Overview -1; sleep 10
  local fine=0; ! U has "control node does not answer" && ! U has "certificate" && U has "Overview" || fine=1
  seen "$1-back" Overview
  return $fine
}
refused_ca() { local at; at=$(sed -n '/^== wrongca/,$p' "$W/faults.txt"); echo "$at" | grep -qi certificate && ! echo "$at" | grep -q "'Running"; }
faults() {
  other_ca; echo none > "$W/io/fault"
  local f
  for f in "$@"; do
    echo "$f" > "$W/io/fault"; sleep 2
    say "      fault $f"
    screens "$f" "$([ $f = slow ] && echo 13 || echo 6)"
    # nothing of a control node with another CA's certificate is taken: each screen that asks says so, and no job starts
    [ "$f" = wrongca ] && check "another CA's certificate is refused" refused_ca
    check "back after $f" back_after "$f"
  done
}

# rotate: Kiwi closed (its process gone, its looks still due), and what it keeps of the network's CA
PKG=io.github.derlocke_ng.kiwi
closed() {
  adb shell input keyevent 3; local i
  for i in 1 2 3 4 5 6 7 8 9 10; do sleep 2; adb shell am kill $PKG; [ -z "$(adb shell pidof $PKG)" ] && return 0; done
  say "HARNESS Kiwi's process does not end"; return 1
}
kept_cas() { adb shell run-as $PKG cat files/controller.json | grep -o 'BEGIN CERTIFICATE' | wc -l; }
kept_sum() { adb shell run-as $PKG cat files/controller.json | md5sum; }
look_now() { adb shell cmd jobscheduler run -f $PKG 1 >/dev/null; }
due() { adb shell dumpsys jobscheduler $PKG | grep -q 'PERIODIC: interval=+15m'; }
# its looks begin by themselves after the login, once Kiwi has read what it shows: how long that took is said, half a minute at most. (Closed before that, a slow
# phone had none: 30 Dec 2026, one run on a machine with 4 threads)
looks_begin() {
  local b=$SECONDS; until due; do [ $((SECONDS - b)) -gt 30 ] && { say "      none after 30 s; the control node gave its token: $($P exec kiwi-node grep -c 'watch token made' /fleet/control/audit.jsonl)"; return 1; }; sleep 1; done
  say "      begun $((SECONDS - b)) s after the first screen"
}
# the overlap begins: the next look learns both, nobody opening Kiwi. Android has it run once in every 15 minutes, so two
# may lie half an hour apart: BY_ITSELF=1 waits for that, else it is asked for at once
learns() {
  closed && net rotate || return 1
  [ -n "$BY_ITSELF" ] || look_now
  local b=$SECONDS; until [ "$(kept_cas)" = 2 ]; do [ $((SECONDS - b)) -gt $([ -n "$BY_ITSELF" ] && echo 1900 || echo 60) ] && return 1; sleep 2; done
  say "      both CAs known $((SECONDS - b)) s after it began${BY_ITSELF:+, by its own look}"
}
# Finish: the next look leaves the new one alone
follows() {
  local was; was=$(kept_sum); closed && net rotate finish || return 1
  look_now; local b=$SECONDS; until [ "$(kept_cas)" = 1 ]; do [ $((SECONDS - b)) -gt 60 ] && return 1; sleep 2; done
  [ "$(kept_sum)" != "$was" ]
}
opened() { adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; until_seen "Password or PIN" 40 && U edit 0 "$LOCK" && U tap Unlock; }
opens() { opened && until_seen "Setup steps" 40 && U shot rotate-after && ! U has certificate; }
# renamed: the control page gets another name (the owner's phone stood outside for good, 30 Dec 2026)
kept_page() { adb shell run-as $PKG cat files/controller.json | python3 -c 'import json,sys; print(json.load(sys.stdin)["url"])'; }
page_is() { local b=$SECONDS; until [ "$(kept_page)" = "https://$1" ]; do [ $((SECONDS - b)) -gt "${2:-60}" ] && { say "      kept: $(kept_page)"; return 1; }; sleep 2; done; say "      at its new name after $((SECONDS - b)) s"; }
was_off() { closed && renamed_to control.papaya.home control.papaya.home && opened && until_seen "Setup steps" 60 && page_is control.papaya.home 5; }
# Kiwi's look may come while the control node cannot say its page's address (its store closed, or just opened: found on 30 Dec 2026, when one run in five
# missed it): nothing is lost by that, and the next look goes along. Android has it come within 15 minutes
goes_along() {
  closed && LATER=1 renamed_to "page.papaya.home control.papaya.home" page.papaya.home control.papaya.home && look_now || return 1
  sleep 20; [ "$(kept_page)" = https://control.papaya.home ] && due || { say "      after a look at a closed control node: $(kept_page), $(due && echo still || echo no longer) looking"; return 1; }
  net login >/dev/null && named page.papaya.home && look_now && page_is page.papaya.home
}
finds_it() { closed && renamed_to control.papaya.home control.papaya.home && look_now && page_is control.papaya.home; }
nowhere() { closed && renamed_to "control.papaya.home other.papaya.home" other.papaya.home && opened && until_seen "address is not known any more" 60 && U shot address-gone && U has "Join as controller again"; }
# typed by hand then: another machine of the network at the address, or none, is refused and changes nothing; the right one is taken, and a person unlocks as ever
typed_by_hand() {
  U tap "Type the new address"; sleep 2; U has "Use it" && U has Cancel || { say "      the question has no buttons"; return 1; }; U shot address-asked
  typed -1 nowhere.papaya.home || return 1; adb shell input keyevent 4; sleep 1; U tap "Use it"; until_seen "does not answer there" 40 || return 1
  [ "$(kept_page)" = https://control.papaya.home ] || { say "      a wrong one was kept: $(kept_page)"; return 1; }
  typed -1 other.papaya.home || return 1; adb shell input keyevent 4; sleep 1; U tap "Use it"; page_is other.papaya.home 40 || return 1
  U has "Password or PIN" || { say "      Kiwi is not locked any more"; return 1; }
  U edit 0 "$LOCK"; U tap Unlock; until_seen "Setup steps" 60
}
# Kiwi stopped as in the phone's settings: not even its background look runs until it is opened, and there is no VPN in this part of the trial
stopped() { adb shell input keyevent 3; sleep 1; adb shell am force-stop $PKG; sleep 1; [ -z "$(adb shell pidof $PKG)" ] || { say "HARNESS Kiwi does not stop"; return 1; }; }
twice_gone() {
  stopped && renamed_to page.papaya.home page.papaya.home && renamed_to control.papaya.home control.papaya.home && opened && until_seen "Setup steps" 60 && page_is control.papaya.home 5
}
# which former names are served is kiwi-server's own word: the one this phone logged in at has to be among them after the second change too
twice_kept() {
  local served; net applied control.papaya.home >/dev/null; stopped || return 1
  renamed_to "page.papaya.home control.papaya.home" page.papaya.home control.papaya.home || return 1; net applied page.papaya.home >/dev/null
  renamed_to "other.papaya.home control.papaya.home" other.papaya.home control.papaya.home || return 1; served=$(net applied other.papaya.home)
  say "      after two changes kiwi-server still serves: $served"
  [[ " $served " = *" control.papaya.home "* ]] || { say "      not the one the phone knows"; return 1; }
  renamed_to "other.papaya.home $served" other.papaya.home $served && opened && until_seen "Setup steps" 60 && page_is other.papaya.home 10
}
# a master's WireGuard key, rotated by the control node's own jobs: the first master alone, so nothing takes over; Kiwi out
# of sight with its VPN on
announced() {
  $P exec kiwi-b ip link set wg0 down; adb shell input keyevent 3; sleep 3; net wireguard || return 1; look_now; sleep 12
  adb shell "ping -c 3 -W 2 10.162.0.9" | grep -q " 0% packet loss"     # (told, and nothing changed yet)
}
through() { adb shell "ping -c 1 -W 2 10.162.0.9" | grep -q " 0% packet loss"; }
# the master really has it (the job says ok before anybody looked), and the phone's session by the old one is over
until_new() { local i; for i in 1 2 3 4 5 6 7 8 9 10; do has_new && { sleep 3; ! through && return 0; }; sleep 2; done; say "HARNESS the master did not take the new key"; return 1; }
# the master takes the new key, and the phone has to follow by itself within MOST seconds
switched() {
  net wireguard switch || { say "HARNESS the control node did not switch the master's key"; return 1; }; until_new || return 1
  local b=$SECONDS; until through; do [ $((SECONDS - b)) -gt "$1" ] && return 1; sleep 3; done
  say "      through the new key $((SECONDS - b)) s after the switch"
}
# every master silent and the control node just started, its store closed: it knows no device then, and Kiwi must not take that for a removed phone. Then
# the store open and the phone really gone: now Kiwi has to say it, or the first half proved nothing
closed_store_vpn() {
  local m b
  kiwi_opens; sleep 4; U has "Password or PIN" && { U edit 0 "$LOCK"; U tap Unlock; sleep 6; }
  # (the VPN's page may be open still, and its title is no entry of the menu)
  U tap Overview -1; sleep 2; menu VPN; for m in a b; do $P exec kiwi-$m ip link set wg0 down; done; net ask POST /api/store/close '{}' >/dev/null
  until_seen "No master answers" 260 || { say "      the masters' silence is not said"; return 1; }
  b=$SECONDS; while [ $((SECONDS - b)) -lt 130 ]; do U has "Removed from the VPN" && { say "      removed, says Kiwi of a closed store"; return 1; }; sleep 5; done
  U shot vpn-store-closed; net login >/dev/null; rm -f "$W/io/device.json" 2>/dev/null || $P exec kiwi-node rm -f /io/device.json
  b=$SECONDS; until_seen "Removed from the VPN" 150 || { say "HARNESS a phone really removed is not said either"; return 1; }; say "      really removed: said after $((SECONDS - b)) s"
}
# away from home the only master takes a new key before the phone heard of it: the VPN leads nowhere, and nothing out there can
# tell it. Coming home with Kiwi open and waiting, it reaches the control node over the Wi-Fi, past that VPN, and follows.
# Away: the control node is reached through the VPN alone (the emulator's own packets are this host's). The phone keeps its
# Wi-Fi all along: one that was offline in between looks names up anew, and hid the fault this is for (27 Dec 2026).
away() { sudo iptables -I OUTPUT -d $N -j DROP; }
home() { while sudo iptables -D OUTPUT -d $N -j DROP 2>/dev/null; do :; done; }
cut_off() {
  $P exec kiwi-b ip link set wg0 down; adb shell input keyevent 3; away; sleep 2; through || { say "HARNESS away, the VPN does not carry"; home; return 1; }
  net wireguard && net wireguard switch || { say "HARNESS the control node did not switch the master's key"; home; return 1; }
  local i; for i in 1 2 3 4 5 6 7 8 9 10; do has_new && break; sleep 2; done; has_new || { say "HARNESS the master did not take the new key"; home; return 1; }
  sleep 90; ! through || { home; return 1; }
}
home_again() {
  # Kiwi ended meanwhile (an update, Android short of memory): its VPN is a new network then, whose names nobody has asked
  # yet, and whose name server is as silent as the masters. Left running, a name found before hid the fault (27 Dec 2026).
  adb shell am force-stop $PKG; sleep 2
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4
  U has "Password or PIN" && { U edit 0 "$LOCK"; U tap Unlock; }
  until_seen "The control node does not answer" 90 || until_seen "Waiting for the control node" 5 || { say "HARNESS away, Kiwi does not wait for the control node"; home; return 1; }
  sleep 30; U shot away; home; local b=$SECONDS
  until U is Overview && ! U has "The control node does not answer"; do [ $((SECONDS - b)) -gt 240 ] && { say "      at home for $((SECONDS - b)) s, and Kiwi is not in"; return 1; }; sleep 2; done
  say "      Kiwi is in $((SECONDS - b)) s after coming home, no master answering"; U tap Overview -1; sleep 3; U shot home-again
  until through; do [ $((SECONDS - b)) -gt 420 ] && { say "      Kiwi is in, and the VPN does not follow"; return 1; }; sleep 3; done
  say "      through the new key $((SECONDS - b)) s after coming home"
}
# the master that carries the phone's traffic now, by what came in with a few big pings to the machine behind both
carries() {
  local m; for m in a b; do $P exec kiwi-$m wg show wg0 transfer | awk '{s += $2} END {print s + 0}' > "$W/before.$m"; done
  adb shell "ping -c 4 -i 0.3 -s 1000 -W 2 10.162.0.9" >/dev/null
  for m in a b; do [ $(($($P exec kiwi-$m wg show wg0 transfer | awk '{s += $2} END {print s + 0}') - $(cat "$W/before.$m"))) -gt 3000 ] && { echo $m; return; }; done; echo a
}
# idle KIND MOST: six times the phone lies idle while the first master starts anew (its sessions are gone, as after a reboot), then Kiwi is
# opened and something asks that master at the same moment: how long until it is answered. WireGuard alone asks for a new handshake after 15 s.
# (Kiwi makes one after about 2.5 s; a TCP connection knocks again after 1, 2, 3, 4, 5, 7, 11 and 19 s, so 5.2 s is the next time it is heard)
idle() {
  local i age ms all="" m=a at=10.162.0.1 port=53 t0
  # (with two, the one it goes through, and a machine behind both: the other master carries on)
  [ "$1" = two ] && { at=10.162.0.9; port=7200; $P exec -d kiwi-far sh -c "while :; do nc -l -p 7200 >/dev/null; done"; }
  for i in 1 2 3 4 5 6; do
    # a session that is young: an old one is renewed by the first word anyway
    local b=$SECONDS; until through && { [ "$1" != two ] || m=$(carries); } && age=$(($(date +%s) - $($P exec kiwi-$m wg show wg0 latest-handshakes | awk '{print $2}' | sort -n | tail -1))) && [ "$age" -lt 70 ]; do
      [ $((SECONDS - b)) -gt 200 ] && { say "HARNESS no young session with the first master"; return 1; }; sleep 5; done
    adb shell input keyevent 3; sleep 1; adb shell input keyevent 223; sleep 12
    $P exec kiwi-$m sh -c "ip link set wg0 down; sleep 1; ip link set wg0 up; ip route replace 10.162.0.9/32 via $FAR"; sleep 2
    t0=$(date +%s); adb shell input keyevent 224; adb shell input keyevent 82
    [ "$1" = other ] || adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 &
    # (by the phone's uptime: its clock is set right, back by some seconds, in the moment it wakes)
    ms=$(adb shell 'read a x < /proc/uptime; nc -w 45 -z '$at $port'; r=$?; read b x < /proc/uptime; echo $r $a $b' | tr -d '\r' | awk '{printf "%d %d", $1, ($3 - $2) * 1000}'); wait $!
    say "      $1 $i: a session of $((age + 15)) s, answered ${ms#* } ms after the first word (nc ${ms%% *}), master $m shook hands $(($($P exec kiwi-$m wg show wg0 latest-handshakes | awk '{print $2}' | sort -n | tail -1) - t0)) s after the screen came on"; all="$all ${ms#* }"; [ "${ms%% *}" = 0 ] || all="$all 45000"
    sleep 3
  done
  say "      $1, sorted:$(echo $all | tr ' ' '\n' | sort -n | tr '\n' ' ')ms"
  [ "$(echo $all | tr ' ' '\n' | sort -n | tail -1)" -le "$2" ]
}
# beside SECONDS: fifty pings a second from the phone to a machine outside the VPN: how many came past it (a master sends them on under its own address)
beside() {
  $P exec kiwi-far sh -c "timeout $(($1 + 3)) tcpdump -i eth0 -n -l 'icmp[icmptype] == icmp-echo' > /beside 2>/dev/null" & local w=$!
  sleep 1; adb shell "for i in 1 2 3 4 5 6 7 8 9 10; do ping -i 0.2 -w $1 -W 1 $FAR >/dev/null & sleep 0.02; done; wait"; wait $w
  PAST=$($P exec kiwi-far grep -c "> $FAR: ICMP echo request" /beside); THROUGH=$($P exec kiwi-far grep -cE "IP ($A|$B) > $FAR: ICMP echo request" /beside); PAST=$((PAST - THROUGH))
}
# how often the tunnel was started, Android's interface for it, and what Kiwi holds
starts() { adb logcat -d -s "WireGuard/GoBackend/kiwi:*" | grep -c "Attaching to interface"; }
tun() { adb shell dumpsys connectivity | grep -E '^ *NetworkAgentInfo.*InterfaceName: tun' | sed -nE 's/.*network\{([0-9]+)\}.*InterfaceName: (tun[0-9]+).*/network \1 at \2/p' | head -1; }
# not a word from these masters, as behind a dead line; and back
mute() { local m; for m in "$@"; do $P exec kiwi-$m sh -c "iptables -I INPUT -p udp --dport 51820 -j DROP; iptables -I OUTPUT -p udp --sport 51820 -j DROP"; done; }
unmute() { local m; for m in "$@"; do $P exec kiwi-$m sh -c "iptables -D INPUT -p udp --dport 51820 -j DROP; iptables -D OUTPUT -p udp --sport 51820 -j DROP"; done; }
holds() { adb shell "run-as $PKG sh -c 'p=\$(pidof $PKG); echo \$(ls /proc/\$p/task | wc -l) threads, \$(ls /proc/\$p/fd | wc -l) files'" | tr -d '\r'; }
# the master starts anew under all that: the tunnel is started again behind the same interface, and nothing goes beside it
anew_beside() {
  local t n; opened_up; through || { say "HARNESS the VPN does not carry"; return 1; }; t=$(tun); n=$(starts)
  (sleep 8; $P exec kiwi-a sh -c "ip link set wg0 down; sleep 1; ip link set wg0 up; ip route replace 10.162.0.9/32 via $FAR") & beside 30
  say "      $THROUGH pings through the VPN, $PAST beside it; started $(($(starts) - n)) times, the interface $t, then $(tun)"
  [ "$THROUGH" -gt 300 ] && [ "$PAST" = 0 ] && [ "$(starts)" -gt "$n" ] && [ -n "$t" ] && [ "$(tun)" = "$t" ] && through
}
opened_up() { adb logcat -G 16M; adb shell input keyevent 224; adb shell input keyevent 82; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 3; }
# Android's own switches for it, as its settings write them; read when the phone starts
block_on() {
  adb shell settings put secure always_on_vpn_app $PKG; adb shell settings put secure always_on_vpn_lockdown 1
  adb reboot; sleep 5; timeout 240 adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'
  adb shell input keyevent 82; local b=$SECONDS; until through; do [ $((SECONDS - b)) -gt 90 ] && { say "      after the start the VPN does not carry"; return 1; }; sleep 2; done
  opened_up; U has "Password or PIN" && { U edit 0 "$LOCK"; U tap Unlock; sleep 5; }
  menu VPN; until_seen "Nothing gets past the VPN" 30; local e=$?; U shot blocked; return $e
}
# both masters away for five minutes (not a word, as behind a dead line), the phone in use and taken up three times
gone_long() {
  opened_up; through || { say "HARNESS the VPN does not carry"; return 1; }
  local t n h b i; t=$(tun); n=$(starts); h=$(holds); mute a b
  for i in 1 2 3; do
    adb shell "ping -i 1 -w 90 -W 1 10.162.0.9" >/dev/null; say "      $((i * 100)) s away: started $(($(starts) - n)) times, $(holds)"
    adb shell input keyevent 223; sleep 5; opened_up
  done
  unmute a b; b=$SECONDS; until through; do [ $((SECONDS - b)) -gt 60 ] && { say "      back, and the VPN does not carry"; return 1; }; done
  say "      carries $((SECONDS - b)) s after they are back; before: $h; now: $(holds); the interface $t, then $(tun)"
  [ $(($(starts) - n)) -le 6 ] && [ "$(tun)" = "$t" ]
}
# a node added in Kiwi (+ → Node): its name, and Use empty disk as it stands, or turned off
adds_node() {
  U tap Overview -1; sleep 3; U tap "[Add]"; sleep 2; reach Node; sleep 4; U has "USB stick made here" || U tap "Server at a site"; until_seen "USB stick made here" 30 || return 1; U tap "USB stick made here"; sleep 2
  reach_seen "Use empty disk" || { say "      no Use empty disk in the form"; return 1; }
  U shot "add-$1"; [ -z "$2" ] || { U tap "Use empty disk"; sleep 1; U shot "add-$1-off"; }
  typed -1 "$1" || return 1; adb shell input keyevent 4; sleep 1
  # (the button's very word: "Add" stands in others here)
  local i; for i in 1 2 3 4; do U is Add && break; adb shell input swipe 540 1450 540 450 300; sleep 1; done; U tap Add; sleep 8; U shot "add-$1-made"
  local now; now=$(net empty_disk "$1"); say "      $1: auto_data_disk $now"; [ "$now" = "${3:-True}" ]
}
# a machine that runs Debian already, taken over with its password: its SSH host key is asked about first, and again where it changed meanwhile. Its
# password is tried once only, after the yes to the key it really has
takes_over() {
  U tap Overview -1; sleep 3; U tap "[Add]"; sleep 2; reach Node; sleep 4; U has "Install media" || U tap "Server at a site"; until_seen Debian 30 || return 1; U tap Debian; until_seen "IP address" 20 || return 1
  typed 0 "$LIME" || return 1; adb shell input keyevent 4; sleep 1; typed 2 "$1" || return 1; adb shell input keyevent 4; sleep 1; U shot adopt-form
  local i; for i in 1 2 3 4 5 6; do U is Add && break; adb shell input swipe 540 1450 540 450 300; sleep 1; done; U tap Add
  until_seen "SSH host key" 40 || { U shot adopt-no-question; return 1; }; U shot adopt-asks; U ls >> "$W/areas.txt"
  U has "$KEY1" || { say "      not the key it shows: $KEY1"; return 1; }; [ "$(tried)" = 0 ] || { say "      its password was tried before the key was compared"; return 1; }
  KEY2=$(lime_key); [ -n "$KEY2" ] && [ "$KEY2" != "$KEY1" ] || { say "HARNESS its SSH host key did not change"; return 1; }; U tap Continue; until_seen "It shows another key now" 40 || { U shot adopt-no-second; net last_job | tee -a "$W/report.txt"; return 1; }; U shot adopt-asks-again
  U has "$KEY2" && [ "$(tried)" = 0 ] || { say "      the second question is not about $KEY2, or the password was tried"; return 1; }
  U tap Continue; for i in $(seq 30); do [ "$(tried)" = 0 ] || break; sleep 1; done; sleep 15; U shot adopt-goes-on
  $P exec kiwi-lime grep "assword for" /sshd.log | tee -a "$W/report.txt" | grep -q "^Accepted password for root" && ! U has "SSH host key" || return 1
  # (no Debian with an encrypted disk, so it is refused after that login: said, with why)
  until_seen "It was not taken over" 60
}
# the network backup from the phone: its job's end as the control node has it, STATE, and WORDS on the phone; a line of its log that begins with "warning:"
# where one is to be there
backs_up() {
  U tap Overview -1; sleep 2; menu Backups; until_seen "Back up now" 30 || return 1; U shot "backup-$1-plan"; U tap "Back up now"; sleep 2; U shot "backup-$1-asks"; U is "Back up" && U tap "Back up"
  until_seen "Back up the network" 20 || return 1
  local i now; for i in $(seq 60); do now=$(net last_job); echo "$now" | head -1 | grep -q "'action': 'backup'.*'state': '\(ok\|failed\)'" && break; sleep 2; done
  sleep 4; U shot "backup-$1"; U ls >> "$W/areas.txt"; say "$now"
  echo "$now" | head -1 | grep -q "'state': '$1'" || return 1; [ -z "$3" ] || echo "$now" | grep -q "^warning:" || { say "      no warning in it"; return 1; }
  until_seen "$2" 20
}
# reboots TURN SENT: fig's Reboot asks with the switch Unlock it too, which stands on; turned off or not (TURN), the control node gets SENT
reboots() {
  U tap Overview -1; sleep 2; U tap Machines -1; sleep 4; reach fig; until_seen "[More]" 30 || return 1; sleep 3; U tap "[More]"; sleep 2; U tap "Reboot…"
  until_seen "Reboot fig?" 15 && U has "Unlock it too" || { U shot unlock-too-none; return 1; }; U shot "unlock-too-${1:-on}"; U ls >> "$W/areas.txt"
  [ -z "$1" ] || { U tap "Unlock it too"; sleep 1; U shot unlock-too-turned; }
  U is Reboot && U tap Reboot; sleep 6; local got; got=$(net sent_as); say "      sent: $got"; [ "$got" = "$2" ]
}
# the same from the bar, for fig alone and with a machine beside it that has nothing to unlock
bar_reboots() {
  U tap Overview -1; sleep 2; U tap Machines -1; sleep 4; U tick cobbler || return 1; sleep 1; reach Reboot; until_seen "Reboot the ticked" 10 || { U shot unlock-too-bar; return 1; }
  U shot unlock-too-bar-none; ! U has "Unlock it too" || { say "      the switch stands there for cobbler alone"; return 1; }; U tap Cancel -1; sleep 1
  # (fig may lie under the bottom bar: scrolled to, and back up to the bar of what is ticked)
  adb shell input swipe 540 1450 540 950 300; sleep 1; U tick fig || return 1; sleep 1; U shot unlock-too-bar-ticked; adb shell input swipe 540 900 540 1900 300; sleep 1
  reach Reboot; until_seen "Unlock it too" 10 || { U shot unlock-too-bar; return 1; }; U shot unlock-too-bar; U tap "Unlock it too"; sleep 1
  U is Reboot && U tap Reboot -1; sleep 6; local got; got=$(net sent_as); say "      sent: $got"; case $got in "reboot cobbler,fig no-unlock"|"reboot fig,cobbler no-unlock") ;; *) return 1;; esac
}
# turned BUTTON QUESTION SWITCH VERB SENT: fig's page, a button or entry of its ⋮, the question with its switch turned the other way, and what the control node gets
turned() {
  local n=${4// /-}
  U tap Overview -1; sleep 2; U tap Machines -1; sleep 4; reach fig; until_seen "[More]" 30 || return 1; sleep 3; U is "$1" || { U tap "[More]"; sleep 2; }; U shot "turned-$n"; U tap "$1"
  until_seen "$2" 15 && U has "$3" || { U shot "turned-$n-none"; return 1; }; U shot "turned-$n-asks"; U ls >> "$W/areas.txt"; U tap "$3"; sleep 1; U shot "turned-$n-other"
  U is "$4" && U tap "$4" -1; sleep 6; local got; got=$(net sent_as); say "      sent: $got"; [ "$got" = "$5" ]
}
# ben leaves, in Kiwi, while the app he signs in to does not answer: the sign-out stays due, and his page says where
offboards() {
  menu Accounts; until_seen ben 40 || return 1; U shot offboard-people
  U tap "[ben]"; sleep 2; U shot offboard-menu; U tap "Offboard…"; until_seen "Who takes over?" 40 || { tail -c 1500 "$W/io/idm/looked"; return 1; }; U shot offboard-form; U ls >> "$W/areas.txt"
  # (the button at the foot, which comes before the page's title of the same words)
  local i; for i in 1 2 3 4 5; do adb shell input swipe 540 1750 540 450 300; sleep 1; done; U shot offboard-foot; U tap "Offboard ben" 0
  until_seen "Offboard ben?" 10 || return 1; U shot offboard-ask; U is Offboard && U tap Offboard
  until_seen "Kiwi will retry" 90 || { U shot offboard-not-due; say "      the control node says:"; net rows_of /accounts/offboard/ben | tee -a "$W/report.txt"; sleep 40; net rows_of /accounts/offboard/ben | head -3; cat "$W/fleet/control/"offboard*.json 2>/dev/null | head -c 1500; return 1; }; U shot offboard-due; U has "on papaya" || return 1
  accounts_sh list 2>/dev/null | grep -m1 -A12 '"ben' | cut -c1-200 >> "$W/report.txt"
}
# a reset link made in Kiwi for NAME, with Tell the person as it stands or turned off ("off"): what the control node wrote down, and a warning or none. The
# last word: whose row it is, from the top
makes_link() {
  U tap Overview -1; sleep 2; menu Accounts; until_seen "$1" 40 || return 1; U tap "Reset link" "$5"; until_seen "Tell the person" 30 || { U shot "link-$1-none"; return 1; }
  [ "$2" != off ] || { U tap "Tell the person"; sleep 1; }; U shot "link-$1$2"; U ls >> "$W/areas.txt"
  [ -z "$4" ] || U has "We cannot reach this person." || { say "      it does not say that $1 cannot be reached"; return 1; }
  U tap "Make link"; until_seen "Give it to $1" 60 || { U shot "link-$1$2-not"; return 1; }; U shot "link-$1$2-made"
  if [ -n "$4" ]; then U has "We could not tell the person" || { say "      no warning"; return 1; }; else ! U has "We could not tell the person" || { say "      a warning"; return 1; }; fi
  sleep 3; local now; now=$($P exec kiwi-node grep '"accounts: link"' /fleet/control/audit.jsonl | tail -1); say "      $(echo "$now" | cut -c1-260)"; U tap Close; sleep 2
  echo "$now" | grep -q "\"name\": \"$1\"" && echo "$now" | grep -q "\"told\": $3"
}
# somebody else makes one for the person of this phone: told with Kiwi closed by a note, and on its Overview
hears_of_link() {
  closed || return 1; local made; made=$(net ask POST /api/accounts '{"op": "link", "name": "mira"}'); [ "${made:0:3}" = 200 ] || { say "HARNESS no link was made for mira: $(echo "$made" | tr '\n' ' ' | cut -c1-300)"; return 1; }
  look_now; local b=$SECONDS; until adb shell dumpsys notification --noredact | grep -q "a reset link for your account"; do [ $((SECONDS - b)) -gt 60 ] && { say "      no note: $(adb shell dumpsys notification --noredact | grep "android.t.*String" | head -5 | tr '\n' ' ')"; return 1; }; sleep 2; done
  say "      $(adb shell dumpsys notification --noredact | grep -m1 "a reset link for your account" | cut -c1-200)"
  say "      shown by Android: $(adb shell cmd notification list | grep derlocke | tr '\n' ' ')"
  adb shell cmd statusbar expand-notifications; until_seen "a reset link for your account" 20 || { U shot link-note-not; say "      it is not in the shade"; return 1; }; U shot link-note; U has "Reset link" || { say "      it is not called Reset link"; return 1; }; adb shell cmd statusbar collapse; sleep 1
  opened || return 1; sleep 4; U tap Overview -1; until_seen "a reset link for your account" 60 || { U shot link-overview-not; return 1; }; U shot link-overview
}
# laptops away from home, as the control node has them since 2.458.0: chosen under the Tang server and on the laptop's page, for some hours, and the
# public port closed again
away_chosen() {
  menu "Disk unlock"; until_seen "PCs and laptops" 30 || return 1; U shot away-unlock
  reach "Unlocks 2 PCs"; sleep 2; reach_seen "Publicly available" && reach_seen "From its next contact" || return 1; U shot away-tang; U ls >> "$W/areas.txt"
  reach "From its next contact" ; until_seen "Automatic for 8 h" 10 || return 1; U shot away-choices
  U tap "On demand" -1; until_seen "away from home: On demand" 20 || say "      the phone does not say what it did"
  local now; now=$(net away_of plum); say "      plum: $now"; [ "${now%% *}" = on-demand ]
}
away_hours() {
  U tap Machines; sleep 4; reach plum; until_seen "From its last report" 30; reach_seen "Away from home" || return 1; U shot away-laptop
  reach "Away from home"; until_seen "Automatic for 8 h" 10 || return 1; U tap "Automatic for 8 h"; until_seen "Automatic until" 30 || return 1; U shot away-until
  local now; now=$(net away_of plum); say "      plum: $now"; [ "${now%% *}" = until ]
}
away_closed() {
  menu "Disk unlock"; until_seen "PCs and laptops" 30; reach "Unlocks 2 PCs"; sleep 2; reach_seen "From its next contact" || reach_seen "Automatic until"
  # (its switch: a tap on its words opens what the ⓘ says)
  adb shell input tap 862 "$(U ls | grep -m1 "'Publicly available'" | sed 's/^([0-9]*, \([0-9]*\)).*/\1/')"; until_seen "Turn off Publicly available?" 10 || return 1; U shot away-off
  U tap "Turn off" -1; sleep 15; U shot away-job; U ls | head -20 | tee -a "$W/areas.txt" >> "$W/report.txt"
  net ask GET /api/jobs | grep -m1 -A3 ring-private
}
# reach_seen TEXT: brought onto the screen, not tapped
reach_seen() { local i; for i in 1 2 3 4 5 6; do U has "$1" && return; adb shell input swipe 540 1450 540 750 300; sleep 1; done; return 1; }
# a service another network shares, opened from Kiwi's Service directory, in Kiwi
linked_page() {
  menu "Service directory"; until_seen "Mango photos" 40 || { reach "Mango photos"; }
  U shot linked-services; reach "Mango photos"; until_seen "Photos of mango" 40; local e=$?; U shot linked-page; U ls >> "$W/areas.txt"; return $e
}
# off through a whole one: nothing of it is taken, Kiwi says what is wrong and has the way back
missed() {
  closed && net rotate && net rotate finish || return 1
  opened && until_seen "certificate does not fit" 60 || return 1
  U shot rotate-missed; U ls >> "$W/areas.txt"; reach "Join as controller again" >/dev/null; sleep 3; U shot rotate-again; U ls >> "$W/areas.txt"
}

ways() { net ways | tee -a "$W/report.txt"; return "${PIPESTATUS[0]}"; }

# what led nowhere once: a machine's Rebuild… and Remove… in its menu
machine_menu() {
  U tap Machines; sleep 4; U tap cobbler; sleep 4; U shot machine
  U tap "[More]"; sleep 2; U shot machine-menu; U tap "Remove…"; sleep 2; U shot remove-machine
  # 2.436 and newer: a page of its own (what is on the disk, then Remove); older: a dialog
  if U has "On its disk"; then adb shell input keyevent 4; sleep 2; return 0; fi
  U has "Remove cobbler?" || return 1
  U tap Cancel; sleep 1
}

# Logins… on a machine's Services shows them there, twice, each password behind its Show (the button did nothing until 30 Dec 2026)
machine_logins() {
  # (the service has the same name above, among what can be opened: its note is only in the list of logins)
  local note="asks for the password only" what="Showing them is logged"
  U tap Machines; sleep 4; U tap cobbler; sleep 4; U tap Services 0; sleep 3
  # kiwi-server 2.452: a page of their own, each password asked for by its button, shown once
  if ! U has "$what"; then
    reach "Logins…" && until_seen "Show password" 20 || { say "      Logins… shows none"; return 1; }
    U tap "Show password" && until_seen "Copy" 15 && U has "cobbler: DNS server (Pi-hole)" || { say "      Show password shows none"; return 1; }
    U tap Close; sleep 2; ! U has "Copy" && U has "Show password" || { say "      the password stays"; return 1; }
    adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2; U tap Overview -1; return 0
  fi
  reach "Logins…" && until_seen "$note" 20 || { say "      Logins… shows none"; return 1; }
  U has "••••••••" || { say "      a password is not hidden"; return 1; }
  U tap Show; sleep 1; ! U has "••••••••" || { say "      Show does not show it"; return 1; }
  U tap Hide 0; until_seen "$what" 10 && ! U has "$note" || { say "      Hide leaves them there"; return 1; }
  reach "Logins…" && until_seen "$note" 20 || { say "      Logins… works only once"; return 1; }
  adb shell input keyevent 4; sleep 2; U tap Overview -1; return 0
}

# files out of a backup: what is in Downloads, also what is still hidden there, and whether it is byte for byte what pear backed up
PHOTOS=/source/mnt/nextcloud/anna/files/Photos
downloads() { adb shell "ls -A /sdcard/Download" | tr -d '\r'; }
same_as() {
  local d=$W/got f; rm -rf "$d"; mkdir -p "$d/zip"; adb pull "/sdcard/Download/$1" "$d/file" >/dev/null || return 1
  if [[ $1 == *.zip ]]; then
    python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1]); print("     ", z.namelist()); z.extractall(sys.argv[2]); sys.exit(z.testzip() is not None)' "$d/file" "$d/zip" || return 1
    [ "$(cd "$d/zip" && find . -type f | wc -l)" = $(($# - 1)) ] || return 1
  fi
  for f in "${@:2}"; do local at=$d/file; [[ $1 != *.zip ]] || at=$d/zip/$f
    [ "$(sha256sum < "$at")" = "$(pear cat "$PHOTOS/$f" | sha256sum)" ] || { say "      $f is another"; return 1; }; done
}
# a download that is on its way: its hidden file grows. How long it took is said, and what the machine with the backups did meanwhile where it took long
comes() {
  local b=$SECONDS told=
  while [ $((SECONDS - b)) -lt 90 ]; do
    downloads | grep -q pending && [ "$(adb shell 'cat /sdcard/Download/.pending* 2>/dev/null | wc -c' | tr -d '\r ')" -gt "${1:-1000000}" ] && { say "      it comes after $((SECONDS - b)) s"; return 0; }
    [ -n "$told" ] || [ $((SECONDS - b)) -lt 20 ] || { told=1; say "      after 20 s nothing, pear runs: $(pear ps -eo etimes,args | grep -E 'backup-open|restic|flock' | grep -v grep | cut -c1-110 | tr '\n' ';')"
      say "      the control node has open: $($P exec kiwi-node sh -c 'ls /proc/[0-9]*/cmdline | while read -r f; do tr "\0" " " < "$f" 2>/dev/null | cut -c1-90; echo; done' | grep -c '^ssh ') ssh"; }
    sleep 0.3
  done; say "      it does not come: $(downloads | tr '\n' ' ')"; return 1
}
opens_backup() {
  menu Backups; until_seen "Open…" 30 && U shot backup-list && U tap "Open…" || return 1
  until_seen "Open files…" 40 && U shot backup-apps && U tap "Open files…" || return 1
  until_seen anna 40 && U shot backup-people && U tap anna && until_seen Photos 40 && U tap Photos && until_seen "Film.mp4" 40 && U shot backup-folder || return 1
  # into a folder and back: no question, and where it was left
  U tap Scans; until_seen "scan 1.pdf" 40 || return 1; adb shell input keyevent 4; until_seen "Film.mp4" 5 || { say "      back out of a folder: not where it was left"; return 1; }
  U tap Changed; sleep 1; U tap Name; sleep 3; until_seen "Film.mp4" 40 && U has "Name" && U has "13 files" || { say "      by name: not the same folder"; return 1; }
  # the night before has a file more
  U tap "26 Dec 2026"; sleep 1; U shot backup-days; U tap "25 Dec 2026"; until_seen "14 files" 40 || return 1
  U tap "25 Dec 2026"; sleep 1; U tap "26 Dec 2026"; until_seen "13 files" 40
}
one_file() {
  reach IMG_2003.jpg; sleep 1; U has "1 selected" && U shot backup-ticked && U tap Download -1 || return 1
  until_seen "IMG_2003.jpg is in Downloads" 60 && U shot backup-done && same_as IMG_2003.jpg IMG_2003.jpg || { say "      $(downloads | tr '\n' ' ')"; return 1; }
  U tap Clear; sleep 1; U tap "[Close]"; sleep 1; ! U has selected
}
one_zip() {
  adb shell input swipe 540 700 540 1800 200; sleep 1; adb shell input swipe 540 700 540 1800 200; sleep 1
  U tap "[Select Scans]"; sleep 1; reach "Grüße aus Öland.jpg"; sleep 1; U has "2 selected" && U shot backup-two && U tap "Download as ZIP" || return 1
  until_seen "is in Downloads" 60 || return 1
  local zip; zip=$(downloads | grep '\.zip$'); say "      $zip"; same_as "$zip" "Scans/scan 1.pdf" "Scans/scan 2.pdf" "Grüße aus Öland.jpg" || return 1
  U tap Clear; U tap "[Close]"; sleep 1
}
# nothing new in Downloads, hidden or not, since $1
only() { local now; now=$(downloads); [ "$now" = "$1" ] || { say "      in Downloads now: $(echo "$now" | tr '\n' ' ')"; return 1; }; }
stopped_film() {
  local before; before=$(downloads)
  adb shell input swipe 540 700 540 1800 200; sleep 1; reach Film.mp4; sleep 1; U tap Download -1; comes || return 1
  U shot backup-running; U tap Stop; until_seen "Nothing of it is kept" 20 && U shot backup-stopped || return 1
  sleep 2; only "$before" && U tap "[Close]" || return 1
  # (and nothing goes on beside it on the machine that keeps the backup: no restic, no lock)
  local i; for i in $(seq 20); do pear pgrep restic >/dev/null || break; sleep 1; done; ! pear pgrep restic || { say "      restic goes on"; return 1; }
}
broken_off() {
  local before; before=$(downloads)
  U tap Download -1; comes 20000000 && pear pkill -KILL restic || return 1; until_seen "broke off" 40 && U shot backup-broken || return 1
  sleep 2; only "$before" || return 1; U tap "[Close]"; U tap Clear; return 0
}
# a prune on pear goes first: a folder that does not open says so in kiwi-server's words, and the one before stays
refused_look() {
  pear sh -c 'flock -x /run/kiwi-backup-want-lime.papaya.home.lock sleep 45 >/dev/null 2>&1 &'; sleep 1
  adb shell input swipe 540 700 540 1800 200; sleep 1; U tap Scans; until_seen "are being pruned" 40 && U shot backup-pruned && U has Film.mp4 || return 1
  sleep 40; U tap Scans; until_seen "scan 1.pdf" 40 && adb shell input keyevent 4 && sleep 1 && U has Film.mp4
}
# (Kiwi's own folder, as root of a test build sees it: run-as)
nothing_kept() {
  adb shell input keyevent 3; sleep 4
  local found; found=$(adb shell "run-as $PKG grep -rlE 'IMG_20|Film\.mp4|scan 1|files_trashbin' . 2>/dev/null"); [ -z "$found" ] || { say "      kept in $found"; return 1; }
  # (Kiwi's own lines: what reads the screen for this trial writes down what stands there)
  ! adb logcat -d --pid="$(adb shell pidof $PKG | tr -d '\r')" | grep -qE 'IMG_20|Film\.mp4|scan 1' || { say "      a line of the log names a file"; return 1; }
}
ended_meanwhile() {
  closed && opened || return 1; sleep 4; U shot backup-after
  U has "Opening the backup" && return 1; U has Overview || U has Backups
}

# the lists of a large network (net.py, company): cut, searched and shown on by the control node
# whether the page's own door (front.py) is open, and for whom: this machine, and the phone by its name
front_says() {
  say "      door: $(curl -sk -m 5 -o /dev/null -w '%{http_code} in %{time_total} s' https://$N/healthz), by the phone: $(adb shell "ping -c 1 -W 2 control.papaya.home | head -1; nc -w 3 -z $N 443 && echo open || echo shut" | tr -d '\r' | tr '\n' ' ')"
  say "      on the control node: $($P exec kiwi-node sh -c 'for f in /proc/[0-9]*/cmdline; do tr "\0" " " < $f | cut -c1-70; echo; done' | grep -E 'front|start.py|ssh|kiwiserver' | sort | uniq -c | tr -s ' ' | tr '\n' ';' | cut -c1-500)"
  say "      asked: $(tail -n 12 "$W/io/front.log" 2>/dev/null | tr '\n' ';')"
}
# how long the control node takes for what the phone asks, in seconds
takes() { net takes /healthz /api/charge /api/ca /api/areas "/api/home?lists=1" /api/status "/machines?lists=1" "/access?lists=1" "/services?lists=1" | while read -r l; do say "      $l"; done; }
# a list's search by its words; the keyboard goes again, it lies over the rows
looks_for() { U tap "$1"; sleep 1; adb shell input text "$2"; sleep 2; adb shell input keyevent 111; sleep 1; }
up() { local i; for i in 1 2 3 4 5 6; do adb shell input swipe 540 600 540 1900 150; done; sleep 1; }
# down a long page, until it is there (reach gives up after six screens)
down_to() { local i; for i in $(seq 40); do U has "$1" && return; adb shell input swipe 540 1700 540 700 250; sleep 0.7; done; return 1; }
whole() { reach "$1"; sleep 1; reach "All of it"; sleep 1; U tap "$1"; sleep 1; }
# what is typed into the last form of the page stands above its bar and the keyboard; left without Save it is not kept
at_foot() {
  # (the emulator has keys of its own, so its keyboard stays away unless it is asked for, and that a while before)
  adb shell settings put secure show_ime_with_hard_keyboard 1
  menu "Access rules"; until_seen crew 60; sleep 2; ! U is Save || return 1
  local i; for i in $(seq 40); do U is Name && break; adb shell input swipe 540 1700 540 700 250; sleep 0.7; done
  U tap Name; sleep 3; adb shell input text testers; sleep 2; U shot foot-typed
  local at; at=$(U ls | sed -nE "s/^\([0-9]+, ([0-9]+)\) .*'(testers|Save)'.*/\2 \1/p" | sort -u | tr '\n' ' '); say "      typed and Save at: $at, the keyboard $(adb shell dumpsys input_method | grep -oE 'mInputShown=[a-z]+' | head -1)"
  python3 -c 'import sys; a = sys.argv[1].split(); d = dict(zip(a[::2], map(int, a[1::2]))); sys.exit(not ("testers" in d and "Save" in d and d["testers"] < d["Save"]))' "$at" || return 1
  adb shell input keyevent 4; sleep 1; adb shell settings put secure show_ime_with_hard_keyboard 0; U tap "[Back]"; sleep 3
  U tap Overview -1; sleep 2; menu "Access rules"; until_seen crew 60; sleep 2; ! U has changed
}
rules_kept() {
  local was now; was=$(net opens crew) || return 1
  # (from another area: on Access rules itself the menu has its title twice)
  U tap Overview -1; sleep 2; menu "Access rules"; until_seen crew 60; sleep 2
  # (six groups by now, each folded)
  U tap crew; sleep 2; down_to "Search crew" && U shot long-access || return 1
  whole m02; up; down_to "Search crew"; looks_for "Search crew" m5; gone_from m01 30; U shot long-access-searched; ! U has m02 && down_to m57 || return 1
  whole m57; U shot long-access-two
  # (at the foot since the first switch, over 50 rows of onion services)
  U tap Save; sleep 6; U shot long-access-saved
  now=$(net opens crew) || return 1
  [ "$now" != "$was" ] && python3 - "$was" "$now" <<'PY' || { say "      before: $was"; say "      after:  $now"; return 1; }
import sys
was, now = (dict(zip("rb", (set(x.split()) for x in t.split("| closed:")))) for t in sys.argv[1:])
sys.exit(not (now["b"] == was["b"] and now["r"] == was["r"] | {"m02", "m57"}))
PY
}
services_found() {
  U tap Services -1; until_seen "Search services" 60 && U shot long-services || return 1
  looks_for "Search services" m44; until_seen m44 30 && U shot long-services-searched && ! U has m01 || return 1
  # into another area and back: it opens at its start, with every service
  U tap Overview -1; sleep 2; U tap Services -1; until_seen "Search services" 60
}
fifty_more() {
  U tap Machines -1; sleep 5; U shot long-machines; local i
  for i in $(seq 30); do U has "Show " && break; adb shell input swipe 540 1700 540 400 200; sleep 0.5; done; U shot long-machines-foot
  # (the sites stand by their names, so the last one is Trier with m59)
  U tap "Show "; sleep 5; U shot long-machines-more; for i in $(seq 12); do adb shell input swipe 540 1700 540 400 200; done; sleep 1; ! U has "Show " && U has m59
}
map_by_site() {
  U tap Overview -1; sleep 4; up
  # (under what needs somebody, and that is 50 machines here)
  down_to Berlin; U tap Berlin; U shot long-map; until_seen "Berlin ·" 30 && U shot long-map-site || return 1
  # (its own box stands under its machines; the head over them has its name too)
  local i; for i in $(seq 12); do U is Berlin && break; adb shell input swipe 540 1700 540 700 250; sleep 0.7; done
  U tap Berlin; sleep 4; U shot long-map-after; gone_from "Berlin ·" 30 && U shot long-map-closed
}

# a login with the real accounts, in the page Kiwi shows: what it asks for is given, field by field
asks_for() { U page "['username','totp','password'].filter(function(i){var e=document.getElementById(i); return e && e.offsetParent && !e.readOnly}).join(' ') || location.host + ' ' + document.body.innerText.slice(0,120)"; }
mira() { python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["pw"])' "$W/io/idm/mira.json"; }
# one field, typed until the page has all of it (a tap before the page stands still goes past it), then Enter
fill() {
  local n; for n in 1 2 3 4; do sleep 2; U edit -1 "$2"; sleep 1
    [ "$(U page "document.getElementById('$1').value.length + ''")" = ${#2} ] && { adb shell input keyevent 66; say "      $1 given"; sleep 3; return; }
    U page "document.getElementById('$1').value = ''" >/dev/null; done; say "      HARNESS: $1 was not typed"; return 1
}
gives_login() {
  local i a last; for i in $(seq 40); do a=$(asks_for)
    case $a in
      username) [ "$last" = "$a" ] || fill username mira || return 1; last=$a ;;
      totp) [ "$last" = "$a" ] || { U shot factor-code; while [ $(($(date +%s) % 30)) -gt 12 ]; do sleep 1; done; fill totp "$(idm code mira)" || return 1; }; last=$a ;;
      password) [ "$last" = "$a" ] || fill password "$(mira)" || return 1; last=$a ;;
      control.papaya.home*) return 0 ;;
    esac; sleep 2; done; say "      the page: $a"; return 1
}
# the phone asks to join, mira logs in, and presses Add on the page
asks_in() {
  rm -rf "$W/got"; uses "$1" || return 1
  U has "Name of this phone" || reach "Manage this network"; until_seen "Name of this phone" 20 || return 1
  U tap "Kiwi's password"; sleep 1; adb shell input swipe 540 1450 540 750 300; sleep 1
  U edit -1 "$LOCK"; adb shell input keyevent 4; sleep 1; typed -1 "$LOCK" || return 1; adb shell input keyevent 4; sleep 1
  reach "Log in with account" -1; sleep 6; gives_login || return 1; sleep 2; U shot factor-add
  say "      the page: $(U page | tr '\n' ' ' | cut -c1-200)"; U press Add; sleep 3
}
waiting() { net ask GET /api/controllers/waiting | sed '1s/^[0-9]* //' | python3 -c 'import json,sys; print(" ".join(x["name"] + " " + x["fingerprint"] for x in json.load(sys.stdin)["waiting"]))'; }
waits_first() {
  asks_in "$1" || return 1; until_seen "Waiting for a yes" 60; sleep 2; U shot factor-waits; joined && { say "      in without a yes"; return 1; }
  U has "The second factor is new." || { say "      it does not say why it waits: $(net ask GET /api/controllers/waiting | cut -c1-400)"; return 1; }
  local name print; read -r name print < <(waiting); [ -n "$print" ] || { say "      nothing waits for a yes"; return 1; }
  net ask POST "/api/controllers/waiting/$name" "{\"allow\": true, \"fingerprint\": \"$print\"}" | head -1 | grep -q ^200 || return 1
  until_seen Overview 60 && U shot factor-in && joined
}
at_once() {
  net ask DELETE "/api/controllers/$JOINED" | head -1 | grep -q ^200 || return 1; adb uninstall $PKG >/dev/null; echo "$2" > "$W/io/idm/later"
  asks_in "$1" || return 1; until_seen Overview 40 || { U shot factor-late; say "      waits: $(waiting)"; cut -c1-420 "$W/io/idm/looked"; return 1; }; U shot factor-at-once; joined && [ -z "$(waiting)" ]
}

in_by_login() { asks_in "$1" && until_seen Overview 40; }

# + → Smartphone NAME [controller], as a person adds one; what is given is shown once
adds() {
  U tap Overview -1; sleep 3; U tap "[Add]"; sleep 2; U tap Smartphone; until_seen "Small letters" 30 || return 1
  typed 0 "$1" || return 1; adb shell input keyevent 4; sleep 1
  [ -z "$2" ] || { U tap "This device may manage"; sleep 1; }
  # (kiwi-server 2.453 asks whose it is, once anybody was named in the network: then it has to be asked, and ben is a tap away)
  # (a list where the network has the accounts app, a field with the names used so far where it has none)
  if [ -n "$WHOSE" ]; then
    U is ben || { U has "Choose…" && U tap "Choose…"; } || { U is Nobody && U tap Nobody; }; sleep 1; U is ben && U tap ben || { say "      ben is not offered as its person"; return 1; }; sleep 1
  fi
  U shot "add-$1"; reach Add -1; until_seen "Shown once" 60 || return 1; U shot "add-$1-given"
}
# whether the control node has this person at the device, or the controller, called so
whose() { net ask GET "$1" | sed '1s/^[0-9]* //' | python3 -c 'import json,sys
def rows(x): return [x] * ("name" in x) + [r for v in x.values() for r in rows(v)] if isinstance(x, dict) else [r for v in x for r in rows(v)] if isinstance(x, list) else []
r = [x for x in rows(json.load(sys.stdin)) if x["name"] == sys.argv[1]]; print("      whose it is:", sys.argv[1], [x.get("person") for x in r]); sys.exit(not any(x.get("person") == "ben" for x in r))' "$2" | tee -a "$W/report.txt"; return "${PIPESTATUS[2]}"; }
adds_phone() {
  adds annas-phone && U has "Waiting for annas-phone on the VPN" || return 1
  [ -z "$WHOSE" ] || whose /api/devices annas-phone || return 1
  on_master annas-phone || { say "      the master does not let annas-phone in"; return 1; }
  other_phone annas-phone || { say "HARNESS annas-phone's config does not lead to the master"; return 1; }
  until_seen "annas-phone is on the VPN" 90 || return 1; U shot add-there; reach Close -1; sleep 3; ! U has "Shown once"
}
adds_controller() {
  adds bens-phone controller && U has "Join as controller, and scan this" || return 1
  on_master bens-phone-join || { say "      the master does not let bens-phone-join in"; return 1; }
  reach Close -1; sleep 3; ! U has "Shown once"
}
# a phone that has nothing but its one QR code, somewhere else: the control node is reached through the one-time place only
one_code() {
  local e=0
  local link; link=$(net ask POST /api/add '{"kind": "phone", "name": "evas-phone", "group": "devices", "manage": true, "person": "ben"}' | grep -oE 'join=[^" ]+' | head -1)
  case $link in *vpn=*) ;; *) say "HARNESS the control node gave no code with a VPN: $(net ask POST /api/add '{"kind": "phone", "name": "evas-phone", "group": "devices", "manage": true}' | tr -d "\n" | cut -c1-160)"; return 1;; esac
  say "      the one-time place: $($P exec kiwi-node grep -E "^(Address|DNS|AllowedIPs|Endpoint)" /fleet/secrets/devices/evas-phone-join.conf | tr '\n' ' ')"
  adb uninstall $PKG >/dev/null; away; join "$1" "$link" 90 || { home; say "      asked at the master: $($P exec kiwi-a tail -200 /dns | grep -c "query.*control.papaya.home") times; its peers: $($P exec kiwi-a wg show wg0 latest-handshakes | awk '{print ($2 > 0) ? "met" : "never"}' | tr "\n" " ")"; return 1; }
  [ -z "$WHOSE" ] || whose /api/controllers evas-phone || e=1
  U shot one-code; local b=$SECONDS
  through || { say "      in, and nothing goes through its VPN"; e=1; }
  on_master evas-phone || { say "      the master does not have its own place"; e=1; }
  while on_master evas-phone-join; do [ $((SECONDS - b)) -gt 240 ] && { say "      its one-time place is still there after $((SECONDS - b)) s"; e=1; break; }; sleep 5; done
  say "      the one-time place looked for until $((SECONDS - b)) s after the join"
  through || { say "      nothing goes through its VPN once the one-time place is gone"; e=1; }
  home; return $e
}

# a new recovery key, and with it a new network password after the store closed and nobody knows the old one
new_recovery_key() {
  menu Controllers; reach "New…"; sleep 2; reach "Show the new recovery key"; sleep 2
  RECOVERY=$(U ls | grep -oE "AGE-SECRET-KEY-[A-Z0-9 -]+" | head -1 | tr -d ' '); [ -n "$RECOVERY" ] || return 1; echo "::add-mask::$RECOVERY"
  # (its QR code and the way onto paper stand above the fields)
  adb shell input swipe 540 1450 540 450 300; adb shell input swipe 540 1450 540 450 300; sleep 1
  typed 0 "${RECOVERY: -8}" || return 1; adb shell input keyevent 4; sleep 1; typed 1 "$PW" || return 1; adb shell input keyevent 4; sleep 1; reach "Replace key" -1
  until_seen "opens with the new recovery key" 40 && U shot recovery-new-done
}
# the network password and the recovery key both lost: this phone asks for new ones and sets them. Its 24 hours pass by a clock of their own (start.py)
reset_asks() {
  U has "Ask for new ones…" || { menu Controllers; reach "Ask…"; until_seen "Ask for new ones…" 30 || return 1; }
  U shot reset-ask; U tap "Ask for new ones…"; sleep 1; net reset | grep -q "^none" || { say "      asked before the question was answered"; return 1; }
  U tap Yes; until_seen "This phone asked for new ones" 30 && net reset | tee -a "$W/report.txt" | grep -q "^waiting" && U shot reset-waits
}
reset_stopped() {
  # (a controller that has been an admin's for less than 7 days cannot end the wait)
  net reset confirm >/dev/null 2>&1 && { say "      a new controller confirmed it"; return 1; }
  net reset stop | grep -q "^none" && until_seen "Ask for new ones…" 90
}
# with the store closed nobody has a password to open it: asking works all the same, by the phone's own key, and leaves it closed
reset_closed() {
  net ask POST /api/store/close '{}' >/dev/null; until_seen "This phone sends its key to open it" 90 || return 1
  U shot reset-closed; reset_asks || return 1; store_closed || { say "      asking opened the store"; return 1; }
  net reset stop | grep -q "^none" && until_seen "Ask for new ones…" 90
}
store_closed() { net ask GET /healthz | grep -q '"locked": *true'; }
# another admin's controller of long standing confirms it: ready at once
reset_confirmed() {
  echo 950400 > "$W/io/ahead"; sleep 3; reset_asks || return 1; U has "Ready. Set both" && return 1
  net reset confirm | grep -q "^ready" || { say "      not confirmed: $(net reset confirm 2>&1 | tail -1)"; return 1; }
  until_seen "Ready. Set both anew now" 90 && net reset stop | grep -q "^none"
}
reset_waited() { reset_asks || return 1; sleep 65; U has "Ready. Set both" && { say "      ready without waiting"; return 1; }; echo 86460 > "$W/io/ahead"; until_seen "Ready. Set both anew now" 150; }
reset_sets() {
  U tap "Show the new recovery key"; sleep 2; RECOVERY=$(U ls | grep -oE "AGE-SECRET-KEY-[A-Z0-9 -]+" | head -1 | tr -d ' '); [ -n "$RECOVERY" ] || return 1; echo "::add-mask::$RECOVERY"
  OLDPW=$PW; PW=$(openssl rand -hex 8); echo "::add-mask::$PW"
  adb shell input swipe 540 1450 540 450 300; adb shell input swipe 540 1450 540 450 300; sleep 1
  typed 0 "${RECOVERY: -8}" || return 1; adb shell input keyevent 4; sleep 1; typed 1 "$PW" || return 1; adb shell input keyevent 4; sleep 1; typed 2 "$PW" || return 1; adb shell input keyevent 4; sleep 1
  store_closed || { say "      the store is open already: this says nothing about a closed one"; return 1; }
  reach "Set both" -1; until_seen "are in place" 90 && U shot reset-done && { ! store_closed || { say "      both are set, and the store is still closed"; return 1; }; }
}
# (`net` logs in with $PW, the container's own copy of it: given anew)
old_refused() {
  PW=$OLDPW net login 2>/dev/null | grep -q '/login' || { say "      the old password still opens the control page"; return 1; }
  net recover /io/recovery.key "$(openssl rand -hex 8)" >/dev/null && { say "      the old recovery key still counts"; return 1; }
  net login | grep -q '/login' && { say "      the new password does not open it"; return 1; }
  PW2=$(openssl rand -hex 8); echo "::add-mask::$PW2"; net recover "$RECOVERY" "$PW2" >/dev/null || { say "      the new recovery key does not count"; return 1; }
  U tap Close; sleep 2; U tap Overview -1; until_seen "Setup steps" 40
}
# the control node itself is what waits at boot: Kiwi sends its LUKS password from the kit it keeps, on the Wi-Fi, and to that machine's own key only
kit_fetched() { local i; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do grep -q "unlock kit fetched" "$W/fleet/control/audit.jsonl" 2>/dev/null || $P exec kiwi-node grep -q "unlock kit fetched" /fleet/control/audit.jsonl && return 0; sleep 5; done; return 1; }
control_waits() { closed && $P stop -t 1 kiwi-node >/dev/null && opened && until_seen "papaya" 90 && until_seen "Unlock disk" 60; }
unlocked_there() {
  boot_waits || return 1
  control_waits || { say "      Kiwi does not say that it waits"; return 1; }
  U shot kit-waits; [ -z "$($P exec kiwi-boot cat /asked 2>/dev/null)" ] || { say "      asked before anybody pressed Unlock disk"; return 1; }
  U tap "Unlock disk" -1; local b=$SECONDS; until $P exec kiwi-boot test -e /opened; do [ $((SECONDS - b)) -gt 40 ] && { say "      not opened: $($P exec kiwi-boot cat /asked 2>&1 | tail -1)"; return 1; }; sleep 1; done
  say "      opened $((SECONDS - b)) s after the tap, by the command '$($P exec kiwi-boot cat /asked)'"; until_seen "Opened" 30; U shot kit-opened; return 0
}
kit_back() { node $NEW && net login >/dev/null && until_seen "Setup steps" 90; }
# another machine at that address: its key is not the one on record, and it gets nothing
another_key() {
  $P exec kiwi-boot sh -c 'rm -f /etc/ssh/ssh_host_*; ssh-keygen -A >/dev/null' && boot_waits || return 1
  closed && $P stop -t 1 kiwi-node >/dev/null && opened && until_seen "another SSH host key" 90 || { say "      not said"; U has "Unlock disk" && U tap "Unlock disk" -1; sleep 8; $P exec kiwi-boot test -e /asked && return 1; until_seen "another SSH host key" 20 || return 1; }
  U shot kit-other-key; ! $P exec kiwi-boot test -e /asked
}
# with the keyboard open, where a form's Save stands: seen, not judged (which field is first differs with the network's settings)
keyboard() {
  # (the emulator has a keyboard of its own, and shows none on the screen unless told to)
  adb shell settings put secure show_ime_with_hard_keyboard 1
  menu "Network settings"; sleep 2; U edit -1 9 || return 0; sleep 3; U shot keyboard
  say "      keyboard open: $(adb shell dumpsys input_method | grep -o 'mInputShown=[a-z]*' | head -1), Save at $(U ls | grep -E "'Save( and apply)?'" | head -2 | tr '\n' ' ') of $(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)"
  adb shell input keyevent 4; sleep 1; adb shell settings put secure show_ime_with_hard_keyboard 0
}
# the control node says the same for another key, for too many tries and for an age that did not answer: which one it was
why_not_recovery() {
  local listed typed; listed=$($P exec kiwi-node sh -c "grep -A1 '^# recovery' /fleet/secrets.recipients | grep ^age1 | tail -1")
  typed=$(echo "$RECOVERY" | $P exec -i kiwi-node age-keygen -y 2>&1 | tail -1)
  case $typed in "$listed") say "      the key typed is the one on the control node's list";; age1*) say "      the control node's list has another recovery key";; *) say "      age-keygen: ${typed:0:120}";; esac
  # (a folder where the store's link belongs: something made it while the store closed, and no key opens the store any more.
  # Its files' names and times say what; never what is in them)
  $P exec kiwi-node sh -c '[ -L /fleet/secrets ] || { [ -e /fleet/secrets ] && find /fleet/secrets -exec stat -c "%y %U %a %s %n" {} +; }' | head -20 | sed 's/^/      a real folder: /' | tee -a "$W/report.txt"
  $P exec kiwi-node tail -n 12 /fleet/control/audit.jsonl | python3 -c 'import json, sys
for x in sys.stdin:
    try: d = json.loads(x)
    except ValueError: continue
    print("      audit:", *[str(v)[:70] for k, v in d.items() if k in ("at", "time", "when", "user", "action", "what", "address")])' | tee -a "$W/report.txt"
}
forgotten_password() {
  net ask POST /api/store/close '{}' >/dev/null; U tap Overview; sleep 2
  until_seen "Open secret store" 60 || return 1
  U tap "Open secret store"; sleep 2; U tap "Forgot the password?"; sleep 2
  local new; new=$(openssl rand -hex 7); echo "::add-mask::$new"
  typed 0 "$RECOVERY" || return 1; adb shell input keyevent 4; sleep 1; typed 1 "$new" || return 1; adb shell input keyevent 4; sleep 1; typed 2 "$new" || return 1; adb shell input keyevent 4; sleep 1
  U tap "Set password"; sleep 3
  gone_from "New network password" 40 && gone_from "The secret store is closed" 40 || { why_not_recovery; return 1; }
  PW=$new; net login | grep -q '/login' && return 1 || return 0
}

# the network password for emergencies only: opening the store with it is an emergency login, and this phone belongs to nobody yet
who_are_you() {
  net ask POST /api/controllers/password '{"emergency_only": true}' | head -1 | grep -q ^200 || { say "HARNESS Emergency only did not go on"; return 1; }
  net ask POST /api/store/close '{}' >/dev/null; U tap Overview; sleep 2
  until_seen "Open secret store" 60 || return 1
  U tap "Open secret store"; sleep 2; typed 0 "$PW" || return 1; U tap Open
  until_seen "Who are you?" 60 && U shot who-are-you || return 1
  typed 0 mira || return 1; adb shell input keyevent 4; sleep 1; U has "Who are you?" && U tap Next
  gone_from "Who are you?" 40 && gone_from "The secret store is closed" 40 || return 1
  net ask GET /api/emergency-logins | grep -q '"name": *"mira"' || { say "      the login has no name: $(net ask GET /api/emergency-logins | cut -c1-300)"; return 1; }
  net ask POST /api/controllers/password '{"emergency_only": false}' | head -1 | grep -q ^200
}

# a phone with a screen lock, just opened with it, and Kiwi at the new first machine, asking where the lost network's backup is
at_first_machine() {
  adb install "$1" >/dev/null && adb push -q "$W/io/network.tar" /sdcard/Download/fleet-papaya.tar || return 1
  quiet_notes
  adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
  adb shell "locksettings set-pin 1234; input keyevent 223; sleep 1; input keyevent 224; input keyevent 82; sleep 2; input text 1234; input keyevent 66" >/dev/null; sleep 3
  adb shell monkey -p io.github.derlocke_ng.kiwi -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; until_seen "Start a new network" 40 || return 1
  reach "Start a new network"; sleep 2; U shot restore-start; reach "Restore a network"; sleep 2
  U edit 0 ""; adb shell "input keyevent 123; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do input keyevent 67; done"; adb shell input text "$N:8743"; adb shell input keyevent 4; sleep 1
  U tap Connect; until_seen "Is it this machine?" 30 || return 1
  U tap Same; until_seen "Where is its network backup?" 30 && U shot restore-where
}
# from a file, a wrong recovery key first
restore() {
  local key wrong new code; key=$(cat "$W/io/recovery.key"); new=$(openssl rand -hex 7); code=$(setup_code)
  wrong=$($P exec kiwi-node python3 -c "from kiwiserver import store; print(store.keygen(False)[0])"); echo "::add-mask::$key"; echo "::add-mask::$new"
  at_first_machine "$1" || return 1
  U tap "A file"; until_seen "Choose…" 30 || return 1
  U tap "Choose…"; sleep 4; U tap "[Show roots]"; sleep 2; U tap Downloads; sleep 3; U shot restore-choose; U tap fleet-papaya.tar; until_seen "Setup code" 20 && U has fleet-papaya.tar || return 1
  U edit 0 "$code"; adb shell input keyevent 4; sleep 1; U tap Type; sleep 1; U edit 1 "$wrong"; adb shell input keyevent 4; sleep 1; reach Next; sleep 3
  U edit 1 "$new"; adb shell input keyevent 4; sleep 1; U edit 2 "$new"; adb shell input keyevent 4; sleep 1; reach "Restore network"
  until_seen "does not open this network backup" 40 || return 1
  say "      a wrong recovery key: said beside its field"
  U tap Change -1; sleep 1; typed 1 "$key" || return 1; adb shell input keyevent 4; sleep 1; reach Next; sleep 3
  reach "Restore network"; back_again "$new"
}
# the network is back, and this phone waits for its person
back_again() {
  local new=$1; RESTORED_PW=$new; until_seen "Waiting for an admin" 90 || return 1
  # its backup names nobody's controllers, so no phone is an admin by it: the page says so, with the new network password
  say "      the network is back, and Kiwi waits for its person"; U shot restore-person
  # its page has no name yet: at the machine's address, by the certificate the phone compared, inside Kiwi (it left for the browser until 31 Dec 2026)
  U tap "Open control page"; page_says "Network password" 40 || { say "      its page does not open in Kiwi: $(U page | cut -c1-200)"; return 1; }
  U tap "[Close]"; until_seen "Waiting for an admin" 20 || return 1
  PW=$new net all_admins >/dev/null
  until_seen "Restored from a network backup" 90 && U shot restore-back || return 1
  U tap Machines; sleep 5; U shot restore-machines; U has cobbler && U has papaya
}
# the network this phone restored has accounts by now and its control node restarted: one tap opens the store with the phone's own key. Until
# 31 Dec 2026 a phone that made or restored its network had no id of the store, and refused what it was handed.
one_tap() {
  local at='import json, ssl, urllib.request as u; print(json.load(u.urlopen("https://127.0.0.1:8743/healthz", context=ssl._create_unverified_context()))["locked"])'
  accounts_now mira || { say "HARNESS the network did not change to accounts"; return 1; }
  [ "$($P exec kiwi-node python3 -c "$at")" = True ] || { say "HARNESS its store is not closed"; return 1; }
  # (a first machine makes its page's certificate anew at each start: compared once more, right after an unlock)
  adb shell am force-stop $PKG; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; until_seen Unlock 40 || return 1
  U tap Unlock -1; pin_given; until_seen "Compare its certificate again" 40 || return 1
  U tap "Compare its certificate again"; until_seen "Is it this machine?" 20 && U is Same || return 1
  U tap Same -1; sleep 4; U has "Open secret store" || { U is Unlock && { U tap Unlock -1; pin_given; }; }
  until_seen "Open secret store" 60 && U shot tap-closed || return 1
  U tap "Open secret store"; gone_from "The secret store is closed" 40; U shot tap-open
  [ "$($P exec kiwi-node python3 -c "$at")" = False ] || { say "      the store is closed still"; return 1; }
  say "      the store is open, by this phone's own key"
}
# the phone's own screen lock asked for: its PIN
pin_given() { sleep 3; U has PIN && adb shell "input text 1234; input keyevent 66"; sleep 4; }
# the phone without any network for a while, while the machine restores: Kiwi asks on, and is in
cut_off_meanwhile() {
  sleep 3; adb shell "svc wifi disable; svc data disable"
  until_seen "Connection lost" 40 || { adb shell "svc wifi enable; svc data enable"; return 1; }
  U shot restore-cut; sleep 5; adb shell "svc wifi enable; svc data enable"
  say "      the phone lost its network while the machine restored, and has it again"
}
# another recovery key of the same kind, as typed from the wrong paper
wrong_key() { local k; k=$($P exec kiwi-node python3 -c "from kiwiserver import store; print(store.keygen(open('/io/recovery.key').read().startswith('AGE-SECRET-KEY-PQ'))[0])"); echo "::add-mask::$k" >&2; echo "$k"; }
# the recovery key: the last field of the form, folded away again once one is in
key_typed() { adb shell input swipe 540 1450 540 450 300; sleep 1; U tap "$1" -1; sleep 1; typed -1 "$2" || return 1; adb shell input keyevent 4; sleep 1; }
# (the whole word only: "Next" is in "Nextcloud" too, one of the examples in this form)
next_page() { local i; for i in 1 2 3 4; do U is Next && { U tap Next; return; }; adb shell input swipe 540 1450 540 450 300; sleep 1; done; say "      no Next on the screen"; return 1; }
# (the form's first fields may be off the screen)
to_top() { adb shell input swipe 540 700 540 1700 300; sleep 1; }
# from the offsite storage, over SFTP (its host key compared with the storage's own) or WebDAV: a wrong password of the storage and a wrong
# recovery key are told apart, then the right ones, and the phone without any network in the middle
restore_offsite() {
  local new code storage=$2 url=$3 key; new=$(openssl rand -hex 7); code=$(setup_code); key=$(cat "$W/io/recovery.key"); echo "::add-mask::$new"; echo "::add-mask::$key"
  at_first_machine "$1" || return 1
  U tap "Offsite storage"; until_seen "Offsite URL" 30 || return 1
  local i=0 what; for what in "$code" "$url" u1 not-the-password; do typed $i "$what" || return 1; adb shell input keyevent 4; sleep 1; i=$((i + 1)); done
  key_typed Type "$(wrong_key)" || return 1; next_page
  if [[ "$url" = sftp:* ]]; then
    until_seen "Same server?" 40 && U shot restore-host-key && U has "$(host_key)" || return 1
    # (nobody logged in there yet, whatever was typed)
    $P exec kiwi-store sh -c 'grep -c "assword" /sshd.log' | grep -qx 0 || { say "      a login was tried before the host key was compared"; return 1; }
    say "      the storage's own host key is the one Kiwi shows, and no password went there yet"
    U tap Same; sleep 2
  fi
  until_seen "New network password" 20; typed 1 "$new" || return 1; adb shell input keyevent 4; sleep 1; typed 2 "$new" || return 1; adb shell input keyevent 4; sleep 1
  # (kiwi-server before 2.456.0 says "Connection closed" to a wrong password over SFTP: its own fault, found here on 31 Dec 2026)
  what="does not take that user name and password"; [[ "$url $NEW" = "sftp:"*" 2.45"[45].* ]] && what="Connection closed"
  reach "Restore network"; until_seen "$what" 60 && U shot restore-wrong-login || return 1
  say "      a wrong password of the storage: \"$what\""
  to_top; typed 3 "$storage" || return 1; adb shell input keyevent 4; sleep 1; next_page; sleep 2
  reach "Restore network"; until_seen "does not open the network backup" 60 && U shot restore-wrong-key || return 1
  say "      a wrong recovery key: said"
  key_typed Change "$key" || return 1; next_page; sleep 2
  reach "Restore network"; cut_off_meanwhile && back_again "$new"
}
# from another machine of the network, which its recovery key lets in together with the last network password, and with neither alone
restore_machine() {
  local code key; code=$(setup_code); key=$(cat "$W/io/recovery.key"); echo "::add-mask::$key"
  at_first_machine "$1" || return 1
  U tap "Another machine"; until_seen "Machine's address" 30 || return 1
  typed 0 "$code" || return 1; adb shell input keyevent 4; sleep 1; typed 1 "$STORE" || return 1; adb shell input keyevent 4; sleep 1
  key_typed Type "$key" || return 1; U shot restore-machine; next_page; sleep 2
  reach "Restore network"; until_seen "Type the last network password too" 60 && U shot restore-machine-password || return 1
  say "      the recovery key alone: the machine asks for the network password too"
  to_top; typed 2 not-the-password || return 1; adb shell input keyevent 4; sleep 1; next_page; sleep 2
  reach "Restore network"; until_seen "does not let this recovery key and this password in" 60 || return 1
  say "      a wrong network password: said"
  to_top; typed 2 "$PW" || return 1; adb shell input keyevent 4; sleep 1; key_typed Change "$(wrong_key)" || return 1; next_page; sleep 2
  reach "Restore network"; until_seen "does not let this recovery key and this password in" 60 || return 1
  say "      a wrong recovery key: said"
  key_typed Change "$key" || return 1; next_page; sleep 2
  # (the network password stays: it is the one that opens the page afterwards)
  reach "Restore network"; cut_off_meanwhile && back_again "$PW"
}
# the controller laptop-2 is in the backup, and is left out as one that was removed since
restored_publish() { U tap Overview; sleep 2; reach "Publish network"; sleep 2; U tap laptop-2; sleep 1; U shot restore-publish; U tap Publish; gone_from "Restored from a network backup" 40 && U shot restore-published && ! net ask GET /api/me >/dev/null 2>&1; }

adb shell cmd uimode night yes >/dev/null
adb shell settings put global hide_error_dialogs 1       # the launcher of a busy emulator "is not responding", over Kiwi
if [[ "$2" = faults? ]]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  # ten minutes each: in two halves, so each ends well inside the job's time
  if [ "$2" = faults1 ]; then faults silent slow; else faults busy refused wrongca; fi
  ended
fi
# ---- Kiwi's own lock ----
kiwi_opens() { adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; }
# the phone just started: awake, past its PIN, and Kiwi's lock screen really there. A PIN typed too early is lost, and all that
# follows would meet a black screen and be called Kiwi's fault
kiwi_after_start() {
  local i; for i in 1 2 3 4 5 6 7 8; do
    adb shell "input keyevent 224; sleep 1; wm dismiss-keyguard" >/dev/null 2>&1; sleep 2; U has "Logged in as" && return 0
    adb shell "input text 1234; input keyevent 66"; sleep 4; kiwi_opens; until_seen "Logged in as" 10 && return 0
  done; say "HARNESS the phone did not get past its PIN after the start"; return 1
}
finger() { adb emu finger touch "$1" >/dev/null; sleep 0.6; adb emu finger remove >/dev/null 2>&1; sleep 0.4; }
# finger N on the sensor until Kiwi is open: one touch before Android listens is lost, and its question then waits for the next
finger_opens() { local i; for i in 1 2 3 4 5 6; do finger "$1"; until_seen Overview 6 && return 0; done; return 1; }
prints() { adb shell dumpsys fingerprint | grep -oE '"count":[0-9]+' | head -1; }
# finger N taught to the phone, in Android's own settings
enroll() {
  local before i b; before=$(prints)
  adb shell am start -a android.settings.FINGERPRINT_ENROLL >/dev/null; sleep 4; adb shell "input text 1234; input keyevent 66"; sleep 3
  for i in 1 2 3 4 5; do b=$(U ls | grep -oE "Button '(MORE|I AGREE|AGREE|CONTINUE|NEXT|START|More|I agree|Agree|Continue|Next|Start)'" | head -1 | cut -d"'" -f2); [ -z "$b" ] && break; U tap "$b"; sleep 2; done
  for i in $(seq 20); do finger "$1"; done
  [ "$(prints)" != "$before" ] || { say "HARNESS the phone did not learn finger $1"; return 1; }
  adb shell input keyevent 3; sleep 1
}
with_password() { until_seen "Password or PIN" 30 && typed 0 "$LOCK" && adb shell input keyevent 4 && sleep 1 && U tap Unlock && until_seen Overview 60; }
app_lock() { menu "App lock and notifications"; sleep 1; }
locked_now() { app_lock; reach "Lock now"; until_seen "Logged in as" 20; }
wrong_tries() {
  locked_now || return 1; U shot lock-locked
  local i; for i in 4 3 2 1; do typed 0 000000 || return 1; adb shell input keyevent 4; sleep 1; U tap Unlock; until_seen "Wrong. $i more" 20 || return 1; done
  typed 0 000000 || return 1; adb shell input keyevent 4; sleep 1; U tap Unlock; until_seen "Try again in" 20 && U shot lock-waits || return 1
  # Kiwi ended and opened again: the wait is still there
  adb shell am force-stop $PKG; kiwi_opens; until_seen "Try again in" 20 || return 1
  say "      a closed Kiwi does not end the wait"
  gone_from "Try again in" 45 && with_password
}
with_finger() {
  adb shell locksettings set-pin 1234 >/dev/null; enroll 1 || return 1; kiwi_opens; sleep 2; U has "Password or PIN" && U has "Logged in as" && { with_password || return 1; }
  app_lock; reach "Fingerprint or face"; sleep 3; U shot lock-settings; reach "Lock now"; until_seen "Logged in as" 20 || return 1
  # (turned on and locked at once: offered right away)
  until_seen "Fingerprint or face" 10 && U tap "Fingerprint or face"; sleep 2; finger_opens 1
}
phone_restarts() {
  adb reboot; sleep 5; timeout 240 adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'
  kiwi_after_start || return 1
  until_seen "The phone was restarted" 40 && U shot lock-restarted && ! U has "Fingerprint or face" || return 1
  with_password && locked_now || return 1
  U tap "Fingerprint or face"; sleep 2; finger_opens 1
}
finger_added() {
  enroll 2 || return 1; adb shell am force-stop $PKG; kiwi_opens; sleep 5; U has "Fingerprints changed" || { U has "Fingerprint or face" && U tap "Fingerprint or face"; sleep 2; finger 2; }
  until_seen "Fingerprints changed" 20 && U shot lock-fingers || return 1
  with_password && locked_now || return 1
  U tap "Fingerprint or face"; sleep 2; finger_opens 2
}
screen_lock() {
  # (whatever became of the part before)
  kiwi_opens; sleep 4; U has "Logged in as" && U has "Password or PIN" && { with_password || return 1; }
  app_lock; reach "Android's protection"; until_seen "Use Android's protection?" 10 && U tap Change; sleep 3; reach "Lock now"; until_seen "Logged in as" 20 || return 1
  U has "Password or PIN" && return 1; U shot lock-android
  # (locked a moment ago, and the phone opened a moment before: asked all the same)
  U tap Unlock; sleep 3; U has Overview && { say "      opened without asking"; return 1; }
  finger_opens 1
}
# ---- what a locked Kiwi leaves behind ----
# the card in the list of recent apps: one colour all over, or a picture
card() { adb shell input keyevent 187; sleep 3; U shot "$1"; adb exec-out screencap | python3 -c '
import struct, sys
d = sys.stdin.buffer.read(); w, h = struct.unpack("<II", d[:8]); at = len(d) - w * h * 4
seen = [d[at + (y * w + x) * 4:at + (y * w + x) * 4 + 3] for y in range(h * 25 // 100, h * 55 // 100, 4) for x in range(w * 32 // 100, w * 68 // 100, 4)]
off = sum(max(abs(a - b) for a, b in zip(p, seen[0])) > 6 for p in seen)
print("      the card: %d of %d points of another colour" % (off, len(seen))); sys.exit(off > 0)'; }
no_picture() {
  U tap Machines -1; sleep 3; adb shell input keyevent 3; sleep 2; card recents-open || return 1
  adb shell input keyevent 3; sleep 1; kiwi_opens; sleep 3; locked_now || return 1
  adb shell input keyevent 3; sleep 2; card recents-locked || return 1; adb shell input keyevent 3; sleep 1; kiwi_opens; sleep 2; with_password
}
# what any app gets to paste: the text of a new message
box() { U ls | grep EditText | tail -1; }
# (Android's note on an old app comes when it likes, over the box: taken away until the box is free, twice in a row)
message() {
  local i free=0; adb shell am start -a android.intent.action.SENDTO -d sms:5550100 >/dev/null 2>&1
  for i in $(seq 15); do
    sleep 1; if U has "security and privacy"; then free=0; U tap OK; elif [ -n "$(box)" ]; then free=$((free + 1)); [ $free = 2 ] && break; fi
  done
  adb shell input tap $(box | sed 's/^(\([0-9]*\), \([0-9]*\)).*/\1 \2/'); sleep 1
}
pasted() { message; adb shell input keyevent 279; sleep 2; box | cut -d"'" -f2; adb shell input keyevent $(printf '67 %.0s' $(seq 150)) >/dev/null; }
invite_copied() { menu Controllers; U tap "Add controller"; until_seen "Copy link" 30 || return 1; U tap "Copy link"; sleep 1; }
secret_goes() {
  invite_copied || return 1; pasted | grep -q "join=" || { say "HARNESS nothing was copied"; return 1; }
  kiwi_opens; sleep 3; U tap Close; sleep 2; locked_now || return 1
  pasted | grep -q "join=" && return 1; kiwi_opens; sleep 2; with_password
}
others_stay() {
  invite_copied || return 1; message; adb shell input text milkbread; sleep 1
  local at; at=$(box | sed 's/^([0-9]*, \([0-9]*\)).*/200 \1/'); adb shell input swipe $at $at 900; sleep 1; adb shell input keyevent 278; sleep 1
  pasted | grep -q milkbread || { say "HARNESS the other app copied nothing"; return 1; }
  kiwi_opens; sleep 3; U tap Close; sleep 2; locked_now && pasted | grep -q milkbread
}
# Kiwi v0.1.706 (OLD_APK) with one of the locks it had, updated to this one: it opens, and has the one lock it should
kept_locks() { adb shell run-as $PKG cat files/controller.json | python3 -c 'import json,sys; print(",".join(sorted(json.load(sys.stdin)["locks"])))'; }
flip() { local i y; for i in 1 2 3 4 5; do y=$(U ls | grep -m1 "'$1'" | sed 's/^([0-9]*, \([0-9]*\)).*/\1/'); [ -n "$y" ] && break; adb shell input swipe 540 1450 540 750 300; sleep 1; done; adb shell input tap 980 "$y"; sleep 3; }
updated_lock() {        # KIND, the locks before, the locks after
  adb uninstall $PKG >/dev/null 2>&1; adb install "$OLD_APK" >/dev/null || return 1; quiet_notes
  local link; link=$(net ask POST /api/invite '{}' | grep -oE 'join=[^" ]+' | head -1)
  adb shell "am start -a android.intent.action.VIEW -d 'kiwi://control.papaya.home/#$link' $PKG" >/dev/null; until_seen "Name of this phone" 40 || return 1
  case $1 in password|all) U edit 1 "$LOCK"; adb shell input keyevent 4; sleep 1; U edit 2 "$LOCK"; adb shell input keyevent 4; sleep 1;; esac
  U tap "Join as controller" 1; until_seen "Setup steps" 60 || return 1
  case $1 in finger|all) menu "App lock and notifications"; sleep 1; flip "Fingerprint or face";; esac
  case $1 in finger|all) flip "Screen lock";; esac
  [ "$(kept_locks)" = "$2" ] || { say "HARNESS the older Kiwi has $(kept_locks), not $2"; return 1; }
  adb shell input keyevent 3; sleep 1; adb install -r -d "$APK" >/dev/null || return 1; kiwi_opens
  until_seen "Logged in as" 40; U shot "lock-updated-$1"
  # (what asks nothing typed asks by itself as Kiwi opens)
  case $1 in password|all) with_password || return 1;; *) sleep 3; finger_opens 1 || { U tap Unlock; sleep 3; finger_opens 1; } || return 1;; esac
  sleep 2; say "      $1: $2 before, $(kept_locks) now"; [ "$(kept_locks)" = "$3" ] || return 1
  # and once more, by what it keeps now
  locked_now || return 1
  case $1 in password|all) with_password;; *) U tap Unlock; sleep 3; finger_opens 1;; esac
}
if [ "$2" = lock-update ]; then
  APK=$1; lan_names || exit 1; adb shell locksettings set-pin 1234 >/dev/null; enroll 1 || exit 1
  check "an older Kiwi with a password" updated_lock password password password
  check "an older Kiwi with the screen lock" updated_lock screen screenlock screenlock
  check "an older Kiwi with a fingerprint alone" updated_lock finger biometric screenlock
  check "an older Kiwi with all three" updated_lock all biometric,password,screenlock biometric,password
  ended
fi
if [ "$2" = behind ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "a machine's logins, where Logins… leads" machine_logins
  check "recent apps show nothing of Kiwi" no_picture
  check "what Kiwi copied goes as it locks" secret_goes
  check "what another app copied stays" others_stay
  ended
fi
if [ "$2" = lock ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "wrong tries wait, and the right one opens" wrong_tries
  check "a fingerprint opens Kiwi" with_finger
  check "after a restart the password first, then the finger" phone_restarts
  check "a finger added: the password once" finger_added
  check "the phone's screen lock in its place" screen_lock
  ended
fi
if [ "$2" = rotate ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "Kiwi looks every 15 minutes" looks_begin
  check "a new CA learnt while Kiwi is closed" learns
  check "the rotation's end followed while Kiwi is closed" follows
  check "Kiwi opens after the rotation" opens
  check "a rotation missed as a whole is said, with the way back" missed
  ended
fi
if [ "$2" = renamed ]; then
  JOINS_AT=control.fig.papaya.home; renamed_to $JOINS_AT $JOINS_AT || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "the page's name changed while the phone was off: unlocking is enough" was_off
  check "a closed Kiwi goes along while the former name still answers" goes_along
  check "a closed Kiwi finds the page where the former name is gone" finds_it
  check "a name nobody could guess: Kiwi says that the address is not known" nowhere
  check "typed by hand: a wrong address is refused, the right one taken" typed_by_hand
  check "stopped while the name changed twice, both former ones gone: unlocking is enough" twice_gone
  check "stopped while the name changed twice, its own still served: unlocking is enough" twice_kept
  ended
fi
if [ "$2" = both-lost ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "the phone asks for a new password and recovery key" reset_asks
  check "another controller stops it, and the phone sees that" reset_stopped
  check "with the secret store closed it asks all the same, by its own key" reset_closed
  check "asked again, it is ready after its 24 hours and not before" reset_waited
  check "the phone sets both, and opens the closed store with it" reset_sets
  check "the old ones are refused, the new ones count" old_refused
  check "another admin confirms, and it is ready at once" reset_confirmed
  ended
fi
if [ "$2" = kit ]; then
  export BOOTPW; BOOTPW=$(openssl rand -hex 12); echo "::add-mask::$BOOTPW"; export W
  lan_names && boot_system || { say "HARNESS no boot system"; exit 1; }
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  check "Kiwi fetches the unlock kit after its login" kit_fetched
  check "the control node waits at boot: unlocked from the phone" unlocked_there
  check "it is back, and Kiwi in" kit_back
  check "another key at that address: no password sent" another_key
  ended
fi
if [ "$2" = add ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  masters && real_master && loads_devices && touch "$W/io/masters" && net master_at $A >/dev/null 2>&1 && node $NEW && net login >/dev/null; master_named; sleep 12
  U has "Open secret store" && store_after_update
  net places && page_on_vpn || harness "the control node got no place on the VPN"
  net ask POST /api/add '{"kind": "vpn", "name": "bens-laptop", "group": "family", "person": "ben"}' | head -1 | grep -q ^200 || harness "bens-laptop was not added"
  WHOSE=$(net ask GET /api/add | grep -o '"ben"' | head -1)
  check "a phone added in Kiwi gets onto the VPN" adds_phone
  $P exec kiwi-node grep -q kiwi-join /fleet/fleet.yaml || harness "the group for the phones' one-time places is gone"
  check "a controller's one QR code made in Kiwi" adds_controller
  check "away from home, a new phone joins by its one QR code" one_code "$1"
  ended
fi
if [ "$2" = linked ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  mango; sleep 3
  check "a linked network's page answers a machine of this one" [ "$(mango_page)" = 200 ]
  check "a linked network's service opens in Kiwi" linked_page
  ended
fi
if [ "$2" = open-backup ]; then
  lan_names && node $NEW && net login >/dev/null && keeps_files || exit 1
  check "the phone joins $NEW" join "$1"
  check "a machine's backup opens, folder by folder" opens_backup
  check "one file of it is in Downloads, whole" one_file
  check "a folder and a file of it come as one ZIP" one_zip
  check "stopped, nothing of it is kept" stopped_film
  check "broken off, it says so and nothing is kept" broken_off
  check "refused while a prune runs, and open again after it" refused_look
  check "no name of a file in it is written down by Kiwi" nothing_kept
  check "Kiwi ended meanwhile: no empty screen" ended_meanwhile
  ended
fi
if [ "$2" = long-lists ]; then
  lan_names && node $NEW && net login >/dev/null && net company && : > "$W/io/many" && node $NEW && net login >/dev/null || exit 1
  takes
  # (60 machines that are off: the daily backup goes through them about now, and a join waits behind it)
  check "the phone joins $NEW" join "$1" "" 240; [ $bad = 0 ] || front_says; takes
  check "a form's Save stands at the foot, and covers nothing that is typed" at_foot
  check "Access rules: switched, searched, switched again, and saved without a loss" rules_kept
  check "a service of 120 is found" services_found
  check "the machines beyond the first 50" fifty_more
  check "a site opens in the map, and closes" map_by_site
  ended
fi
if [ "$2" = second-factor ]; then
  lan_names && real_accounts || exit 1
  # (the emulator's web view, a test build, ends itself over a check of its own, "dangling raw_ptr", in one of five logins; no phone's does)
  adb shell "echo '_ --disable-features=PartitionAllocDanglingPtr' > /data/local/tmp/webview-command-line"
  check "a code nobody requires, new: the phone waits for a yes" waits_first "$1"
  check "a day later: the same login is enough" at_once "$1" 86460
  ended
fi
if [ "$2" = by-login ]; then
  lan_names && node $NEW && net login >/dev/null || exit 1
  check "a new phone uses the network, found by a name" uses "$1"
  check "it joins by a login: a wrong password refused, the right one enough" joins_by_login
  check "another device removes it, and the phone is out and says so" put_out
  ended
fi
if [[ "$2" = rekey* ]]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  masters && real_master && net second $A $B >/dev/null 2>&1 && node $NEW && net login >/dev/null; master_named; sleep 12
  check "the phone on the VPN of both masters" vpn_on
  if [ "$2" = rekey-missed ]; then
    check "away, the only master takes a new key" cut_off
    check "coming home Kiwi hears of it, and follows" home_again
    ended
  fi
  check "a master's new key heard of, out of sight" announced
  check "the new key taken by itself" switched 420
  check "a closed store is no removed phone" closed_store_vpn
  ended
fi
if [ "$2" = idle ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  masters && net second $A $B >/dev/null 2>&1 && node $NEW && net login >/dev/null; sleep 12
  check "the phone on the VPN of both masters" vpn_on
  $P exec kiwi-b ip link set wg0 down
  check "the only master started anew while the phone lay idle: Kiwi opened" idle kiwi 6000
  check "the same, and another app asks while Kiwi stays away" idle other 6000
  $P exec kiwi-b ip link set wg0 up
  check "one of two masters started anew while the phone lay idle" idle two 6000
  ended
fi
if [ "$2" = block ]; then
  lan_names || exit 1
  check "the phone joins $NEW" join "$1"
  U has "Open secret store" && store_after_update
  masters && net second $A $B >/dev/null 2>&1 && node $NEW && net login >/dev/null; sleep 12
  beside 5; [ "$PAST" -gt 50 ] || say "HARNESS without a VPN no ping is seen: $PAST"
  check "the phone on the VPN of both masters" vpn_on
  mute b
  check "a tunnel started again: nothing goes beside it" anew_beside
  check "Android blocks everything without the VPN" block_on
  check "blocked: a tunnel started again, nothing beside it, no moment without one" anew_beside
  unmute b
  check "every master away for five minutes: nothing piles up" gone_long
  ended
fi
if [ "$2" = away-from-home ]; then
  lan_names && node $NEW && net login >/dev/null && net travels && node $NEW && net login >/dev/null || exit 1
  check "the phone joins $NEW" join "$1"
  check "a laptop away from home: On demand, chosen under its Tang server" away_chosen
  check "for 8 hours, on the laptop's own page" away_hours
  check "the public port closed again" away_closed
  ended
fi
if [ "$2" = new-machine ]; then
  lan_names && node $NEW && net login >/dev/null || exit 1
  check "the phone joins $NEW" join "$1"
  check "a node added in Kiwi uses an empty disk" adds_node sorbet
  check "one added with the switch turned off does not" adds_node lychee off None
  ended
fi
if [ "$2" = adopt-key ]; then
  lan_names && node $NEW && net login >/dev/null && KEY1=$(runs_already lime-tree-7) && [ -n "$KEY1" ] || exit 1
  check "the phone joins $NEW" join "$1"
  check "a running machine is taken over once its SSH host key was compared" takes_over lime-tree-7
  ended
fi
if [ "$2" = network-backup ]; then
  lan_names && node $NEW && net login >/dev/null && masters && real_master && net second $A $B >/dev/null 2>&1 && net stores cobbler && node $NEW && net login >/dev/null || exit 1; master_named; sleep 12
  # (it takes the copy, and not the login for other machines beside it: a warning, and the backup is made)
  $P exec kiwi-a mkdir -p /usr/local/sbin/kiwi-last-copy.new
  check "the phone joins $NEW" join "$1"
  check "a network backup stored, with a warning, is done" backs_up ok Done warned
  net stores cobbler cobbler-b && node $NEW && net login >/dev/null; master_named; sleep 12
  check "one that did not reach a machine has failed, and names it" backs_up failed cobbler-b
  ended
fi
if [ "$2" = reset-link ]; then
  # ben is an admin too, and laptop-2 is his; nina never logs in to the control page
  lan_names && real_accounts ben && accounts_sh create nina >/dev/null || exit 1
  adb shell "echo '_ --disable-features=PartitionAllocDanglingPtr' > /data/local/tmp/webview-command-line"
  echo 86460 > "$W/io/idm/later"
  check "mira's phone joins by her login" in_by_login "$1"
  quiet_notes
  check "a reset link for ben, and ben is told" makes_link ben "" true "" 0
  check "one with Tell the person off: only written down" makes_link ben off false "" 0
  check "one for nina, who cannot be reached: said before and after" makes_link nina "" false warned 2
  check "one for mira by somebody else: her closed phone hears of it" hears_of_link
  ended
fi
if [ "$2" = unlock-too ]; then
  lan_names && node $NEW && net login >/dev/null && net waits_disk && node $NEW && net login >/dev/null || exit 1
  check "the phone joins $NEW" join "$1"
  check "Reboot asks with Unlock it too, and it stands on" reboots "" "reboot fig -"
  check "turned off, the disk is left waiting" reboots off "reboot fig no-unlock"
  check "several ticked machines: asked only where one has something to unlock" bar_reboots
  check "Power on asks with the same switch" turned "Power on" "Power on fig?" "Unlock it too" "Power on" "wake fig no-unlock"
  check "Reinstall asks with Restart now, which stands off" turned "Netboot reinstall…" "Reinstall fig over the network?" "Restart now" Reinstall "netboot fig 24 restart"
  ended
fi
if [ "$2" = offboard ]; then
  lan_names && node $NEW && net login >/dev/null && net signs_in && real_accounts && accounts_sh create ben > "$W/io/idm/ben.made" || exit 1
  adb shell "echo '_ --disable-features=PartitionAllocDanglingPtr' > /data/local/tmp/webview-command-line"
  echo 86460 > "$W/io/idm/later"
  check "mira's phone joins by her login" in_by_login "$1"
  check "ben leaves, and a sign-out nobody answered stays due" offboards
  ended
fi
if [ "$2" = restore ]; then
  lan_names && lost || exit 1
  check "a lost network comes back from its backup" restore "$1"
  [ $bad = 0 ] && check "the restored network is published" restored_publish
  [ $bad = 0 ] && check "one tap opens its store once its admins have accounts" one_tap
  ended
fi
if [ "$2" = restore-offsite ]; then
  storage=$(openssl rand -hex 7); echo "::add-mask::$storage"
  # (the storage's copy is made while the network still stands)
  lan_names && net backup && offsite "$storage" && lost || exit 1
  check "a lost network comes back from its offsite storage" restore_offsite "$1" "$storage" "sftp://$STORE/kiwi"
  ended
fi
if [ "$2" = restore-webdav ]; then
  storage=$(openssl rand -hex 7); echo "::add-mask::$storage"
  lan_names && net backup && offsite_dav "$storage" && lost || exit 1
  check "a lost network comes back from its offsite storage over WebDAV" restore_offsite "$1" "$storage" "https://dav.trial/kiwi"
  ended
fi
if [ "$2" = restore-machine ]; then
  lan_names && net backup && keeps_backup && lost || exit 1
  check "a lost network comes back from another machine of it" restore_machine "$1"
  ended
fi
lan_names || exit 1
# what a test build of Kiwi does with storage on the screen's thread, all through the trial (a restart ends adb's log)
( while :; do adb wait-for-device; adb logcat -v brief 'StrictMode:D' '*:S' >> "$W/strict.txt" 2>/dev/null; sleep 2; done ) &
strict=$!
check "the phone joins $OLD" join "$1"
node $NEW; check "updated to $NEW: Kiwi opens the closed store" store_after_update
masters && net second $A $B >/dev/null 2>&1 && node $NEW && net login >/dev/null; sleep 12
check "the phone on the VPN of both masters" vpn_on
check "one name server on every master" name_server
check "full tunnel, the first master dies" lines full 7101 100 down 5
master_back
check "the way back to the first master" lines back 7102 1100 back 2
check "changed to split tunnel" split
check "split tunnel, the first master dies" lines split 7103 100 down 5
master_back; walk
check "still logged in after more than ten minutes" U has Overview
check "every button of the control page leads somewhere" ways
check "a machine's menu: Remove" machine_menu
keyboard
check "a new recovery key" new_recovery_key
check "a forgotten network password" forgotten_password
U has "New network password" && U tap Cancel
check "whose an emergency login was" who_are_you
U has "Who are you?" && U tap Later
check "the spare control node takes over" takeover
check "the VPN is back after an update of Kiwi" updated "$1"
check "the VPN is back after a restart of the phone" restarted
check "Auto-connect turned on" by_itself
check "the VPN is back after a restart, with Auto-connect" restarted
check "a master by name followed to its new address" moved_by_name
check "the VPN up after a start without the master's name" named_late
kill $strict 2>/dev/null
# each violation by the first frame of Kiwi's own in its stack: said, not judged
say "      storage on the screen's thread: $(grep -c 'policy violation' "$W/strict.txt" 2>/dev/null || echo 0) times"
awk '/policy violation/{v=$0; sub(/.*strictmode\./,"",v); sub(/[: ].*/,"",v); seen=0} /at io\.github\.derlocke_ng\.kiwi/ && !seen {f=$0; sub(/.*at /,"",f); print v" "f; seen=1}' "$W/strict.txt" 2>/dev/null \
  | sort | uniq -c | sort -rn | head -12 | while read -r line; do say "        $line"; done
ended
