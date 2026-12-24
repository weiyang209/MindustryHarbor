#!/bin/bash
set -euo pipefail
play(){ report=$(game "$1"); printf "%s\n" "$report"; }
play look
play 'step [{"op":"move","x":168,"y":344,"units":[11,12,13,14,15,16,17,18,19,20]},{"op":"move","x":172,"y":399,"units":[21,22]}]'
play 'step []'
play 'step [{"op":"move","x":181,"y":502,"units":[23,24]}]'
play 'step [{"op":"move","x":179,"y":440,"units":[23]}]'
play 'step [{"op":"move","x":181,"y":502,"units":[21,22]}]'
play 'step []'
play 'step [{"op":"move","x":181,"y":502,"units":[23,25]},{"op":"move","x":181,"y":502,"units":[1,2,3,4,5,6]}]'
play 'step [{"op":"move","x":181,"y":502,"units":[7,8,9,10]}]'
play 'step []'
play 'step [{"op":"move","x":175,"y":420,"units":[1,2,3,4,5,6,7,8,9,10,23,24,25,26]}]'
# The forecast for the first combined attack is now available.
case "$report" in
  *"alert=1 main=N "*)
    grep -Fq main=N <<< "$report"
    grep -Fq N@181,362 <<< "$report"
    grep -Fq S@135,244 <<< "$report"
    play 'step [{"op":"move","x":174,"y":389,"units":[11,12,15,16,17,1,2,3,4,5,23,24,25,27]},{"op":"move","x":170,"y":247,"units":[13,14,18,19,20,6,7,8,9,10,26,28]}]'
    play 'step []'
    play 'step []'
    play 'step [{"op":"move","x":174,"y":389,"units":[23,24,25,27,30]},{"op":"move","x":170,"y":247,"units":[26,28,29]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step [{"op":"move","x":166,"y":405,"units":[6,7,8,9,10,30,31,32,33,34]},{"op":"move","x":151,"y":246,"units":[1,2,3,4,5,23,24,25,26,27,28,29]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    grep -Fq main=S <<< "$report"
    grep -Fq N@158,449 <<< "$report"
    grep -Fq S@196,290 <<< "$report"
    play 'step [{"op":"move","x":163,"y":425,"units":[11,12,15,16,17,6,7,8,9,10,30,31,32,33,34]},{"op":"move","x":194,"y":267,"units":[13,14,18,19,20,1,2,3,4,5,23,24,25,26,27,28,29]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    grep -Fq main=HOME <<< "$report"
    grep -Fq HOME@181,337 <<< "$report"
    play 'step [{"op":"move","x":166,"y":344,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36]}]'
    play 'step []'
    play 'step [{"op":"move","x":166,"y":344,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36]}]'
    ;;
  *"alert=1 main=S "*)
    grep -Fq main=S <<< "$report"
    grep -Fq N@181,362 <<< "$report"
    grep -Fq S@135,244 <<< "$report"
    play 'step [{"op":"move","x":174,"y":389,"units":[11,12,15,16,17,6,7,8,9,10]},{"op":"move","x":170,"y":247,"units":[13,14,18,19,20,1,2,3,4,5,23,24,25,26,27,28]}]'
    play 'step []'
    play 'step []'
    play 'step [{"op":"move","x":174,"y":389,"units":[30]},{"op":"move","x":170,"y":247,"units":[23,24,25,26,27,28,29]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step [{"op":"move","x":166,"y":405,"units":[1,2,3,4,5,23,24,25,26,27,28,29]},{"op":"move","x":151,"y":246,"units":[6,7,8,9,10,30,31,32,33,34]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    grep -Fq main=N <<< "$report"
    grep -Fq N@158,449 <<< "$report"
    grep -Fq S@196,290 <<< "$report"
    play 'step [{"op":"move","x":163,"y":425,"units":[11,12,15,16,17,1,2,3,4,5,23,24,25,26,27,28,29]},{"op":"move","x":194,"y":267,"units":[13,14,18,19,20,6,7,8,9,10,30,31,32,33,34]}]'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    play 'step []'
    grep -Fq main=HOME <<< "$report"
    grep -Fq HOME@181,337 <<< "$report"
    play 'step [{"op":"move","x":166,"y":344,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36]}]'
    play 'step []'
    play 'step [{"op":"move","x":166,"y":344,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36]}]'
    ;;
  *) exit 1 ;;
esac
