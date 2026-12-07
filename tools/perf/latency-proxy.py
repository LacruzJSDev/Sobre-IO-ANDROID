# TCP proxy that adds a fixed one-way delay in each direction (latency, not bandwidth), to measure the app as if the
# database were a mobile connection away (docs/plan-rendimiento.md, phase 0.2). Traffic through `adb reverse` skips the
# emulator's emulated network, so `adb emu network delay` does not reach the local stack; this does.
#   python3 -I tools/perf/latency-proxy.py 54331 54321 50     # listen, target, one-way ms (50 = 100 ms round trip)
#   adb reverse tcp:54321 tcp:54331                           # the app's 127.0.0.1:54321 now goes through it
import asyncio, sys, time
LISTEN, TARGET, ONE_WAY = int(sys.argv[1]), int(sys.argv[2]), float(sys.argv[3]) / 1000

async def pipe(reader, writer):
    q = asyncio.Queue()
    async def read():
        while data := await reader.read(65536):
            await q.put((time.monotonic() + ONE_WAY, data))
        await q.put((time.monotonic() + ONE_WAY, None))
    async def write():
        while True:
            due, data = await q.get()
            await asyncio.sleep(max(0, due - time.monotonic()))
            if data is None:
                break
            writer.write(data); await writer.drain()
        try: writer.write_eof()
        except Exception: writer.close()
    await asyncio.gather(read(), write(), return_exceptions=True)

async def handle(cr, cw):
    try:
        sr, sw = await asyncio.open_connection('127.0.0.1', TARGET)
    except Exception:
        cw.close(); return
    await asyncio.gather(pipe(cr, sw), pipe(sr, cw), return_exceptions=True)
    sw.close(); cw.close()

async def main():
    server = await asyncio.start_server(handle, '127.0.0.1', LISTEN)
    async with server: await server.serve_forever()
asyncio.run(main())
