"""page.py FOLDER TITLE: a linked network's service, one page over HTTPS with the certificate in FOLDER."""
import http.server, ssl, sys

FOLDER, TITLE = sys.argv[1:3]


class Page(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        body = ("<!doctype html><title>%s</title><body><h1>%s</h1>" % (TITLE, TITLE)).encode()
        self.send_response(200)
        self.send_header("Content-Type", "text/html")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


s = http.server.ThreadingHTTPServer(("0.0.0.0", 443), Page)
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
c.load_cert_chain(FOLDER + "/fullchain.pem", FOLDER + "/privkey.pem")
s.socket = c.wrap_socket(s.socket, server_side=True)
s.serve_forever()
