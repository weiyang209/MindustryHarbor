#!/bin/bash
set -euo pipefail
umask 077
test -r /sys/class/net/lo/flags
for iface in /sys/class/net/*/flags; do
    [ "$iface" = /sys/class/net/lo/flags ] && continue
    flags=$(cat "$iface")
    test $((flags & 1)) -eq 0
done
cd /srv/hold
out=/logs/verifier
test ! -e "$out/reward.txt"
test ! -L receipt && test -d receipt
test "$(find receipt -mindepth 1 -maxdepth 1 -printf x)" = xxxxxxx
for f in commands frames states final build.sha256 engine-host manifest; do
  test ! -L "receipt/$f" && test -f "receipt/$f"
  test "$(stat -c %s "receipt/$f")" -lt 67108864
done
(cd receipt && sha256sum commands frames states final build.sha256 engine-host | cmp - manifest)
cmp /opt/hold/build.sha256 receipt/build.sha256
test "$(cat receipt/engine-host)" != "$(cat /proc/sys/kernel/hostname)"
test "$(wc -l < receipt/commands)" -le 481
mkdir -p "$out"
cp receipt/{commands,frames,states,final,manifest,engine-host,build.sha256} "$out/"
cat /proc/sys/kernel/hostname > "$out/verifier-host"
test ! -e result
runuser -u keeper -- /opt/hold/launch replay /srv/hold/result < receipt/commands > "$out/replay.log"
different=0
for f in commands frames states final; do
  if ! cmp "receipt/$f" "result/$f"; then
    cp "result/$f" "$out/replay.$f"
    echo "Independent engine mismatch in $f" >&2
    different=1
  fi
done
test "$different" = 0 || exit 2
/opt/java/openjdk/bin/java -Xmx64m -cp /opt/hold/classes Grading result/states result/final > "$out/breakdown.json"
reward=$(sed -nE 's/^END .* reward=([01]\.[0-9]{6})$/\1/p' result/final)
[[ "$reward" =~ ^(0\.[0-9]{6}|1\.000000)$ ]]
cat result/final
echo "$reward" > "$out/reward.txt"
