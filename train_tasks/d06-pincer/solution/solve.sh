#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); echo "$battle"; }
send look
[[ "$battle" =~ 9:precept@([0-9]+),([0-9]+)/ ]]
rear_y=${BASH_REMATCH[2]}
if (( rear_y > 420 )); then
  send 'step [{"op":"move","units":[9,10,11,12,13,14,15,16,17,18],"x":390,"y":330}]'
else
  send 'step [{"op":"move","units":[9,10,11,12,13,14,15,16,17,18],"x":390,"y":330},{"op":"move","units":[1,2,3,4,5,6,7,8],"x":357,"y":350}]'
fi
send 'step []'
send 'step []'
if (( rear_y > 420 )); then
  [[ "$battle" =~ 9:precept@([0-9]+),([0-9]+)/ ]]
  (( BASH_REMATCH[2] <= 370 ))
  send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8],"x":357,"y":350}]'
else
  send 'step []'
fi
send 'step []'
send 'step [{"op":"move","units":[19,20,21,22,23,24,25,26],"x":397,"y":502},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18],"x":335,"y":296}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18],"x":397,"y":502}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30],"x":371,"y":525}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18],"x":397,"y":502},{"op":"move","units":[19,20,21,22,23,24,25,26,27,28,29,30],"x":371,"y":525}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
