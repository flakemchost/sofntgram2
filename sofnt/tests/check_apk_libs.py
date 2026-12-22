#!/usr/bin/env python3
"""check_apk_libs.py "<abi> <abi>" app.apk...  Fails unless every APK has a real libsofntgiftwasm.so for every target ABI,
and for every ABI it ships any native library for."""
import struct
import sys
import zipfile

LIB = "libsofntgiftwasm.so"
MACHINE = {"arm64-v8a": 183, "armeabi-v7a": 40, "x86": 3, "x86_64": 62}
SYMBOLS = [b"Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_" + n
           for n in (b"compile", b"create", b"lastError", b"frame", b"destroy")]


def problems(apk, targets):
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        shipped = {n.split("/")[1] for n in names if n.startswith("lib/") and n.endswith(".so") and n.count("/") == 2}
        for abi in sorted(set(targets) | shipped):
            path = "lib/%s/%s" % (abi, LIB)
            if path not in names:
                yield "%s is missing" % path
                continue
            data = z.read(path)
            if len(data) < 20 or data[:4] != b"\x7fELF" or struct.unpack_from("<H", data, 18)[0] != MACHINE.get(abi):
                yield "%s is not an ELF library for %s" % (path, abi)
                continue
            for symbol in SYMBOLS:
                if symbol not in data:
                    yield "%s lacks %s" % (path, symbol.decode())


def main(argv):
    if len(argv) < 3 or not argv[1].split():
        print("no ABI or no APK given")
        return 1
    bad = 0
    for apk in argv[2:]:
        found = list(problems(apk, argv[1].split()))
        for p in found:
            print("%s: %s" % (apk, p))
        if not found:
            print("%s: %s present for %s" % (apk, LIB, argv[1]))
        bad += len(found)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
