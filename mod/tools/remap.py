"""Remap compiled .class files from yarn names to intermediary names (what Fabric
runs Minecraft 1.21.11 with). Fails loudly if a Minecraft member can't be found.

usage: python3 remap.py <in_classes_dir> <out_classes_dir>"""
import os
import re
import struct
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import yarn  # noqa: E402

IDX = yarn.load()

# Super chains (yarn names) for member lookup, since mapping files have no hierarchy.
CHAINS = {
    "net/minecraft/client/network/ClientPlayerEntity": ["net/minecraft/client/network/ClientPlayerEntity",
        "net/minecraft/client/network/AbstractClientPlayerEntity", "net/minecraft/entity/player/PlayerEntity",
        "net/minecraft/entity/LivingEntity", "net/minecraft/entity/Entity", "net/minecraft/world/entity/UniquelyIdentifiable"],
    "net/minecraft/entity/LivingEntity": ["net/minecraft/entity/LivingEntity", "net/minecraft/entity/Entity",
        "net/minecraft/world/entity/UniquelyIdentifiable"],
    "net/minecraft/entity/Entity": ["net/minecraft/entity/Entity", "net/minecraft/world/entity/UniquelyIdentifiable"],
    "net/minecraft/client/gui/screen/Screen": ["net/minecraft/client/gui/screen/Screen",
        "net/minecraft/client/gui/AbstractParentElement", "net/minecraft/client/gui/ParentElement",
        "net/minecraft/client/gui/Element", "net/minecraft/client/gui/Drawable"],
    "net/minecraft/text/MutableText": ["net/minecraft/text/MutableText", "net/minecraft/text/Text", "net/minecraft/text/StringVisitable"],
    "net/minecraft/text/Text": ["net/minecraft/text/Text", "net/minecraft/text/StringVisitable"],
    "net/minecraft/client/input/KeyInput": ["net/minecraft/client/input/KeyInput", "net/minecraft/client/input/AbstractInput"],
    "net/minecraft/client/world/ClientWorld": ["net/minecraft/client/world/ClientWorld", "net/minecraft/world/World",
        "net/minecraft/world/WorldAccess", "net/minecraft/world/WorldView", "net/minecraft/world/BlockView",
        "net/minecraft/world/HeightLimitView", "net/minecraft/world/BlockRenderView", "net/minecraft/world/EntityView"],
    "net/minecraft/block/BlockState": ["net/minecraft/block/BlockState", "net/minecraft/block/AbstractBlock$AbstractBlockState"],
    "net/minecraft/util/math/BlockPos$Mutable": ["net/minecraft/util/math/BlockPos$Mutable", "net/minecraft/util/math/BlockPos"],
    "net/minecraft/client/texture/NativeImageBackedTexture": ["net/minecraft/client/texture/NativeImageBackedTexture", "net/minecraft/client/texture/AbstractTexture"],
    "net/minecraft/server/integrated/IntegratedServer": ["net/minecraft/server/integrated/IntegratedServer", "net/minecraft/server/MinecraftServer"],
    "net/minecraft/entity/player/PlayerEntity": ["net/minecraft/entity/player/PlayerEntity", "net/minecraft/entity/LivingEntity",
        "net/minecraft/entity/Entity", "net/minecraft/world/entity/UniquelyIdentifiable"],
    "net/minecraft/client/input/CharInput": ["net/minecraft/client/input/CharInput", "net/minecraft/client/input/AbstractInput"],
}

OVERRIDES = {  # record components and interface methods not in the yarn files
    ("net/minecraft/client/gui/Click", "x", "()D"): "comp_4798",
    ("net/minecraft/client/gui/Click", "y", "()D"): "comp_4799",
    ("net/minecraft/registry/entry/RegistryEntry", "value", "()Ljava/lang/Object;"): "comp_349",
}
KEEP = {("getString", "()Ljava/lang/String;"), ("<init>", None), ("<clinit>", None),
        ("values", None), ("equals", None), ("hashCode", None), ("toString", None), ("getClass", None)}

if os.environ.get("REMAP_TEST"):  # smoke-test-only stub members
    KEEP |= {("fills", None), ("texts", None), ("pressed", None)}

CLS = re.compile(r"L(net/minecraft/[^;<]+)([;<])")
LOG = []


