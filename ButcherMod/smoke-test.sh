#!/usr/bin/env bash
# Starts a real dedicated server, waits for the cabin, summons the butcher, then stops.
set -u
mkdir -p run
echo "eula=true" > run/eula.txt
printf 'level-seed=%s\nonline-mode=false\npause-when-empty-seconds=-1\n' "$1" > run/server.properties
rm -rf run/world server.log cmd
mkfifo cmd
./gradlew runServer --console=plain < cmd > server.log 2>&1 &
pid=$!
exec 3> cmd
for _ in $(seq 1 240); do
  grep -qE "cabin was built|no cabin in this world|structure file is missing" server.log && break
  kill -0 $pid 2>/dev/null || break
  sleep 2
done
sleep 5
echo "summon horrormod:butcher 0 200 0" >&3
sleep 8
# Keep the cabin's chunks ticking and play the rescue scene.
read -r cx cz <<< "$(sed -n 's/.*cabin was built at BlockPos{x=\(-\?[0-9]*\), y=-\?[0-9]*, z=\(-\?[0-9]*\)}.*/\1 \2/p' server.log | head -1)"
echo "forceload add $cx $cz $((cx + 31)) $((cz + 25))" >&3
sleep 10
echo "butcher bambi rescue" >&3
for _ in $(seq 1 90); do
  grep -q "rescue finished" server.log && break
  sleep 2
done
echo "stop" >&3
exec 3>&-
wait $pid
rm cmd
grep -iE "horrormod|cabin|butcher|exception|error|Done \(" server.log | head -60
echo "--- problems ---"
grep -iE "exception|crash-report|/ERROR\]|/FATAL\]" server.log | head -30
grep -q "cabin was built" server.log && grep -q " 0 uneven columns" server.log && grep -q "Summoned new" server.log && grep -q "rescue finished" server.log && ! grep -qE "Exception|/FATAL\]" server.log
