"""front.py PORT: what nginx is on a real machine: 443 with a certificate of the network's CA, passed on to the control page at PORT.

A fault written into /io/fault is what the phone meets from then on (every open connection is closed when it changes):
  silent   connections are taken and nothing ever answers
  slow     each request waits 10 s before it goes on
  busy     503, {"busy": true}, Retry-After 5, as the control node says while a job runs and others wait for it already;
           what it answers all the same (its health, logging in) goes on
  refused  the login is over and this controller unknown (removed, its key rotated away): 401, and hello says 404 "unknown"
  wrongca  a certificate of another CA for the same names
Anything else, or no file: as before. Where /io/linked.json is, the registry names what is in it as linked networks:
kiwi-server tells of a linked network what that one's own control node answers, and the trial has no second one."""
import asyncio, json, os, re, ssl, sys, time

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
# no session is resumed: a resumed one shows no certificate, and "wrongca" would never be seen
OUTSIDE.num_tickets = 0
OUTSIDE.options |= ssl.OP_NO_TICKET
# asked while it is busy or a login is over, the control node answers these as ever (web.py, STAYS_OPEN)
OPEN = ("/healthz", "/api/charge", "/api/ca", "/api/controller/hello")
open_now = set()


def made():
    """When the certificate was made: a rotation of the CA makes it anew."""
    try:
        return os.stat(IO + "/tls/fullchain.pem").st_mtime_ns
    except OSError:
        return 0


def fault():
    try:
        return open(FAULT).read().strip()
    except OSError:
        return ""


def noted(data):
    """The last things asked, for who reads a run that went wrong: when, and the address without what follows its `?`."""
    got = re.match(rb"(GET|POST|PUT|DELETE|PATCH|HEAD) ([^ ?]+)", data)
    if got:
        with open(IO + "/front.log", "a") as f:
            f.write("%s %s %s\n" % (time.strftime("%H:%M:%S"), got.group(1).decode(), got.group(2).decode()))


async def pump(reader, writer, slow=False):
    try:
        while data := await reader.read(65536):
            noted(data)
            if slow and REQUEST.search(data):
                await asyncio.sleep(10)
            writer.write(data)
            await writer.drain()
    except (OSError, ssl.SSLError):
        pass
    writer.close()


async def ask(request):
    """One [request] passed on to the control page as it is, on a connection that ends with its answer."""
    r, w = await asyncio.open_connection("127.0.0.1", PORT, ssl=INSIDE)
    w.write(re.sub(rb"(?i)\r\nconnection:[^\r]*", b"", request).replace(b"\r\n", b"\r\nConnection: close\r\n", 1))
    await w.drain()
    got = await r.read()
    w.close()
    return got


async def answer(reader, writer, status, said, hello=None):
    """Each request on this connection told [status] with [said]; what stays open is asked, a login told [hello] if given."""
    reason = {503: "Service Unavailable", 401: "Unauthorized", 404: "Not Found"}
    try:
        while True:
            head = await reader.readuntil(b"\r\n\r\n")
            length = re.search(rb"(?i)\r\ncontent-length: *(\d+)", head)
            sent = await reader.readexactly(int(length.group(1))) if length else b""
            path = head.split(b" ", 2)[1].split(b"?")[0].decode()
            code, words = (404, hello) if hello and path == "/api/controller/hello" else (status, said)
            if path in OPEN and code == status:
                writer.write(await ask(head + sent))
                await writer.drain()
                break
            body = json.dumps(words).encode()
            more = b"Retry-After: 5\r\n" if code == 503 else b""
            writer.write(b"HTTP/1.1 %d %s\r\nContent-Type: application/json\r\nContent-Length: %d\r\n%s\r\n" % (code, reason[code].encode(), len(body), more) + body)
            await writer.drain()
    except (OSError, ssl.SSLError, asyncio.IncompleteReadError, asyncio.LimitOverrunError):
        pass
    writer.close()


async def linked(reader, writer):
    """One request a connection: the registry with the linked networks of /io/linked.json, anything else passed on as it is."""
    try:
        head = await reader.readuntil(b"\r\n\r\n")
        if head.split(b" ", 2)[1].split(b"?")[0] == b"/api/registry":
            start, _, body = (await ask(head)).partition(b"\r\n\r\n")
            said = json.dumps(dict(json.loads(body), linked=json.load(open(IO + "/linked.json")))).encode()
            start = re.sub(rb"(?i)\r\ncontent-length:[^\r]*", b"", start)
            writer.write(start + b"\r\nContent-Length: %d\r\n\r\n" % len(said) + said)
            await writer.drain()
            return writer.close()
        r, w = await asyncio.open_connection("127.0.0.1", PORT, ssl=INSIDE)
    except (OSError, ssl.SSLError, ValueError, asyncio.IncompleteReadError, asyncio.LimitOverrunError):
        return writer.close()
    w.write(re.sub(rb"(?i)\r\nconnection:[^\r]*", b"", head).replace(b"\r\n", b"\r\nConnection: close\r\n", 1))
    await asyncio.gather(pump(reader, w), pump(r, writer))


async def one(reader, writer):
    open_now.add(writer)
    try:
        now = fault()
        if now == "silent":
            await reader.read()         # held until the phone gives up, or the fault changes
            return writer.close()
        if now == "busy":
            return await answer(reader, writer, 503, {"busy": True, "error": "A job is running: try again in a moment."})
        if now == "refused":
            return await answer(reader, writer, 401, {"error": "log in"}, hello={"error": "unknown"})
        if os.path.exists(IO + "/linked.json"):
            return await linked(reader, writer)
        try:
            r, w = await asyncio.open_connection("127.0.0.1", PORT, ssl=INSIDE)
        except OSError:
            return writer.close()
        await asyncio.gather(pump(reader, w, slow=now == "slow"), pump(r, writer))
    finally:
        open_now.discard(writer)


async def watch():
    """A changed fault or certificate closes what is open: the phone's kept connections meet the new one at once."""
    was = fault(), made()
    while True:
        await asyncio.sleep(0.5)
        if (fault(), made()) != was:
            was = fault(), made()
            for w in list(open_now):
                w.close()


def by_name(sock, name, ctx):
    # the certificate as it is now, and the other CA's where the fault says so: chosen as each connection starts
    other = fault() == "wrongca" and os.path.exists(IO + "/tls-other/fullchain.pem")
    try:
        sock.context = context(IO + ("/tls-other" if other else "/tls"))
    except (OSError, ssl.SSLError):
        pass            # (its two files are being written: the one before)


async def main():
    OUTSIDE.sni_callback = by_name
    asyncio.get_running_loop().create_task(watch())
    async with await asyncio.start_server(one, "0.0.0.0", int(os.environ.get("AT", 443)), ssl=OUTSIDE) as s:
        await s.serve_forever()

asyncio.run(main())
