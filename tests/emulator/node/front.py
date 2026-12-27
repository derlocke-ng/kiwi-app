"""front.py PORT: what nginx is on a real machine: 443 with a certificate of the network's CA, passed on to the control page at PORT.

A fault written into /io/fault is what the phone meets from then on (every open connection is closed when it changes):
  silent   connections are taken and nothing ever answers
  slow     each request waits 10 s before it goes on
  busy     every request: 503, {"busy": true}, Retry-After 5 (what the control node says while a job runs)
  refused  every request: 401 (what a controller whose key was rotated away hears)
  wrongca  a certificate of another CA for the same names
Anything else, or no file: as before."""
import asyncio, json, os, re, ssl, sys

PORT = int(sys.argv[1])
INSIDE = ssl._create_unverified_context() if PORT == 8743 else None
IO = os.environ.get("IO", "/io")
FAULT = IO + "/fault"
REQUEST = re.compile(rb"(^|\r\n)(GET|POST|PUT|DELETE|PATCH|HEAD) /")


def context(where):
    c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    c.load_cert_chain(where + "/fullchain.pem", where + "/privkey.pem")
    return c


OUTSIDE = context(IO + "/tls")
open_now = set()


def fault():
    try:
        return open(FAULT).read().strip()
    except OSError:
        return ""


async def pump(reader, writer, slow=False):
    try:
        while data := await reader.read(65536):
            if slow and REQUEST.search(data):
                await asyncio.sleep(10)
            writer.write(data)
            await writer.drain()
    except (OSError, ssl.SSLError):
        pass
    writer.close()


async def answer(reader, writer, status, said):
    """Each request on this connection told [status] with [said], its body read and dropped."""
    body = json.dumps(said).encode()
    reason = {503: "Service Unavailable", 401: "Unauthorized"}[status]
    try:
        while True:
            head = await reader.readuntil(b"\r\n\r\n")
            length = re.search(rb"(?i)\r\ncontent-length: *(\d+)", head)
            if length:
                await reader.readexactly(int(length.group(1)))
            more = b"Retry-After: 5\r\n" if status == 503 else b""
            writer.write(b"HTTP/1.1 %d %s\r\nContent-Type: application/json\r\nContent-Length: %d\r\n%s\r\n" % (status, reason.encode(), len(body), more) + body)
            await writer.drain()
    except (OSError, ssl.SSLError, asyncio.IncompleteReadError, asyncio.LimitOverrunError):
        pass
    writer.close()


async def one(reader, writer):
    open_now.add(writer)
    try:
        now = fault()
        if now == "silent":
            await reader.read()         # held until the phone gives up, or the fault changes
            return writer.close()
        if now == "busy":
            return await answer(reader, writer, 503, {"busy": True, "error": "A job is running: asked again when it is done."})
        if now == "refused":
            return await answer(reader, writer, 401, {"error": "Not logged in."})
        try:
            r, w = await asyncio.open_connection("127.0.0.1", PORT, ssl=INSIDE)
        except OSError:
            return writer.close()
        await asyncio.gather(pump(reader, w, slow=now == "slow"), pump(r, writer))
    finally:
        open_now.discard(writer)


async def watch():
    """A changed fault closes what is open: the phone's kept connections meet the new one at once."""
    was = fault()
    while True:
        await asyncio.sleep(0.5)
        if fault() != was:
            was = fault()
            for w in list(open_now):
                w.close()


def by_name(sock, name, ctx):
    # the other CA's certificate where the fault says so, chosen as each connection starts
    if fault() == "wrongca" and os.path.exists(IO + "/tls-other/fullchain.pem"):
        sock.context = context(IO + "/tls-other")


async def main():
    OUTSIDE.sni_callback = by_name
    asyncio.get_running_loop().create_task(watch())
    async with await asyncio.start_server(one, "0.0.0.0", int(os.environ.get("AT", 443)), ssl=OUTSIDE) as s:
        await s.serve_forever()

asyncio.run(main())
