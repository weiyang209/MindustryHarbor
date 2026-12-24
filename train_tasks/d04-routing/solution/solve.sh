#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); printf "%s\n" "$battle"; }
send look
# Read the three public unloader filters. Join only the feeder with the missing material.
parts=()
for center in 199 202 215 218; do
    filters=()
    for x in $((center-1)) "$center" $((center+1)); do
        send "inspect $x 102"
        [[ $battle =~ filter=([a-z]+) ]]
        filters+=("${BASH_REMATCH[1]}")
    done
    if [[ ${filters[0]} != "${filters[1]}" && ${filters[2]} == "${filters[1]}" ]]; then
        x=$((center-1))
    elif [[ ${filters[2]} != "${filters[1]}" && ${filters[0]} == "${filters[1]}" ]]; then
        x=$((center+1))
    else
        exit 1
    fi
    parts+=('{"op":"build","x":'"$x"',"y":101,"block":"duct","rot":3}')
done
IFS=,
send "step [${parts[*]}]"
unset IFS
grep -Eq '^tank-refabricator@202,99 .*h2=0 product=null' <<< "$battle"
send 'step [{"op":"build","x":202,"y":97,"block":"reinforced-conduit","rot":1}]'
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
send 'step []'
send 'step []'
grep -Eq "^raid1 incoming=" <<< "$battle"
send 'step [{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid2 incoming=" <<< "$battle"
send 'step [{"op":"move","x":223,"y":96,"units":[1,2,3,4,5,6,7,8]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid3 incoming=" <<< "$battle"
send 'step [{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid4 incoming=" <<< "$battle"
send 'step [{"op":"move","x":223,"y":96,"units":[1,2,3,4,5,6,7,8]}]'
send 'step []'
send 'step []'
