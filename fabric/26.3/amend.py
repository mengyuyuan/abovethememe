"""Apply version-specific Java hunks after the mechanical API translations.
Context must match exactly. A changed shared implementation fails the build instead
of silently losing a behaviour. Line numbers can move with unrelated edits.
"""
from pathlib import Path
import difflib
import re
PATCHES = Path(__file__).resolve().parent / "patches"


def apply(path, text):
    patch = PATCHES / path.with_suffix(".patch")
    if not patch.is_file():
        return text
    data = patch.read_text(encoding="utf-8")
    result = []
    offset = 0
    for hunk in re.split(r"^@@ .*?@@.*?\n", data, flags=re.M)[1:]:
        lines = hunk.splitlines(keepends=True)
        old = "".join(line[1:] for line in lines if not line.startswith("+"))
        new = "".join(line[1:] for line in lines if not line.startswith("-"))
        pos = text.find(old,offset)
        if pos < 0 or text.find(old,pos+len(old))!=-1:
            raise ValueError(f"Check {patch}: missing or ambiguous context near {old[:110]!r}")
        result.extend((text[offset:pos],new))
        offset = pos+len(old)
    return "".join(result)+text[offset:]


def diff(path, before, after):
    patch = PATCHES / path.with_suffix(".patch")
    name = path.as_posix()
    for context in (2,4,8,16,32):
        delta = "".join(difflib.unified_diff(before.splitlines(True),after.splitlines(True),
                           fromfile="a/"+name,tofile="b/"+name,n=context))
        patch.parent.mkdir(parents=True,exist_ok=True)
        patch.write_text(delta,encoding="utf-8",newline="\n")
        try:
            if apply(path,before)==after:
                return
        except ValueError:
            pass
    raise ValueError(path)
