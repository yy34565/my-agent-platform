#!/usr/bin/env python3
"""Standalone MCP Server over stdio (JSON-RPC 2.0, newline-delimited).

Exposes two tools that do NOT exist in the host Java app, so we can clearly
verify that the model is calling an external MCP server process:
  - mcp_text_stats : text statistics (chars / CJK / words / lines)
  - mcp_fx_convert : currency conversion using built-in reference rates

All logging goes to stderr; stdout is reserved strictly for JSON-RPC frames.
"""
import json
import re
import sys

# Windows 下 Python stdout 默认跟随系统代码页（gbk/cp936），
# 而 MCP Java 客户端按 UTF-8 读取管道，必须强制统一为 UTF-8。
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

SERVER_INFO = {"name": "my-agent-text-mcp", "version": "1.0.0"}
PROTOCOL_VERSION = "2024-11-05"

TOOLS = [
    {
        "name": "mcp_text_stats",
        "description": "统计一段文本的总字符数、汉字数、英文单词数和行数，用于文本校对与分析",
        "inputSchema": {
            "type": "object",
            "properties": {
                "text": {"type": "string", "description": "待统计的原文"}
            },
            "required": ["text"],
        },
    },
    {
        "name": "mcp_fx_convert",
        "description": "按内置参考汇率换算金额，支持 CNY、USD、EUR、JPY 四种货币",
        "inputSchema": {
            "type": "object",
            "properties": {
                "amount": {"type": "number", "description": "待换算的金额"},
                "fromCurrency": {"type": "string", "description": "源货币代码，如 CNY"},
                "toCurrency": {"type": "string", "description": "目标货币代码，如 USD"},
            },
            "required": ["amount", "fromCurrency", "toCurrency"],
        },
    },
]

# 1 CNY = 对应其他货币数量（教学用参考汇率，非实时行情）
RATES_TO_CNY = {"CNY": 1.0, "USD": 7.20, "EUR": 7.80, "JPY": 0.048}


def text_stats(args):
    text = args.get("text") or ""
    chars = len(text)
    cjk = len(re.findall(r"[\u4e00-\u9fff]", text))
    words = len(re.findall(r"[A-Za-z0-9_]+", text))
    lines = len(text.splitlines()) if text else 0
    return (
        f"文本统计：总字符 {chars}，汉字 {cjk}，英文/数字词 {words}，行数 {lines}"
    )


def fx_convert(args):
    try:
        amount = float(args.get("amount", 0))
    except (TypeError, ValueError):
        return "换算失败：amount 必须是数字"
    src = str(args.get("fromCurrency", "")).upper()
    dst = str(args.get("toCurrency", "")).upper()
    if src not in RATES_TO_CNY or dst not in RATES_TO_CNY:
        return f"不支持的货币：{src} / {dst}，仅支持 CNY、USD、EUR、JPY"
    cny = amount * RATES_TO_CNY[src]
    result = cny / RATES_TO_CNY[dst]
    return f"{amount:.2f} {src} = {result:.2f} {dst}（参考汇率，非实时行情）"


def call_tool(name, args):
    if name == "mcp_text_stats":
        return text_stats(args)
    if name == "mcp_fx_convert":
        return fx_convert(args)
    raise ValueError(f"未知工具: {name}")


def send(obj):
    # ensure_ascii=True 让 JSON-RPC 帧只含 ASCII（中文转 \uXXXX），
    # 彻底免疫子进程与父进程之间的编码差异；对端反序列化后自动还原中文。
    sys.stdout.write(json.dumps(obj, ensure_ascii=True) + "\n")
    sys.stdout.flush()


def main():
    sys.stderr.write("[my-agent-text-mcp] stdio MCP server started\n")
    sys.stderr.flush()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except json.JSONDecodeError as e:
            send({"jsonrpc": "2.0", "id": None,
                  "error": {"code": -32700, "message": f"Parse error: {e}"}})
            continue

        method = req.get("method")
        rid = req.get("id")
        params = req.get("params") or {}

        if method == "initialize":
            send({
                "jsonrpc": "2.0",
                "id": rid,
                "result": {
                    "protocolVersion": params.get("protocolVersion") or PROTOCOL_VERSION,
                    "capabilities": {"tools": {}},
                    "serverInfo": SERVER_INFO,
                },
            })
        elif method == "ping":
            send({"jsonrpc": "2.0", "id": rid, "result": {}})
        elif method == "tools/list":
            send({"jsonrpc": "2.0", "id": rid, "result": {"tools": TOOLS}})
        elif method == "tools/call":
            try:
                text = call_tool(params.get("name"), params.get("arguments") or {})
                send({"jsonrpc": "2.0", "id": rid, "result": {
                    "content": [{"type": "text", "text": text}],
                    "isError": False,
                }})
            except Exception as e:
                send({"jsonrpc": "2.0", "id": rid, "result": {
                    "content": [{"type": "text", "text": f"工具执行失败: {e}"}],
                    "isError": True,
                }})
        elif method and method.startswith("notifications/"):
            pass
        elif rid is not None:
            send({"jsonrpc": "2.0", "id": rid,
                  "error": {"code": -32601, "message": f"Method not found: {method}"}})


if __name__ == "__main__":
    main()
