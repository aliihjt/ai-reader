"""Prints one version's section of CHANGELOG.md (the release notes CI publishes)."""
import pathlib
import sys


def notes(version: str, changelog: str) -> str:
    out, inside = [], False
    for line in changelog.splitlines():
        if line.startswith("## "):
            if inside:
                break
            inside = line[3:].split()[0].lstrip("v") == version
            continue
        if inside:
            out.append(line)
    return "\n".join(out).strip()


if __name__ == "__main__":
    text = (pathlib.Path(__file__).resolve().parent.parent / "CHANGELOG.md").read_text(encoding="utf-8")
    print(notes(sys.argv[1], text) or "AI Reader " + sys.argv[1])
