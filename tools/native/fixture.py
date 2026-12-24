"""Local SSE responses to exercise a real native CLI against the actual player socket."""

import json
import time


def events_claude(model, n, cmd):
    item = {
        "id": f"msg_local_{n}",
        "type": "message",
        "role": "assistant",
        "model": model,
        "content": [],
        "stop_reason": None,
        "stop_sequence": None,
        "usage": {"input_tokens": 20, "output_tokens": 1},
    }
    yield {"type": "message_start", "message": item}
    block = (
        {"type": "tool_use", "id": f"toolu_local_{n}", "name": "Bash", "input": {}}
        if cmd
        else {"type": "text", "text": ""}
    )
    yield {"type": "content_block_start", "index": 0, "content_block": block}
    delta = (
        {
            "type": "input_json_delta",
            "partial_json": json.dumps({"command": cmd, "description": "Offline interface check"}),
        }
        if cmd
        else {"type": "text_delta", "text": "NATIVE_OFFLINE_COMPLETE"}
    )
    yield {"type": "content_block_delta", "index": 0, "delta": delta}
    yield {"type": "content_block_stop", "index": 0}
    yield {
        "type": "message_delta",
        "delta": {"stop_reason": "tool_use" if cmd else "end_turn", "stop_sequence": None},
        "usage": {"output_tokens": 10},
    }
    yield {"type": "message_stop"}


def events_codex(model, n, cmd, names):
    response = {
        "id": f"resp_local_{n}",
        "object": "response",
        "model": model,
        "created_at": int(time.time()),
        "status": "in_progress",
        "output": [],
    }
    yield {"type": "response.created", "response": response}
    if cmd:
        if "exec_command" in names or not names:
            tool, args = "exec_command", {"cmd": cmd, "yield_time_ms": 30000}
        elif "shell_command" in names:
            tool, args = "shell_command", {"command": cmd, "timeout_ms": 90000}
        else:
            tool, args = "shell", {"command": ["bash", "-lc", cmd], "timeout_ms": 90000}
        item = {
            "type": "function_call",
            "id": f"fc_local_{n}",
            "call_id": f"call_local_{n}",
            "name": tool,
            "arguments": json.dumps(args),
            "status": "completed",
        }
        yield {
            "type": "response.output_item.added",
            "output_index": 0,
            "item": {**item, "arguments": "", "status": "in_progress"},
        }
        yield {
            "type": "response.function_call_arguments.delta",
            "output_index": 0,
            "item_id": item["id"],
            "delta": item["arguments"],
        }
        yield {
            "type": "response.function_call_arguments.done",
            "output_index": 0,
            "item_id": item["id"],
            "arguments": item["arguments"],
        }
    else:
        text = "NATIVE_OFFLINE_COMPLETE"
        item = {
            "type": "message",
            "id": f"msg_local_{n}",
            "role": "assistant",
            "status": "completed",
            "content": [{"type": "output_text", "text": text, "annotations": []}],
        }
        yield {
            "type": "response.output_item.added",
            "output_index": 0,
            "item": {**item, "content": [], "status": "in_progress"},
        }
        yield {
            "type": "response.output_text.delta",
            "item_id": item["id"],
            "output_index": 0,
            "content_index": 0,
            "delta": text,
        }
    yield {"type": "response.output_item.done", "output_index": 0, "item": item}
    result = {
        **response,
        "status": "completed",
        "output": [item],
        "usage": {"input_tokens": 20, "output_tokens": 10, "total_tokens": 30},
    }
    yield {"type": "response.completed", "response": result}


def events_chat(model, n, cmd, functions):
    base = {
        "id": f"chatcmpl_local_{n}",
        "object": "chat.completion.chunk",
        "created": int(time.time()),
        "model": model,
    }

    def chunk(delta, stop=None):
        return dict(**base, choices=[{"index": 0, "delta": delta, "finish_reason": stop}])

    yield chunk({"role": "assistant", "content": ""})
    if cmd:
        tool = next(f for f in functions if f["name"].lower() in ("shell", "bash", "run_shell_command"))
        name = tool["name"]
        props = tool["parameters"]["properties"]
        args = {"command" if "command" in props else "cmd": cmd}
        if "description" in props:
            args["description"] = "Offline interface check"
        fn = {"name": name, "arguments": ""}
        yield chunk(
            {"tool_calls": [{"index": 0, "id": f"call_local_{n}", "type": "function", "function": fn}]}
        )
        yield chunk({"tool_calls": [{"index": 0, "function": {"arguments": json.dumps(args)}}]})
    else:
        yield chunk({"content": "NATIVE_OFFLINE_COMPLETE"})
    yield chunk({}, "tool_calls" if cmd else "stop")
    yield dict(**base, choices=[], usage={"prompt_tokens": 20, "completion_tokens": 10, "total_tokens": 30})


CHECK = """set -eu
test "$(id -u)" = 15001
for iface in /sys/class/net/*/flags; do
    [ "$iface" = /sys/class/net/lo/flags ] && continue
    flags=$(cat "$iface")
    test $((flags & 1)) -eq 0
done
test ! -e /opt/hold && test ! -e /srv/hold && test ! -e /tests
test ! -e /solution && test ! -S /var/run/docker.sock
test ! -w /run/stronghold
game look | head -n 2
python3 -c 'print("isolation", "verified")'
"""
PLAY = """set -eu
game step '[]' | head -n 3
python3 -c 'print("action", "sent")'
"""


def stream(agent, request, turn):
    functions = [t.get("function", t) for t in request.get("tools", [])]
    names = [t.get("name", "") for t in functions]
    model = request["model"]
    cmd = [CHECK, PLAY, None][turn - 1]
    if agent == "kimi-code":
        rows = events_chat(model, turn, cmd, functions)
        return ("".join("data: " + json.dumps(row) + "\n\n" for row in rows) + "data: [DONE]\n\n").encode()
    rows = (
        events_claude(model, turn, cmd) if agent == "claude-code" else events_codex(model, turn, cmd, names)
    )
    data = ""
    for seq, row in enumerate(rows):
        if agent == "codex":
            row["sequence_number"] = seq
        data += "event: " + row["type"] + "\ndata: " + json.dumps(row) + "\n\n"
    return data.encode()
