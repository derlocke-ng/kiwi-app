#!/bin/bash
# run.sh PART APK: one part of the trial on a GitHub runner, from the emulator's start to its summary, which says
# first what went wrong and whose it is: "WRONG" is what Kiwi did wrong, "HARNESS" is the trial itself that tripped, and then
# nothing is said about Kiwi. Either ends red: something that is stuck is to be seen, and repaired.
export W=${W:-/tmp/kiwi-trial}; HERE=$(cd "$(dirname "$0")" && pwd); part=$1; mkdir -p "$W"; report=$W/report.txt
harness() { echo "HARNESS $*" | tee -a "$report"; }
export PATH="$ANDROID_HOME/platform-tools:$PATH" PW; PW=$(openssl rand -hex 6); echo "::add-mask::$PW"
if ! "${PHONE:-$HERE/phone.sh}"; then harness "the emulator did not start"
elif ! bash -e -c '. "$1/net.sh"; [ "$2" = network ] || OLD=$NEW; first' - "$HERE" "$part"; then harness "the network was not made"
else
  timeout -k 30 "${MOST:-45m}" "${TRIAL:-$HERE/trial.sh}" "$2" "$part"; code=$?
  if [ $code = 124 ] || [ $code = 137 ]; then harness "cut off after ${MOST:-45m}"
  elif [ ! -e "$W/ended" ]; then harness "stopped before its end (exit $code)"; fi
fi
count() { grep -c "^$1" "$report"; }
line="$part: $(count 'ok ') ok, $(count WRONG) wrong, harness $(grep -q '^HARNESS' "$report" && echo tripped || echo fine)"
echo "$line"
{ echo "## $line"; grep '^WRONG\|^HARNESS' "$report" | sed 's/^/- /'
  echo; echo '```'; cat "$report"; echo '```'
  # each screen under each fault: its words, the first few
  if [ -s "$W/faults.txt" ]; then echo '<details><summary>Every screen</summary>'; echo; echo '```'
    awk -F"'" '/^== /{printf "\n%s\n  ", $0; n=0; next} NF>2 && n<14 {printf "%s / ", $2; n++}' "$W/faults.txt" | cut -c1-400; echo; echo '```'; echo '</details>'; fi
} >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
# (without a phone adb waits for one for ever)
timeout 60 adb logcat -d -t 3000 > "$W/logcat.txt" 2>/dev/null; docker logs kiwi-node > "$W/node.log" 2>&1
if grep -q '^WRONG\|^HARNESS' "$report"; then echo "::error title=Emulator trial::$line"; exit 1; fi
