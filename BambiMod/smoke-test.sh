#!/usr/bin/env bash
# Starts a real dedicated server, waits for the house and for Bambi, then stops.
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
  grep -qE "house was built|No meadow|structure file is missing" server.log && break
  kill -0 $pid 2>/dev/null || break
  sleep 2
done
sleep 5
read -r x z <<< "$(sed -n 's/.*house was built at BlockPos{x=\(-\?[0-9]*\), y=-\?[0-9]*, z=\(-\?[0-9]*\)}.*/\1 \2/p' server.log | head -1)"
echo "forceload add $x $z $((x + 13)) $((z + 13))" >&3
for _ in $(seq 1 30); do
  grep -q "Bambi moved in" server.log && break
  sleep 2
done
for h in hunter_archer hunter_trapper hunter_boss; do
  echo "summon bambimod:$h $x 120 $z" >&3
done
echo "bambi base" >&3
sleep 15
echo "stop" >&3
exec 3>&-
wait $pid
rm cmd
grep -iE "bambi|exception|error|Done \(" server.log | head -60
[ "$(grep -c "Summoned new" server.log)" -eq 3 ] && grep -q "house was built" server.log && grep -q "Bambi moved in" server.log && grep -q "hunter camp built" server.log && ! grep -qE "Exception|/FATAL\]" server.log