def map_class(name):
    if name.startswith("["):
        return map_desc(name)
    if name.startswith("net/minecraft/"):
        base, _, inner = name.partition("$")
        if name not in IDX.y2i and inner and base in IDX.y2i and os.environ.get("REMAP_TEST"):
            return IDX.y2i[base] + "$" + inner
        if name not in IDX.y2i:
            raise SystemExit(f"unknown Minecraft class {name}")
        return IDX.y2i[name]
    return name


def map_desc(d):
    def sub(m):
        n = m.group(1)
        if n not in IDX.y2i and os.environ.get("REMAP_TEST") and "$" in n:
            return "L" + map_class(n) + m.group(2)
        if n not in IDX.y2i:
            raise SystemExit(f"unknown Minecraft class in descriptor: {n}")
        return "L" + IDX.y2i[n] + m.group(2)
    return CLS.sub(sub, d)


def lookup(owner, name, desc, kind):
    """owner/desc in yarn names. Returns intermediary member name or None."""
    if (owner, name, desc) in OVERRIDES:
        return OVERRIDES[(owner, name, desc)]
    for c in CHAINS.get(owner, [owner]):
        inter = IDX.y2i.get(c)
        if not inter:
            continue
        for k, i, y, d in IDX.members.get(inter, []):
            if k == kind and y == name and yarn.desc_to_yarn(IDX, d) == desc:
                return i
    return None


def resolve(owner, name, desc, kind, our_supers):
    """Member reference on owner. our_supers maps our class -> its superclass (yarn)."""
    chain_owner = owner
    while chain_owner in our_supers and not chain_owner.startswith("net/minecraft/"):  # our own class: look in its Minecraft superclass
        chain_owner = our_supers[chain_owner]
    if not chain_owner.startswith("net/minecraft/"):
        return None
    hit = lookup(chain_owner, name, desc, kind)
    if hit:
        return hit
    if owner.startswith("net/minecraft/"):
        if (name, desc) in KEEP or (name, None) in KEEP:
            return None
        if os.environ.get("REMAP_TEST"):
            return None
        raise SystemExit(f"no mapping for {owner}.{name}{desc}")
    return None  # our own member that does not override anything


class ClassFile:
    def __init__(self, data):
        self.data = data
        p = 8
        (count,) = struct.unpack_from(">H", data, p); p += 2
        self.cp = [None]
        i = 1
        while i < count:
            tag = data[p]
            if tag == 1:
                (ln,) = struct.unpack_from(">H", data, p + 1)
                self.cp.append([1, data[p + 3:p + 3 + ln].decode("utf-8", "surrogatepass")]); p += 3 + ln
            elif tag in (3, 4):
                self.cp.append([tag, data[p + 1:p + 5]]); p += 5
            elif tag in (5, 6):
                self.cp.append([tag, data[p + 1:p + 9]]); self.cp.append(None); p += 9; i += 1
            elif tag in (7, 8, 16, 19, 20):
                self.cp.append([tag, struct.unpack_from(">H", data, p + 1)[0]]); p += 3
            elif tag == 15:
                self.cp.append([tag, data[p + 1], struct.unpack_from(">H", data, p + 2)[0]]); p += 4
            elif tag in (9, 10, 11, 12, 17, 18):
                a, b = struct.unpack_from(">HH", data, p + 1)
                self.cp.append([tag, a, b]); p += 5
            else:
                raise ValueError(f"constant tag {tag}")
            i += 1
        self.rest = data[p:]
        self.access, self.this_i, self.super_i = struct.unpack_from(">HHH", self.rest, 0)

    def utf(self, i):
        return self.cp[i][1]

    def add_utf(self, s):
        self.cp.append([1, s])
        return len(self.cp) - 1

    def class_name(self, i):
        return self.utf(self.cp[i][1])

    def serialize(self, members_fix):
        rest = members_fix(self.rest)  # may add constants, so it runs before the pool is written
        out = bytearray(self.data[:8])
        out += struct.pack(">H", len(self.cp))
        for e in self.cp[1:]:
            if e is None:
                continue
            tag = e[0]
            out.append(tag)
            if tag == 1:
                b = e[1].encode("utf-8", "surrogatepass")
                out += struct.pack(">H", len(b)) + b
            elif tag in (3, 4, 5, 6):
                out += e[1]
            elif tag in (7, 8, 16, 19, 20):
                out += struct.pack(">H", e[1])
            elif tag == 15:
                out += struct.pack(">BH", e[1], e[2])
            else:
                out += struct.pack(">HH", e[1], e[2])
        out += rest
        return bytes(out)


