#!/usr/bin/env python3
"""事件订阅方桩：裸 TCP 回 HTTP/1.1 200，用于隔离测量 Outbox 中继的排空能力。

为什么不用 http.server：它的 keep-alive 场景在「先发头、再发体」时会被 Nagle/延迟 ACK
拖到 ~40ms/请求，把中继排空测成 ~100 条/s 的假值。这里用 socket + TCP_NODELAY，
实测 0.12ms/请求，同时支持 Content-Length 与 chunked 两种请求体。
"""
import socket
import sys
import threading

RESP = (b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n"
        b"Content-Length: 2\r\nConnection: keep-alive\r\n\r\n{}")


def handle(conn: socket.socket) -> None:
    conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    buf = b""
    try:
        while True:
            data = conn.recv(65536)
            if not data:
                return
            buf += data
            while b"\r\n\r\n" in buf:
                head, rest = buf.split(b"\r\n\r\n", 1)
                length = 0
                chunked = False
                for line in head.split(b"\r\n"):
                    lower = line.lower()
                    if lower.startswith(b"content-length:"):
                        length = int(line.split(b":")[1].strip())
                    elif lower.startswith(b"transfer-encoding:") and b"chunked" in lower:
                        chunked = True
                if chunked:
                    body = rest
                    consumed = 0
                    done = False
                    while True:
                        if b"\r\n" not in body:
                            break
                        size_line, tail = body.split(b"\r\n", 1)
                        try:
                            size = int(size_line.split(b";")[0], 16)
                        except ValueError:
                            break
                        if len(tail) < size + 2:
                            break
                        consumed += len(size_line) + 2 + size + 2
                        body = tail[size + 2:]
                        if size == 0:
                            done = True
                            break
                    if not done:
                        buf = head + b"\r\n\r\n" + rest
                        break
                    buf = rest[consumed:]
                    conn.sendall(RESP)
                    continue
                if len(rest) < length:
                    buf = head + b"\r\n\r\n" + rest
                    break
                buf = rest[length:]
                conn.sendall(RESP)
    except OSError:
        return
    finally:
        try:
            conn.close()
        except OSError:
            pass


def main() -> None:
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 18099
    server = socket.socket()
    server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    server.bind(("127.0.0.1", port))
    server.listen(512)
    while True:
        client, _ = server.accept()
        threading.Thread(target=handle, args=(client,), daemon=True).start()


if __name__ == "__main__":
    main()
