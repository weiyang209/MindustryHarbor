#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); echo "$battle"; }
send look
send 'step [{"op":"fly","x":89,"y":339},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":66,"y":334}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
grep -q "^lot3 port=C release_s=48 due_s=80" <<< "$battle"
send 'step [{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":297,"y":245}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":248,"y":484}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step [{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":136,"y":517}]'
send 'step []'
send 'step [{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":100,"y":54}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":299,"y":245}]'
send 'step []'
send 'step []'
send 'step [{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52}]'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":88,"y":366}]'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":162,"y":517}]'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":147,"y":54}]'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":132,"y":515}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step [{"op":"fly","x":89,"y":339}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":298,"y":241}]'
send 'step [{"op":"fly","x":162,"y":517}]'
send 'step []'
send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":271,"y":249}]'
send 'step [{"op":"load","x":271,"y":249},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339}]'
send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step []'
# Compare the final two delivery windows before committing to a route.
[[ "$battle" =~ lot23[[:space:]]port=A[[:space:]]release_s=[0-9]+[[:space:]]due_s=([0-9]+) ]]
due_a=${BASH_REMATCH[1]}
[[ "$battle" =~ lot22[[:space:]]port=C[[:space:]]release_s=[0-9]+[[:space:]]due_s=([0-9]+) ]]
due_c=${BASH_REMATCH[1]}
if (( due_a < due_c )); then
  send 'step [{"op":"fly","x":89,"y":339}]'
else
  send 'step [{"op":"fly","x":162,"y":517}]'
fi
if (( due_a < due_c )); then
  send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
else
  send 'step []'
fi
if (( due_a < due_c )); then
  send 'step []'
else
  send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
fi
if (( due_a < due_c )); then
  send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":162,"y":517}]'
else
  send 'step []'
fi
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23],"x":98,"y":55}]'
if (( due_a < due_c )); then
  send 'step [{"op":"load","x":162,"y":517},{"op":"fly","x":124,"y":52}]'
else
  send 'step [{"op":"deliver","x":124,"y":52},{"op":"fly","x":89,"y":339}]'
fi
if (( due_a < due_c )); then
  send 'step []'
else
  send 'step [{"op":"load","x":89,"y":339},{"op":"fly","x":124,"y":52}]'
fi
send 'step []'
send 'step [{"op":"deliver","x":124,"y":52}]'
send 'step []'
send 'step []'
