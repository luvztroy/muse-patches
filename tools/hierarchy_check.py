#!/usr/bin/env python3
"""Dex hierarchy check: superclass must be a class, interfaces must be interfaces.

Patch --validate does not catch wrong-kind hierarchy references (the Muse 20
startup crash: a lambda superclass name that was an interface in that build).
Run this on the patched APK; exit nonzero on any wrong-kind violation or
duplicate class definition. References to classes outside the APK (framework)
are counted as unresolved, not violations.

Usage: hierarchy_check.py <apk> [...]
"""
import re
import struct
import sys
import zipfile

ACC_INTERFACE = 0x0200


def uleb128(data, off):
    result = shift = 0
    while True:
        byte = data[off]
        off += 1
        result |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return result, off
        shift += 7


class Dex:
    def __init__(self, data):
        self.data = data
        u32 = lambda off: struct.unpack_from("<I", data, off)[0]
        self.string_ids = [u32(60) + 4 * i for i in range(u32(56))]
        self.type_ids = [u32(68) + 4 * i for i in range(u32(64))]
        self.class_defs = [u32(100) + 32 * i for i in range(u32(96))]
        self._strings = [None] * len(self.string_ids)

    def string(self, idx):
        if self._strings[idx] is None:
            off = struct.unpack_from("<I", self.data, self.string_ids[idx])[0]
            _, off = uleb128(self.data, off)
            end = self.data.index(b"\x00", off)
            self._strings[idx] = self.data[off:end].decode("utf-8", "replace")
        return self._strings[idx]

    def type_name(self, idx):
        return self.string(struct.unpack_from("<I", self.data, self.type_ids[idx])[0])

    def classes(self):
        """Yield (name, access_flags, superclass, interfaces)."""
        for off in self.class_defs:
            class_idx, access, super_idx, interfaces_off = struct.unpack_from("<4I", self.data, off)
            name = self.type_name(class_idx)
            superclass = None if super_idx == 0xFFFFFFFF else self.type_name(super_idx)
            interfaces = []
            if interfaces_off:
                size = struct.unpack_from("<I", self.data, interfaces_off)[0]
                interfaces = [
                    self.type_name(struct.unpack_from("<H", self.data, interfaces_off + 4 + 2 * i)[0])
                    for i in range(size)
                ]
            yield name, access, superclass, interfaces


def check(path):
    classes = {}
    duplicates = []
    with zipfile.ZipFile(path) as apk:
        for entry in sorted(apk.namelist()):
            if re.fullmatch(r"classes\d*\.dex", entry):
                for name, access, superclass, interfaces in Dex(apk.read(entry)).classes():
                    if name in classes:
                        duplicates.append(name)
                    classes[name] = (access, superclass, interfaces)
    violations = []
    unresolved_super = unresolved_iface = 0
    for name, (access, superclass, interfaces) in classes.items():
        if superclass is not None:
            target = classes.get(superclass)
            if target is None:
                unresolved_super += 1
            elif target[0] & ACC_INTERFACE:
                violations.append(f"SUPERCLASS-IS-INTERFACE {name} extends {superclass}")
        for iface in interfaces:
            target = classes.get(iface)
            if target is None:
                unresolved_iface += 1
            elif not target[0] & ACC_INTERFACE:
                violations.append(f"INTERFACE-IS-CLASS {name} implements {iface}")
    for line in sorted(set(violations)):
        print(line)
    for name in sorted(set(duplicates)):
        print(f"DUPLICATE-CLASS {name}")
    print(f"{path}: {len(classes)} classes checked, "
          f"{len(set(violations))} wrong-kind violations, "
          f"{len(set(duplicates))} duplicate classes, "
          f"{unresolved_super} unresolved superclasses, "
          f"{unresolved_iface} unresolved interfaces (framework/external)")
    return 1 if violations or duplicates else 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    sys.exit(max(check(path) for path in sys.argv[1:]))
