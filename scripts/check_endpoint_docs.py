#!/usr/bin/env python3
"""A section of docs/endpoints is reviewed when the code it names changes.

Compares the working folder with where the branch left origin/main. Each section names its classes in its "Code" line:

- the endpoint or its use case changed, and the section did not: it fails;
- a class with shared rules changed (an aggregate, a guard): it lists the sections that name it, without failing.

When the change alters nothing of what the section says, DOCS_REVIEWED=1 turns the failure into a warning. The reason
is written on the issue.
"""
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = "docs/endpoints"
SECTION = re.compile(r"^## ((?:GET|POST|PUT|PATCH|DELETE) /\S*)$", re.M)
CODE = re.compile(r"^\*\*Code:\*\* (.+)$", re.M)


def git(*args, check=True):
    result = subprocess.run(["git", "-C", str(ROOT), *args], capture_output=True, text=True)
    if check and result.returncode:
        sys.exit(f"check_endpoint_docs: git {args[0]} failed: {result.stderr.strip()}")
    return result.stdout if result.returncode == 0 else ""


def sections(text):
    """{endpoint: text of its section}"""
    marks = list(SECTION.finditer(text))
    starts = [m.start() for m in re.finditer(r"^## ", text, re.M)] + [len(text)]
    return {m[1]: text[m.start():min(s for s in starts if s > m.start())].strip() for m in marks}


def main():
    base = git("merge-base", "origin/main", "HEAD").strip()
    changed = set(git("diff", "--name-only", "--no-renames", base).splitlines())
    changed |= set(git("ls-files", "--others", "--exclude-standard").splitlines())
    changed_classes = {Path(f).stem for f in changed if f.endswith(".java") and "/src/main/java/" in f}

    failures, shared = [], {}
    for page in sorted((ROOT / DOCS).glob("*.md")):
        name = f"{DOCS}/{page.name}"
        before = sections(git("show", f"{base}:{name}", check=False))
        for endpoint, text in sections(page.read_text()).items():
            code = CODE.search(text)
            classes = re.findall(r"`(\w+)", code[1]) if code else []
            own = {c for i, c in enumerate(classes) if i == 0 or c.endswith("ServiceCase")}
            for c in (set(classes) - own) & changed_classes:
                shared.setdefault(c, []).append(f"{name}: {endpoint}")
            touched = sorted(own & changed_classes)
            if touched and before.get(endpoint) == text:
                failures.append(f"{name}: {endpoint}  ({', '.join(touched)} changed)")

    for c, where in sorted(shared.items()):
        print(f"{c} changed. Check whether these sections are still true:")
        print("".join(f"  - {w}\n" for w in where), end="")
    if failures:
        print("The code of these endpoints changed and their section did not. Read each one again and update it:")
        print("".join(f"  - {f}\n" for f in failures), end="")
        if os.environ.get("DOCS_REVIEWED") == "1":
            print("DOCS_REVIEWED=1: taken as reviewed. Write the reason on the issue.")
            return 0
        print("If what they say is still true, run it with DOCS_REVIEWED=1 and write the reason on the issue.")
        return 1
    print("Endpoint guide: no section is behind its code.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
