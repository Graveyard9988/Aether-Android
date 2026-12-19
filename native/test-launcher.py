"""Run with the path to the host-compiled launcher."""
import array
import os
import socket
import subprocess
import sys
import time
import uuid

name = uuid.uuid4().hex
check = 'import os; assert os.read(int(os.environ["AETHER_TUN_FD"]), 4) == b"test"'
with subprocess.Popen([sys.argv[1], name, sys.executable, "-c", check]) as child:
    with socket.socket(socket.AF_UNIX) as client:
        for attempt in range(100):
            try:
                client.connect("\0" + name)
                break
            except ConnectionRefusedError:
                time.sleep(0.01)
        read, write = os.pipe()
        os.write(write, b"test")
        os.close(write)
        client.sendmsg([b"x"], [(socket.SOL_SOCKET, socket.SCM_RIGHTS, array.array("i", [read]))])
        os.close(read)
    assert child.wait(timeout=5) == 0
