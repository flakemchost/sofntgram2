import io
import os
import struct
import sys
import tempfile
import zipfile
from contextlib import redirect_stdout

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_apk_libs as c


def elf(machine, symbols=c.SYMBOLS):
    return b"\x7fELF" + b"\0" * 14 + struct.pack("<H", machine) + b"\0".join(symbols)


def run(files, targets="arm64-v8a"):
    with tempfile.TemporaryDirectory() as d:
        apk = os.path.join(d, "a.apk")
        with zipfile.ZipFile(apk, "w") as z:
            for name, data in files.items():
                z.writestr(name, data)
        with redirect_stdout(io.StringIO()):
            return c.main(["x", targets, apk])


good = "lib/arm64-v8a/" + c.LIB
assert run({good: elf(183)}) == 0
assert run({}) == 1, "no library"
assert run({"lib/arm64-v8a/libother.so": elf(183)}) == 1, "only other libraries"
assert run({good: elf(62)}) == 1, "wrong machine"
assert run({good: b"text"}) == 1, "not a library"
assert run({good: elf(183, c.SYMBOLS[:-1])}) == 1, "a JNI symbol is missing"
assert run({good: elf(183), "lib/armeabi-v7a/libother.so": b""}) == 1, "a shipped ABI without the library"
assert run({good: elf(183)}, "arm64-v8a armeabi-v7a") == 1, "a target ABI without the library"
assert run({good: elf(183)}, "") == 1, "no ABI given"
with redirect_stdout(io.StringIO()):
    assert c.main(["x", "arm64-v8a"]) == 1, "no APK given must fail"
print("apk check tests: 10 passed")
