"""Write a Go .syso (COFF object) holding an icon group and an application manifest,
so the Windows exe gets its icon and runs without asking for admin rights.

usage: python3 mksyso.py out.syso manifest.xml icon1.png [icon2.png ...]
Icons are stored as PNG frames (supported since Windows Vista)."""
import struct
import sys


def png_size(data):
    return struct.unpack(">II", data[16:24])


def build(manifest, pngs):
    RT_ICON, RT_GROUP_ICON, RT_MANIFEST = 3, 14, 24
    LANG = 0x0409
    blobs = []  # (type, id, data)
    group = struct.pack("<HHH", 0, 1, len(pngs))
    for i, data in enumerate(pngs, 1):
        w, h = png_size(data)
        group += struct.pack("<BBBBHHIH", w if w < 256 else 0, h if h < 256 else 0, 0, 0, 1, 32, len(data), i)
        blobs.append((RT_ICON, i, data))
    blobs.append((RT_GROUP_ICON, 1, group))
    blobs.append((RT_MANIFEST, 1, manifest))

    types = {}
    for t, i, d in blobs:
        types.setdefault(t, []).append((i, d))
    type_ids = sorted(types)

    # layout: root dir, type dirs, name dirs (one per resource), data entries, data
    def dir_size(n):
        return 16 + 8 * n

    off = dir_size(len(type_ids))
    type_dir_off = {}
    for t in type_ids:
        type_dir_off[t] = off
        off += dir_size(len(types[t]))
    name_dir_off = {}
    for t in type_ids:
        for i, _ in types[t]:
            name_dir_off[(t, i)] = off
            off += dir_size(1)
    entry_off = {}
    for t in type_ids:
        for i, _ in types[t]:
            entry_off[(t, i)] = off
            off += 16
    data_off = {}
    for t in type_ids:
        for i, d in types[t]:
            off = (off + 7) & ~7
            data_off[(t, i)] = off
            off += len(d)
    total = (off + 7) & ~7

    buf = bytearray(total)

    def put_dir(at, entries):
        struct.pack_into("<IIHHHH", buf, at, 0, 0, 0, 0, 0, len(entries))
        for k, (ident, target) in enumerate(entries):
            struct.pack_into("<II", buf, at + 16 + 8 * k, ident, target)

    put_dir(0, [(t, 0x80000000 | type_dir_off[t]) for t in type_ids])
    for t in type_ids:
        put_dir(type_dir_off[t], [(i, 0x80000000 | name_dir_off[(t, i)]) for i, _ in sorted(types[t])])
        for i, _ in types[t]:
            put_dir(name_dir_off[(t, i)], [(LANG, entry_off[(t, i)])])
    relocs = []
    for t in type_ids:
        for i, d in types[t]:
            e = entry_off[(t, i)]
            struct.pack_into("<IIII", buf, e, data_off[(t, i)], len(d), 0, 0)
            relocs.append(e)  # OffsetToData must become an RVA
            buf[data_off[(t, i)]:data_off[(t, i)] + len(d)] = d

    # COFF file
    hdr_size, sec_size = 20, 40
    raw_ptr = hdr_size + sec_size
    reloc_ptr = raw_ptr + total
    sym_ptr = reloc_ptr + 10 * len(relocs)
    out = bytearray()
    out += struct.pack("<HHIIIHH", 0x8664, 1, 0, sym_ptr, 1, 0, 0)
    out += struct.pack("<8sIIIIIIHHI", b".rsrc\0\0\0", 0, 0, total, raw_ptr, reloc_ptr, 0, len(relocs), 0, 0x40000040)
    out += buf
    for r in relocs:
        out += struct.pack("<IIH", r, 0, 3)  # IMAGE_REL_AMD64_ADDR32NB against symbol 0
    out += struct.pack("<8sIhHBB", b".rsrc\0\0\0", 0, 1, 0, 3, 0)  # static section symbol
    out += struct.pack("<I", 4)  # empty string table
    return bytes(out)


if __name__ == "__main__":
    out, man, *icons = sys.argv[1:]
    manifest = open(man, "rb").read()
    pngs = [open(p, "rb").read() for p in icons]
    open(out, "wb").write(build(manifest, pngs))
