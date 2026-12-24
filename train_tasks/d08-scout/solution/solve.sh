#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); echo "$battle"; }
send look
send 'step [{"op":"move","units":[1],"x":75,"y":192},{"op":"move","units":[2],"x":180,"y":192},{"op":"move","units":[3],"x":223,"y":162}]'
send 'step []'
now=$(grep "^visible " <<< "$battle")
[[ "$now" =~ core-bastion@([0-9]+),([0-9]+)[[:space:]]hp=4500 ]]
x=${BASH_REMATCH[1]}; y=${BASH_REMATCH[2]}
send 'step [{"op":"move","units":[4,5,6,7,8,9,10,11],"x":'"$x"',"y":'"$y"'}]'
send 'step [{"op":"move","units":[12,13,14,15,16,17,18,19,20],"x":185,"y":85}]'
send 'step [{"op":"move","units":[1],"x":101,"y":240},{"op":"move","units":[2],"x":149,"y":247},{"op":"move","units":[3],"x":260,"y":217}]'
send 'step []'
send 'step [{"op":"move","units":[12,13,14,15,16,17,18,19,20],"x":197,"y":87},{"op":"move","units":[1],"x":63,"y":285},{"op":"move","units":[2],"x":143,"y":285},{"op":"move","units":[3],"x":242,"y":285}]'
send 'step [{"op":"move","units":[4,5,6,7,8,9,10,11],"x":158,"y":253}]'
send 'step []'
now=$(grep "^visible " <<< "$battle")
[[ "$now" =~ core-bastion@([0-9]+),([0-9]+)[[:space:]]hp=4500 ]]
x=${BASH_REMATCH[1]}; y=${BASH_REMATCH[2]}
send 'step [{"op":"move","units":[4,5,6,7,8,9,10,11],"x":'"$x"',"y":'"$y"'},{"op":"move","units":[12,13,14,15,16,17,18,19,20],"x":235,"y":94}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1],"x":105,"y":246},{"op":"move","units":[2],"x":143,"y":267},{"op":"move","units":[3],"x":247,"y":265},{"op":"move","units":[4,5,6,7,8,9,10,11],"x":148,"y":255},{"op":"move","units":[12,13,14,15,16,17,18,19,20],"x":223,"y":90}]'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11],"x":125,"y":182}]'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11],"x":161,"y":92}]'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20],"x":185,"y":97}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20],"x":196,"y":92}]'
send 'step []'
send 'step []'
send 'step [{"op":"move","units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20],"x":235,"y":82}]'
send 'step []'
send 'step []'
