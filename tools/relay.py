#!/usr/bin/env python3
"""TCP relay that delays both directions by the number of milliseconds in a file: relay.py <listen> <port> <delay file>."""
import asyncio, socket, sys

LISTEN, PORT, FILE = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3]

def delay():
    try: return int(open(FILE).read().strip() or 0) / 1000
    except (OSError, ValueError): return 0

async def pump(reader, writer):
    loop, queue = asyncio.get_running_loop(), asyncio.Queue()
    async def send():
        while True:
            due, data = await queue.get()
            if data is None: break
            wait = due - loop.time()
            if wait > 0: await asyncio.sleep(wait)
            writer.write(data); await writer.drain()
        writer.close()
    out = asyncio.create_task(send())
    try:
        while data := await reader.read(65536): queue.put_nowait((loop.time() + delay(), data))
    except ConnectionError: pass
    queue.put_nowait((0, None))
    try: await out
    except ConnectionError: pass

async def client(r, w):
    r2, w2 = await asyncio.open_connection('127.0.0.1', PORT)
    for x in (w, w2): x.get_extra_info('socket').setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    await asyncio.gather(pump(r, w2), pump(r2, w))

async def main():
    s = await asyncio.start_server(client, '127.0.0.1', LISTEN)
    async with s: await s.serve_forever()

asyncio.run(main())
