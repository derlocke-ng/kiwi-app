#!/bin/bash
# store.sh VERSION [ROUNDS] [--stretch] [--applied]: closes and opens the secret store of a throwaway network again and again, while others write
# (node/rounds.py), against a released kiwi-server. No phone in it. --stretch: the moment between the two halves of the closing made longer.
# How many rounds: 2.449.0 did not open in 3 of 46 stretched ones, so 20 clean rounds may be luck; 100 are none (1 in 1000).
# --applied: the close aimed at the judging of machines that count as applied (another fault, 2.450.0: 4 of 14 with --stretch).
# P=podman where there is no docker. Everything it makes is gone afterwards. Exit 0: every round opened again.
v=${1:?store.sh VERSION [ROUNDS] [--stretch] [--applied]}; n=${2:-20}; here=$(cd "$(dirname "$0")" && pwd)
export OLD=$v NEW=$v W; W=$(mktemp -d); PW=$(openssl rand -hex 6); export PW; . "$here/net.sh"
gone() { $P rm -f kiwi-node >/dev/null 2>&1; $P network rm kiwi-trial >/dev/null 2>&1; rm -rf "$W" 2>/dev/null || $P unshare rm -rf "$W"; }
trap gone EXIT
first >/dev/null 2>"$W/err" || { echo "store.sh: the network was not made"; tail -3 "$W/err"; exit 2; }
case " $* " in *" --stretch "*) touch "$W/io/stretch"
  case " $* " in *" --applied "*) $P exec -u 0 kiwi-node python3 /io/slowjudge.py || exit 2;; esac;; esac
$P exec -e PW="$PW" kiwi-node python3 /io/rounds.py "$n" $(case " $* " in *" --applied "*) echo --applied;; esac)
