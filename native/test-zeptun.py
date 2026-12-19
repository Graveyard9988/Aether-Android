"""Simulate a TUN device with a datagram pair and a local SOCKS5 relay."""
import os
import socket
import socketserver
import struct
import subprocess
import sys
import threading

LOCAL = "127.0.0.1"
DATA = b"zeptun-round-trip"
TARGET = socket.inet_aton("192.0.2.1") + struct.pack("!H", 9001)

def packet():
    udp = struct.pack("!4H", 45678, 9001, 8 + len(DATA), 0) + DATA
    hdr = struct.pack("!BBHHHBBH", 0x45, 0, 20 + len(udp), 1, 0, 64, 17, 0)
    hdr += socket.inet_aton("172.19.0.2") + TARGET[:4]
    check = sum(struct.unpack("!10H", hdr))
    while check > 65535:
        check = (check >> 16) + (check & 65535)
    return hdr[:10] + struct.pack("!H", check ^ 65535) + hdr[12:] + udp

class Proxy(socketserver.StreamRequestHandler):
    def handle(self):
        self.connection.settimeout(8)
        if self.rfile.read(1) != b"\x05":
            return
        methods = self.rfile.read(self.rfile.read(1)[0])
        method = 2 if self.server.auth else 0
        assert method in methods
        self.wfile.write(bytes([5, method]))
        if method:
            assert self.rfile.read(11) == b"\x01\x04test\x04pass"
            self.wfile.write(b"\x01\x00")
        request = self.rfile.read(4)
        if not request:
            return
        assert request[:3] == b"\x05\x03\x00"
        self.rfile.read(6 if request[3] == 1 else 18)
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as relay:
            relay.bind((LOCAL, 0))
            relay.settimeout(6)
            self.wfile.write(b"\x05\x00\x00\x01" + socket.inet_aton(LOCAL) +
                             struct.pack("!H", relay.getsockname()[1]))
            data, who = relay.recvfrom(2048)
            assert data == b"\x00\x00\x00\x01" + TARGET + DATA
            relay.sendto(data, who)
            self.rfile.read(1)

for auth in ("", "test:pass"):
    with socketserver.ThreadingTCPServer((LOCAL, 0), Proxy) as server:
        server.auth = auth
        server.daemon_threads = True
        threading.Thread(target=server.serve_forever, daemon=True).start()
        external, device = socket.socketpair(type=socket.SOCK_DGRAM)
        with external, device:
            fd = device.fileno()
            child = subprocess.Popen([sys.argv[1], "1400", str(server.server_address[1])],
                pass_fds=(fd,), env=dict(os.environ, AETHER_TUN_FD=str(fd)), stdin=subprocess.PIPE)
            try:
                child.stdin.write((auth + "\n").encode())
                child.stdin.close()
                external.settimeout(10)
                external.send(packet())
                reply = external.recv(2048)
                assert reply[12:16] == TARGET[:4] and reply[20:24] == struct.pack("!HH", 9001, 45678)
                assert reply[28:] == DATA
                print("Zeptun UDP round trip passed, authentication:", bool(auth))
            finally:
                child.terminate()
                child.wait(timeout=3)
                server.shutdown()