def remap_class(data, our_supers):
    cf = ClassFile(data)
    this_name = cf.class_name(cf.this_i)
    orig_utf = {i: e[1] for i, e in enumerate(cf.cp) if e and e[0] == 1}

    # 1. member references
    for i, e in enumerate(cf.cp):
        if not e or e[0] not in (9, 10, 11):
            continue
        owner = orig_utf[cf.cp[e[1]][1]]
        nat = cf.cp[e[2]]
        name, desc = orig_utf[nat[1]], orig_utf[nat[2]]
        kind = "FIELD" if e[0] == 9 else "METHOD"
        new_name = resolve(owner, name, desc, kind, our_supers) or name
        new_desc = map_desc(desc)
        if new_name != name or new_desc != desc:
            cf.cp.append([12, cf.add_utf(new_name) if new_name != name else nat[1],
                          cf.add_utf(new_desc) if new_desc != desc else nat[2]])
            e[2] = len(cf.cp) - 1
            if new_name != name:
                LOG.append(f"{owner.split('/')[-1]}.{name} -> {new_name}")

    # 2. class entries, method types, invokedynamic descriptors
    for i, e in enumerate(cf.cp):
        if not e:
            continue
        if e[0] == 7:
            n = orig_utf[e[1]]
            m = map_class(n)
            if m != n:
                e[1] = cf.add_utf(m)
        elif e[0] == 16:
            d = orig_utf[e[1]]
            if map_desc(d) != d:
                e[1] = cf.add_utf(map_desc(d))
        elif e[0] == 18:
            nat = cf.cp[e[2]]
            d = orig_utf[nat[2]]
            if map_desc(d) != d:
                cf.cp.append([12, nat[1], cf.add_utf(map_desc(d))])
                e[2] = len(cf.cp) - 1

    # 3. our fields and methods: descriptors, overriding names, Signature attributes
    def fix(rest):
        r = bytearray(rest)
        p = 6
        (ni,) = struct.unpack_from(">H", r, p); p += 2 + 2 * ni

        def attrs(p):
            (n,) = struct.unpack_from(">H", r, p); p += 2
            for _ in range(n):
                name_i, ln = struct.unpack_from(">HI", r, p)
                if orig_utf.get(name_i) == "Signature":
                    (si,) = struct.unpack_from(">H", r, p + 6)
                    s = orig_utf[si]
                    if map_desc(s) != s:
                        struct.pack_into(">H", r, p + 6, cf.add_utf(map_desc(s)))
                p += 6 + ln
            return p

        for kind in ("FIELD", "METHOD"):
            (n,) = struct.unpack_from(">H", r, p); p += 2
            for _ in range(n):
                acc, name_i, desc_i = struct.unpack_from(">HHH", r, p)
                name, desc = orig_utf[name_i], orig_utf[desc_i]
                if this_name.startswith("net/minecraft/") and name not in ("<init>", "<clinit>"):
                    hit = lookup(this_name, name, desc, kind)
                    if hit:
                        struct.pack_into(">H", r, p + 2, cf.add_utf(hit))
                elif kind == "METHOD" and not (acc & 0x0008) and name not in ("<init>", "<clinit>"):
                    sup = our_supers.get(this_name)
                    if sup:
                        hit = resolve(this_name, name, desc, "METHOD", our_supers)
                        if hit:
                            struct.pack_into(">H", r, p + 2, cf.add_utf(hit))
                            LOG.append(f"override {this_name.split('/')[-1]}.{name} -> {hit}")
                if map_desc(desc) != desc:
                    struct.pack_into(">H", r, p + 4, cf.add_utf(map_desc(desc)))
                p = attrs(p + 6)
        attrs(p)
        return bytes(r)

    return cf.serialize(fix)


def main(src, dst):
    files = []
    for dp, _, fs in os.walk(src):
        for f in fs:
            if f.endswith(".class"):
                files.append(os.path.join(dp, f))
    supers = {}
    for f in files:
        cf = ClassFile(open(f, "rb").read())
        supers[cf.class_name(cf.this_i)] = cf.class_name(cf.super_i)
    # keep only chains that lead into Minecraft
    for f in files:
        out = os.path.join(dst, os.path.relpath(f, src))
        os.makedirs(os.path.dirname(out), exist_ok=True)
        open(out, "wb").write(remap_class(open(f, "rb").read(), supers))
    for line in sorted(set(LOG)):
        print("  " + line)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
