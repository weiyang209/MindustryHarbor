#!/bin/bash
set -euo pipefail
send(){ battle=$(game "$1"); printf '%s\n' "$battle"; }
# Launch two attacks. Keep one aircraft free for the trial signals.
send look
send 'step [{"op":"move","x":143,"y":304,"units":[1,2,3,4,5]},{"op":"move","x":183,"y":211,"units":[6,7,8,9,10,11,12,13,14,15,16]},{"op":"move","x":208,"y":91,"units":[17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36,37,38]}]'
send 'step [{"op":"move","x":83,"y":24,"units":[39]}]'
send 'step []'
send 'step [{"op":"move","x":126,"y":24,"units":[39]}]'
send 'step [{"op":"move","x":143,"y":304,"units":[6,7,8,9,10,11,12,13,14,15,16]}]'
send 'step [{"op":"move","x":169,"y":24,"units":[39]}]'
send 'step []'
send 'step [{"op":"move","x":212,"y":24,"units":[39]}]'
send 'step [{"op":"move","x":208,"y":92,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16]}]'
send 'step []'
expect=(0000 1000 0100 0010 0001)
for j in {0..4};do
    re="probe$((j+1)) signal=${expect[j]} entry=([WN]) "
    [[ "$battle" =~ $re ]]
    if [[ "${BASH_REMATCH[1]}" == N ]];then route[j]=1;else route[j]=0;fi
done
for k in {1..6};do
    re="strike$k signal=([01]{4}) entry=[?] "
    [[ "$battle" =~ $re ]]
    code=${BASH_REMATCH[1]}
    side=${route[0]}
    for j in {0..3};do
        if [[ "${code:j:1}" == 1 ]];then
            side=$((side ^ route[0] ^ route[j+1]))
        fi
    done
    # Choose one formation for the campaign from the first predicted lane.
    if ((k==1));then opening=$side;fi
    case "$opening-$side" in
        0-0) send 'step [{"op":"move","x":88,"y":88,"units":[17,18,19,20,21,22,23,24,25,26,27]},{"op":"move","x":106,"y":88,"units":[28,29,30,31,32,33,34]},{"op":"move","x":97,"y":88,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16]}]' ;;
        0-1) send 'step [{"op":"move","x":254,"y":211,"units":[17,18,19,20,21,22,23,24,25,26,27]},{"op":"move","x":248,"y":193,"units":[28,29,30,31,32,33,34]},{"op":"move","x":251,"y":202,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16]}]' ;;
        1-0) send 'step [{"op":"move","x":75,"y":88,"units":[17,18,19,20,21,22,23,24,25,26]},{"op":"move","x":99,"y":88,"units":[27,28,29,30,31,32,33]},{"op":"move","x":87,"y":88,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16]}]' ;;
        1-1) send 'step [{"op":"move","x":258,"y":224,"units":[17,18,19,20,21,22,23,24,25,26]},{"op":"move","x":250,"y":200,"units":[27,28,29,30,31,32,33]},{"op":"move","x":254,"y":212,"units":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16]}]' ;;
    esac
    send 'step []'
    send 'step []'
    if ((k<6)); then send 'step []';fi
done
