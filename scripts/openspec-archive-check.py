#!/usr/bin/env python3
# Copyright (C) 2026 Jens Kutschke
#
# This file is part of j-lawyer.org, licensed under the GNU Affero General Public License,
# version 3 or later. See the LICENSE file.
"""Fails if this branch completes an OpenSpec change without archiving it.

Usage: openspec-archive-check.py [--base <ref>]     (default: origin/master)

Only changes touched since the merge base count, so an old one does not block other work.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path


def git(*arguments):
    return subprocess.run(["git", *arguments], check=True, capture_output=True, text=True).stdout


def git_ref(value):
    """Accepts branch names and commit ids only, so that the value cannot act as a git option."""
    if not re.fullmatch(r"\w[\w./-]*", value):
        raise argparse.ArgumentTypeError(f"not a branch or commit: {value}")
    return value


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--base", type=git_ref, default="origin/master")
    base = git("merge-base", "--end-of-options", parser.parse_args().base, "HEAD").strip()
    root = Path(git("rev-parse", "--show-toplevel").strip())
    changes = root / "openspec" / "changes"
    names = git("-C", str(root), "diff", "--name-only", "-z", "--no-renames", base, "--", "openspec/changes").split("\0")
    names += git("-C", str(root), "ls-files", "-o", "--exclude-standard", "-z", "--", "openspec/changes").split("\0")
    failed = 0
    for change in sorted({name.split("/")[2] for name in names if name.count("/") > 2} - {"archive"}):
        tasks = changes / change / "tasks.md"
        if not tasks.is_file():
            continue
        marks = re.findall(r"^\s*[-*] \[([ xX])\]", tasks.read_text(encoding="utf-8"), re.M)
        if marks and " " not in marks:
            failed = 1
            print(f"All tasks of {change} are done, but it is not archived. Run: openspec archive {change} --yes")
    return failed


if __name__ == "__main__":
    sys.exit(main())
