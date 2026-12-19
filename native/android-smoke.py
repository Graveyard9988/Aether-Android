"""Install the actual arm64 APK on an emulator with ARM translation and check settings persistence."""
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

package = "io.github.irantsr.aether"

def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=45).strip()

def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    return ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))

def find(label, scroll=False):
    for _ in range(10 if scroll else 1):
        tree = screen()
        for node in tree.iter("node"):
            if node.get("text", "").casefold() == label.casefold():
                return node
        if scroll:
            adb("shell", "input", "swipe", "500", "1500", "500", "420", "400")
    raise AssertionError((label, [n.get("text") for n in tree.iter("node") if n.get("text")]))

def tap(label, scroll=False):
    node = find(label, scroll)
    a,b,c,d = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((a+c)//2), str((b+d)//2))
    time.sleep(0.6)

def launch():
    adb("shell", "am", "start", "-W", "-n", package + "/.MainActivity")
    find("Aether")
    tap("Gateway and scan", True)

print(adb("shell", "getprop", "ro.product.cpu.abilist"))
print(adb("install", "-g", str(next(pathlib.Path("apk").glob("*.apk")))))
adb("shell", "wm", "size", "1080x1920")
launch()
tap("v6")
tap("Save")
adb("shell", "am", "force-stop", package)
launch()
assert find("v6").get("checked") == "true"
tap("Reset group")
assert adb("shell", "pidof", package)
print("APK launched, gateway options opened, IPv6 persisted after restart and reset completed")
