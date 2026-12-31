#!/bin/bash -e
# phone.sh: the emulator on a GitHub runner, up and past its boot. Needs KVM, WireGuard in the kernel and the Android SDK.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules >/dev/null
sudo udevadm control --reload-rules && sudo udevadm trigger --name-match=kvm
sudo modprobe wireguard
bin=$ANDROID_HOME/cmdline-tools/latest/bin
mkdir -p /tmp/kiwi-trial/avd
export ANDROID_AVD_HOME=/tmp/kiwi-trial/avd   # the two tools look in different places by themselves
(yes || true) | $bin/sdkmanager --licenses >/dev/null
# (a download breaks off now and then, "Error reading Zip content": fetched again, up to four times)
image=system-images/android-36/default/x86_64
for i in 1 2 3 4; do
  timeout 600 $bin/sdkmanager "platform-tools" "emulator" "system-images;android-36;default;x86_64" >/dev/null || true
  [ -x "$ANDROID_HOME/emulator/emulator" ] && [ -x "$ANDROID_HOME/platform-tools/adb" ] && [ -e "$ANDROID_HOME/$image/package.xml" ] && break
  echo "      the emulator's download broke off ($i)"; [ $i = 4 ] && exit 1
  rm -rf "${ANDROID_HOME:?}/.temp"; sleep $((i * 10))
done
echo no | $bin/avdmanager create avd -n k -k "system-images;android-36;default;x86_64" -d pixel_7 --force >/dev/null
# its name server is the throwaway network's own (net.sh, lan_names)
nohup $ANDROID_HOME/emulator/emulator -avd k -no-window -no-audio -no-boot-anim -gpu swangle -no-snapshot -no-metrics \
  -memory 3072 -cores 3 -feature -Vulkan -dns-server 10.89.1.4 > /tmp/kiwi-trial/emulator.log 2>&1 &
sleep 10; kill -0 $! || { cat /tmp/kiwi-trial/emulator.log; exit 1; }
timeout 300 $ANDROID_HOME/platform-tools/adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ] && input keyevent 82 2>/dev/null; do sleep 2; done'
