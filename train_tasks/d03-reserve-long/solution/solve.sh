#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); printf "%s\n" "$battle"; }
send look
send 'step [{"op":"move","x":143,"y":304,"units":[1,2,3,4]},{"op":"move","x":183,"y":211,"units":[5,6,7,8,9,10,11,12]},{"op":"move","x":193,"y":90,"units":[13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step [{"op":"move","x":143,"y":304,"units":[5,6,7,8,9,10,11,12]},{"op":"move","x":222,"y":94,"units":[13,14,15,16,17,18,19,20,21,22,23,24]}]'
grep -Fq "enemy_reserve=NORTH strength=7" <<< "$battle"
send 'step [{"op":"move","x":143,"y":304,"units":[21,22,23,24]}]'
send 'step []'
grep -Fq "window_damage=[4500, 3730]" <<< "$battle"
grep -Eq "^raid2 incoming=3 .*cleared=3" <<< "$battle"
send 'step [{"op":"move","x":222,"y":94,"units":[21,22]}]'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid3 incoming=.*gate=165,90 " <<< "$battle"
send 'step [{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid4 incoming=.*gate=231,98 " <<< "$battle"
send 'step [{"op":"move","x":223,"y":96,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid5 incoming=.*gate=70,175 " <<< "$battle"
send 'step [{"op":"move","x":73,"y":176,"units":[14,15,16,17,18]},{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
grep -Eq "^raid6 incoming=.*gate=165,90 " <<< "$battle"
send 'step [{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
grep -Eq "^raid7 incoming=.*gate=242,235 " <<< "$battle"
send 'step [{"op":"move","x":245,"y":236,"units":[14,15,16,17,18]},{"op":"move","x":220,"y":94,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step []'
grep -Eq "^raid8 incoming=.*gate=231,98 " <<< "$battle"
send 'step [{"op":"move","x":220,"y":94,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step []'
case "$(grep "^raid9 " <<< "$battle")" in
  *"gate=165,90 "*) send 'step [{"op":"move","x":192,"y":90,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]' ;;
  *"gate=231,98 "*) send 'step [{"op":"move","x":220,"y":94,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]' ;;
  *) exit 1 ;;
esac
send 'step []'
send 'step []'
