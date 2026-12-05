"""Read Fabric yarn .mapping files (Enigma format) into lookup tables.

Gives: intermediary <-> yarn class names, and for each class its methods/fields as
(intermediary name, yarn name, intermediary descriptor)."""
import os
import re
import pickle

ROOT = os.environ.get("YARN_DIR", "/tmp/yarn/mappings")
CACHE = "/tmp/yarn_index.pkl"


class Index:
    def __init__(self):
        self.i2y = {}      # class_310 path -> yarn path
        self.y2i = {}
        self.members = {}  # intermediary class -> list of (kind, inter, yarn, desc_inter)


def _parse():
    idx = Index()
    for dp, _, files in os.walk(ROOT):
        for fn in files:
            if not fn.endswith(".mapping"):
                continue
            stack = []  # (depth, inter, yarn)
            with open(os.path.join(dp, fn), encoding="utf-8") as fh:
                for line in fh:
                    if not line.strip():
                        continue
                    depth = len(line) - len(line.lstrip("\t"))
                    parts = line.strip().split()
                    kind = parts[0]
                    while stack and stack[-1][0] >= depth:
                        stack.pop()
                    if kind == "CLASS":
                        inter = parts[1]
                        yarn = parts[2] if len(parts) > 2 else None
                        if stack:  # inner class: names are relative
                            pin, pya = stack[-1][1], stack[-1][2]
                            inter = pin + "$" + inter
                            yarn = pya + "$" + (yarn or parts[1])
                        else:
                            yarn = yarn or inter
                        idx.i2y[inter] = yarn
                        idx.y2i[yarn] = inter
                        idx.members.setdefault(inter, [])
                        stack.append((depth, inter, yarn))
                    elif kind in ("METHOD", "FIELD") and stack:
                        owner = stack[-1][1]
                        if len(parts) == 4:
                            inter, yarn, desc = parts[1], parts[2], parts[3]
                        else:
                            inter, desc = parts[1], parts[2]
                            yarn = inter
                        idx.members[owner].append((kind, inter, yarn, desc))
                        stack.append((depth, owner, stack[-1][2]))  # keep ARG lines scoped
                        stack[-1] = (depth, owner, stack[-2][2])
    return idx


def load():
    if os.path.exists(CACHE):
        try:
            with open(CACHE, "rb") as f:
                d = pickle.load(f)
            idx = Index(); idx.__dict__.update(d); return idx
        except Exception:
            pass
    idx = _parse()
    with open(CACHE, "wb") as f:
        pickle.dump(idx.__dict__, f)
    return idx


_CLS = re.compile(r"L([^;<]+)([;<])")


def desc_to_yarn(idx, desc):
    return _CLS.sub(lambda m: "L" + idx.i2y.get(m.group(1), m.group(1)) + m.group(2), desc)


def desc_to_inter(idx, desc):
    return _CLS.sub(lambda m: "L" + idx.y2i.get(m.group(1), m.group(1)) + m.group(2), desc)


if __name__ == "__main__":
    import sys
    idx = load()
    for q in sys.argv[1:]:
        cls, _, member = q.partition("#")
        inter = idx.y2i.get(cls, cls)
        print("==", cls, "=", inter)
        for kind, i, y, d in idx.members.get(inter, []):
            if not member or re.search(member, y):
                print(f"  {kind[0]} {y} {desc_to_yarn(idx, d)}   [{i}]")
