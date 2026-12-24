#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); printf "%s\n" "$battle"; }
send look
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid1 incoming=" <<< "$battle"
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14],"x":99,"y":59}]'
send 'step []'
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14],"x":112,"y":57}]'
send 'step []'
send 'step [{"op":"move","units":[15,16,17],"x":248,"y":459}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid2 incoming=" <<< "$battle"
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14],"x":151,"y":56}]'
send 'step [{"op":"move","units":[1,2,3,4,5],"x":248,"y":484}]'
# Only issue focus orders with shared line of sight.
if grep -Eq "^visible .*core-citadel@248,484 hp=" <<< "$battle"; then
  send 'step [{"op":"attack","units":[1,2,3,4,5],"x":248,"y":484},{"op":"attack","units":[15,16,17],"x":248,"y":484}]'
else
  send 'step []'
fi
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14],"x":136,"y":56}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid3 incoming=" <<< "$battle"
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14],"x":92,"y":66},{"op":"move","units":[18,19,20,21,22],"x":108,"y":59}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22],"x":114,"y":57}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid4 incoming=" <<< "$battle"
send 'step [{"op":"move","units":[6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22],"x":151,"y":56}]'
send 'step []'
send 'step []'
