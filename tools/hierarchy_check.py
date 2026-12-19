#!/usr/bin/env python3
"""Dex hierarchy/linkage check on a patched APK.

Patch --validate does not catch linkage errors that crash on launch:
- wrong-kind hierarchy references (the Muse 20 crash: a lambda superclass
  name that was an interface in that build),
- a method overriding a final superclass method (the Muse 21 / bundle
  1.3.4 crash: the patch added AuraMainActivity.onActivityResult, but
  FragmentActivity.onActivityResult became final in Muse 21),
- extending a final class.
Run this on the patched APK; exit nonzero on any violation or duplicate
class definition. References to classes outside the APK (framework) are
counted as unresolved, not violations.

Usage: hierarchy_check.py <apk> [...]
"""
import re
import struct
import sys
import zipfile

ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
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
        self.proto_ids = u32(76)
        self.method_ids = u32(92)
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

    def proto_params(self, idx):
        # proto_id_item: shorty_idx, return_type_idx, parameters_off.
        # Full descriptor incl. return type: same name+params with a
        # different return type is a different JVM method, not an override
        # (stock APKs carry such pairs; matching params only false-positives).
        _, return_idx, params_off = struct.unpack_from(
            "<III", self.data, self.proto_ids + 12 * idx)
        if not params_off:
            params = "()"
        else:
            size = struct.unpack_from("<I", self.data, params_off)[0]
            params = "(" + "".join(
                self.type_name(struct.unpack_from("<H", self.data, params_off + 4 + 2 * i)[0])
                for i in range(size)
            ) + ")"
        return params + self.type_name(return_idx)

    def method_sig(self, idx):
        # method_id_item: class_idx, proto_idx, name_idx
        _, proto_idx, name_idx = struct.unpack_from("<HHI", self.data, self.method_ids + 8 * idx)
        return self.string(name_idx) + self.proto_params(proto_idx)

    def declared_methods(self, class_data_off):
        """Yield (sig, access_flags) for methods declared by one class."""
        if not class_data_off:
            return
        off = class_data_off
        counts = []
        for _ in range(4):
            count, off = uleb128(self.data, off)
            counts.append(count)
        for _ in range(counts[0] + counts[1]):  # static + instance fields
            _, off = uleb128(self.data, off)
            _, off = uleb128(self.data, off)
        for count in counts[2:]:  # direct, then virtual methods
            idx = 0
            for _ in range(count):
                diff, off = uleb128(self.data, off)
                idx += diff
                access, off = uleb128(self.data, off)
                _, off = uleb128(self.data, off)  # code_off
                yield self.method_sig(idx), access

    def classes(self):
        """Yield (name, access_flags, superclass, interfaces, methods)."""
        for off in self.class_defs:
            class_idx, access, super_idx, interfaces_off = struct.unpack_from("<4I", self.data, off)
            class_data_off = struct.unpack_from("<I", self.data, off + 24)[0]
            name = self.type_name(class_idx)
            superclass = None if super_idx == 0xFFFFFFFF else self.type_name(super_idx)
            interfaces = []
            if interfaces_off:
                size = struct.unpack_from("<I", self.data, interfaces_off)[0]
                interfaces = [
                    self.type_name(struct.unpack_from("<H", self.data, interfaces_off + 4 + 2 * i)[0])
                    for i in range(size)
                ]
            yield name, access, superclass, interfaces, dict(self.declared_methods(class_data_off))


def package_of(name):
    return name.rsplit("/", 1)[0] if "/" in name else ""


def check(path):
    classes = {}
    duplicates = []
    with zipfile.ZipFile(path) as apk:
        for entry in sorted(apk.namelist()):
            if re.fullmatch(r"classes\d*\.dex", entry):
                for name, access, superclass, interfaces, methods in Dex(apk.read(entry)).classes():
                    if name in classes:
                        duplicates.append(name)
                    classes[name] = (access, superclass, interfaces, methods)
    violations = []
    unresolved_super = unresolved_iface = 0
    for name, (access, superclass, interfaces, methods) in classes.items():
        if superclass is not None:
            target = classes.get(superclass)
            if target is None:
                unresolved_super += 1
            elif target[0] & ACC_INTERFACE:
                violations.append(f"SUPERCLASS-IS-INTERFACE {name} extends {superclass}")
            elif target[0] & ACC_FINAL:
                violations.append(f"EXTENDS-FINAL-CLASS {name} extends {superclass}")
        for iface in interfaces:
            target = classes.get(iface)
            if target is None:
                unresolved_iface += 1
            elif not target[0] & ACC_INTERFACE:
                violations.append(f"INTERFACE-IS-CLASS {name} implements {iface}")
        # Final-override: a declared method must not override/hide a final
        # method inherited from a superclass in the APK. Constructors and
        # private methods never override; a private superclass method is
        # not inherited; a package-private superclass method is only
        # inherited within its package.
        for sig, method_access in methods.items():
            if method_access & (ACC_PRIVATE | ACC_STATIC) or sig.startswith(("<init>", "<clinit>")):
                continue
            ancestor_name = superclass
            seen = set()
            while ancestor_name in classes and ancestor_name not in seen:
                seen.add(ancestor_name)
                ancestor = classes[ancestor_name]
                ancestor_access = ancestor[3].get(sig)
                if ancestor_access is not None and not ancestor_access & ACC_PRIVATE:
                    inherited = (
                        ancestor_access & (ACC_PUBLIC | ACC_PROTECTED)
                        or package_of(ancestor_name) == package_of(name)
                    )
                    if inherited:
                        # Static hiding a final static is legal at runtime
                        # (stock APKs do it); only virtual override links fail.
                        if ancestor_access & ACC_FINAL and not ancestor_access & ACC_STATIC:
                            violations.append(
                                f"OVERRIDES-FINAL {name}->{sig} overrides final "
                                f"{ancestor_name}->{sig}")
                        break  # nearest inherited declaration decides
                ancestor_name = ancestor[1]
    for line in sorted(set(violations)):
        print(line)
    for name in sorted(set(duplicates)):
        print(f"DUPLICATE-CLASS {name}")
    print(f"{path}: {len(classes)} classes checked, "
          f"{len(set(violations))} linkage violations, "
          f"{len(set(duplicates))} duplicate classes, "
          f"{unresolved_super} unresolved superclasses, "
          f"{unresolved_iface} unresolved interfaces (framework/external)")
    return 1 if violations or duplicates else 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    sys.exit(max(check(path) for path in sys.argv[1:]))
