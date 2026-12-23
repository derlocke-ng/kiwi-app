"""front.py PORT: what nginx is on a real machine: 443 with a certificate of the network's CA, passed on to the control page at PORT."""
import asyncio, ssl, sys

PORT = int(sys.argv[1])
INSIDE = ssl._create_unverified_context() if PORT == 8743 else None
OUTSIDE = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
OUTSIDE.load_cert_chain("/io/tls/fullchain.pem", "/io/tls/privkey.pem")


async def pump(reader, writer):
    try:
        while data := await reader.read(65536):
            writer.write(data)
            await writer.drain()
    except (OSError, ssl.SSLError):
        pass
    writer.close()


async def one(reader, writer):
    try:
        r, w = await asyncio.open_connection("127.0.0.1", PORT, ssl=INSIDE)
    except OSError:
        return writer.close()
    await asyncio.gather(pump(reader, w), pump(r, writer))


async def main():
    async with await asyncio.start_server(one, "0.0.0.0", 443, ssl=OUTSIDE) as s:
        await s.serve_forever()

asyncio.run(main())
