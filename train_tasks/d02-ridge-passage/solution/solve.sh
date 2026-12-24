#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); printf "%s\n" "$battle"; }
send look
# The announced eastern ambush determines who takes the western pass.
grep -Fq 'intercept=80,298' <<< "$battle"
send 'step [{"op":"move","x":43,"y":317,"units":[1,2,3,4,5,6,7,8,9,10]},{"op":"move","x":83,"y":312,"units":[11,12,13,14,15,16,17,18,19,20]}]'
grep -Fq 'anthicus@80,298' <<< "$battle"
send 'step [{"op":"move","x":33,"y":293,"units":[1,2,3,4,5,6,7,8,9,10]},{"op":"move","x":79,"y":295,"units":[11,12,13,14,15,16,17,18,19,20]}]'
send 'step [{"op":"move","x":56,"y":256,"units":[1,2,3,4,5,6,7,8,9,10]}]'
send 'step []'
send 'step [{"op":"move","x":56,"y":256,"units":[11,12,13,14,15,16,17,18,19,20]}]'
send 'step []'
send 'step []'
send 'step []'
# Regroup after fighting in the fort, then clear the ridge.
grep -Fq 'peak=10+5' <<< "$battle"
send 'step [{"op":"move","x":36,"y":295,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20]}]'
send 'step [{"op":"move","x":45,"y":320,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20]}]'
send 'step [{"op":"move","x":74,"y":346,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20]}]'
send 'step []'
send 'step [{"op":"move","x":87,"y":374,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20]}]'
send 'step []'
# Use the published raid entrance, never a verifier field.
case "$battle" in
  *"raid1@104,409"*) x=99; y=396 ;;
  *"raid1@54,333"*) x=72; y=352 ;;
  *) exit 1 ;;
esac
send 'step [{"op":"move","x":'"$x"',"y":'"$y"',"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22]}]'
send 'step []'
send 'step []'
send 'step [{"op":"move","x":'"$x"',"y":'"$y"',"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23]}]'
send 'step []'
send 'step []'
send 'step [{"op":"move","x":89,"y":378,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23]}]'
send 'step []'
send 'step [{"op":"move","x":91,"y":383,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step [{"op":"move","x":90,"y":379,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
# Use the published raid entrance, never a verifier field.
case "$battle" in
  *"raid2@104,409"*) x=99; y=396 ;;
  *"raid2@54,333"*) x=72; y=352 ;;
  *) exit 1 ;;
esac
send 'step [{"op":"move","x":'"$x"',"y":'"$y"',"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
send 'step []'
send 'step []'
send 'step [{"op":"move","x":'"$x"',"y":'"$y"',"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24]}]'
