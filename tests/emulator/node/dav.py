"""dav.py FOLDER: an offsite storage over WebDAV, as far as a first machine asks one: the listing of kiwi/network and its newest file, both
only with the login (user u1, the password in STORAGE), over HTTPS with the certificate in FOLDER. The file takes six seconds, so that there
is a restore to cut off."""
import base64, http.server, os, ssl, sys, time

FOLDER, NAME = sys.argv[1], "20261229T000000Z.age"
LOGIN = "Basic " + base64.b64encode(("u1:" + os.environ["STORAGE"]).encode()).decode()
LIST = '<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">%s</d:multistatus>' % "".join(
    "<d:response><d:href>%s</d:href></d:response>" % h for h in ("/kiwi/network/", "/kiwi/network/" + NAME))


class Dav(http.server.BaseHTTPRequestHandler):
    def answer(self, status, body=b""):
        self.send_response(status)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def asked(self, path, what):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.headers.get("Authorization") != LOGIN:
            return self.answer(401)
        self.answer(*((207 if self.command == "PROPFIND" else 200, what()) if self.path == path else (404,)))

    def do_PROPFIND(self):
        self.asked("/kiwi/network/", LIST.encode)

    def do_GET(self):
        self.asked("/kiwi/network/" + NAME, lambda: time.sleep(6) or open("/io/offsite.age", "rb").read())


s = http.server.ThreadingHTTPServer(("0.0.0.0", 443), Dav)
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
c.load_cert_chain(FOLDER + "/fullchain.pem", FOLDER + "/privkey.pem")
s.socket = c.wrap_socket(s.socket, server_side=True)
s.serve_forever()
