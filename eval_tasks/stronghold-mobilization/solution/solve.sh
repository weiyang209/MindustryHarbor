#!/bin/bash
# Reviewer-only. Play entirely through game. All IDs come from current reports.
set -euo pipefail
strategy=oracle
report=$(game look)
echo "$report"
game view 391 488
send_group() {
    local arm="$1" x="$2" y="$3" op=move ids
    ids=$(awk -v arm="$arm" '/^friendly /{sep="";for(i=3;i<=NF;i++){
        split($i,u,/[:@]/)
        if((arm=="air" && u[2]=="avert")||(arm=="ground" && u[2]~/^(stell|merui|locus|cleroi)$/)){
            printf "%s%s",sep,u[1];sep=","
        }
    }}' <<< "$report")
    if [[ -z "$ids" ]]; then return; fi
    if [[ "$arm" == ground && $i -ge $start ]] && grep -q "^visible .*@$x,$y " <<< "$report"; then op=attack; fi
    add "$(printf '{"op":"%s","units":[%s],"x":%s,"y":%s}' "$op" "$ids" "$x" "$y")"
}
add(){ if [[ -n "$plan" ]]; then plan+=,; fi; plan+="$1"; }
build(){ add "$(printf '{"op":"build","block":"%s","x":%s,"y":%s,"rot":%s}' "$1" "$2" "$3" "$4")"; }
fly(){ add "$(printf '{"op":"fly","x":%s,"y":%s}' "$1" "$2")"; }
restore(){
    local tile
    tile=$(game inspect "$2" "$3")
    echo "$tile"
    if [[ "$tile" != *"$1@"* && "$tile" != "unobserved" ]]; then build "$@"; fi
}
start=55
for ((i=0;i<75;i++)); do
    plan=
    case "$i" in
        0) fly 397 488;;
        1) for x in 381 383 384 386 390 392 393 395; do build duct "$x" 490 3; done
           if [[ "$strategy" != supply ]]; then
               build reinforced-conduit 403 478 1
               build reinforced-conduit 401 486 2
           fi;;
        2) if [[ "$strategy" == supply ]]; then game submit; exit 0; fi
           fly 420 488;;
        3) build turbine-condenser 430 484 0
           build beam-node 415 484 0
           build beam-node 422 484 0;;
        5) game inspect 407 470; game inspect 407 473; game inspect 394 486; fly 382 514;;
        8) send_group ground 412 475;;
        12) send_group ground 398 495;;
        14) send_group ground 389 504;;
        18) game view 401 488; game inspect 407 470;;
        23) send_group ground 414 473;;
        27) send_group ground 401 490;;
        28) send_group ground 391 504;;
        32) send_group ground 417 481; fly 403 480;;
        33) restore vent-condenser 407 470 0; restore reinforced-conduit 403 478 1; restore reinforced-conduit 401 486 2;;
        35) fly 382 514;;
        44) game inspect 407 470; game inspect 394 488; game inspect 385 488
            if [[ "$strategy" == defend ]]; then game submit; exit 0; fi;;
    esac
    # Close on the western objective only while the battlefield report confirms it.
    if (( i>=start+12 )) && grep -q '^visible .*core-bastion@335,296 ' <<< "$report"; then
        send_group ground 335 296
    else
    case "$((i-start))" in
        0) send_group ground 379 392;;
        4) send_group ground 367 379;;
        5) send_group ground 357 373;;
        6) send_group ground 357 359;;
        7) send_group ground 357 353;;
        8) send_group ground 357 350;;
        9) send_group ground 357 347;;
        10) send_group ground 351 342;;
        12) send_group ground 330 319;;
        14) send_group ground 325 304;;
        15) send_group ground 335 296;;
    esac
    fi
    case "$i" in
        68) send_group air 540 479;;
        70) send_group air 519 389;;
    esac
    report=$(game step "[$plan]")
    echo "$report"
    if grep -q '^END ' <<< "$report"; then exit 0; fi
done
exit 1
