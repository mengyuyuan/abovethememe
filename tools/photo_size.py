"""Measure portable photos without starting Minecraft or loading any game objects."""
from argparse import ArgumentParser
import gzip
import json
from pathlib import Path
import struct
import zlib

WIDTH = {1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8}
ARRAY = {7: 1, 11: 4, 12: 8}


def fields(data):
    """Yield encoded top-level tags. Skip nested arrays without instantiating their elements."""
    pos = 0

    def read(n):
        nonlocal pos
        if n < 0 or pos + n > len(data):
            raise ValueError("bad NBT length")
        pos += n
        return data[pos-n:pos]

    def byte():
        return read(1)[0]

    def count():
        n = struct.unpack(">i", read(4))[0]
        if n < 0:
            raise ValueError("negative NBT count")
        return n

    def string():
        return read(struct.unpack(">H", read(2))[0])

    def skip(kind, depth):
        if depth > 512:
            raise ValueError("too many nested tags")
        if kind in WIDTH:
            read(WIDTH[kind])
        elif kind in ARRAY:
            read(count() * ARRAY[kind])
        elif kind == 8:
            string()
        elif kind == 9:
            sub, n = byte(), count()
            if sub in WIDTH:
                read(n * WIDTH[sub])
            else:
                for _ in range(n):
                    skip(sub, depth+1)
        elif kind == 10:
            while sub := byte():
                string()
                skip(sub, depth+1)
        else:
            raise ValueError("unknown NBT type")

    if byte() != 10:
        raise ValueError("expected a root compound")
    string()
    while kind := byte():
        start = pos-1
        name = bytes(string()).decode("ascii", "replace")
        payload = pos
        skip(kind, 1)
        yield name, kind, data[start:pos], data[payload:pos]
    if pos != len(data):
        raise ValueError("trailing data")

def measure(file):
    limit = 256 << 20
    with gzip.open(file, "rb") as stream:
        data = memoryview(stream.read(limit+1))
    if len(data) > limit:
        raise ValueError("exceeds photo import size")
    groups = {k: zlib.compressobj(6, wbits=31) for k in ("terrain", "rest")}
    sizes = dict.fromkeys(groups, 0)
    report = {"file": file.name, "file_bytes": file.stat().st_size, "nbt_bytes": len(data)}
    for name, kind, field, payload in fields(data):
        part = "terrain" if name in ("Chunks", "Rim", "Skyline") else "rest"
        sizes[part] += len(groups[part].compress(field))
        if name in ("Before", "End") and kind == 3:
            report[name] = struct.unpack(">i", payload)[0]
        if name == "Chunks" and kind == 9:
            report["chunks"] = struct.unpack(">i", payload[1:5])[0]
    # Independent compression resets the dictionary. These two numbers need not sum to file_bytes.
    for part, compressor in groups.items():
        report[part + "_gzip_bytes"] = sizes[part] + len(compressor.flush())
    return report


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("photos", type=Path, nargs="+")
    for path in parser.parse_args().photos:
        print(json.dumps(measure(path), ensure_ascii=False))
