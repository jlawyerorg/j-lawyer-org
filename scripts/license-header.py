#!/usr/bin/env python3
# Copyright (C) 2026 Jens Kutschke
#
# This file is part of j-lawyer.org, licensed under the GNU Affero General Public License,
# version 3 or later. See the LICENSE file.
"""Puts the compact AGPLv3 header into new and changed Java files.

Usage: license-header.py [--check] [--base <branch>] [<file>...]

Without files, it covers everything that differs from the merge base with <branch> (default:
origin/master), including uncommitted and untracked files. --check changes nothing and
exits with 1 if a header is missing. Notices of other authors are kept and reported.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

HEADER = """/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */"""
ROOT = Path(__file__).resolve().parent.parent
OK, REPLACE, INSERT, FOREIGN, MANUAL = "ok", "replace", "insert", "foreign", "manual"
OWN_HOLDER = re.compile(r"(\d{4},? )?(Jens Kutschke|j-lawyer\.org|Free Software Foundation|<year>)")


def words(comment):
    text = comment.strip().removeprefix("/").removesuffix("/")
    return " ".join(" ".join(line.strip().strip("*") for line in text.splitlines()).split())


STANDARD = words(HEADER)
LICENSE_WORDS = set((ROOT / "LICENSE").read_text(encoding="utf-8").split())
# Everything that older headers of this project consist of. A comment made up of nothing else can go.
OWN_PHRASES = [re.compile(phrase, re.I) for phrase in (
    re.escape(STANDARD.split("This file is part of j-lawyer.org. ")[1])
    .replace(re.escape("j-lawyer.org"), r"(j-lawyer\.org|this program)"),
    r"Copyright \(C\) 2007 Free Software Foundation, Inc\. <https?://fsf\.org/>",
    r"Everyone is permitted to copy and distribute verbatim copies of this license document, "
    r"but changing it is not allowed\.",
    r"This file is part of j-lawyer\.org[.,]",
    r"Licensed under the GNU Affero General Public License(, version 3| v3)?\.?",
    r"\(?see the (project )?LICENSE file( distributed with this project| in the project root)?\)?\.",
    r"GNU AFFERO GENERAL PUBLIC LICENSE( Version 3, 19 November 2007| v3)?",
    r"Copyright \(C\) (\d{4},? )?(Jens Kutschke|j-lawyer\.org)",
    r"To change this license header, choose License Headers in Project Properties\.",
    r"To change this template file, choose Tools \| Templates and open the template in the editor\.",
    r"Click nbfs://\S+ to (change this license|edit this template)")]


def classify(comment):
    """Decides what to do with the first comment of a file."""
    text = words(comment)
    if re.sub(r"\(C\) \d{4}", "(C) 2026", text) == STANDARD:
        return OK
    holders = re.findall(r"Copyright (?:\(C\) |© )?(?=\d{4}|<year>|[A-Z]|j-lawyer)(.{0,60})", text)
    if "TERMS AND CONDITIONS" in text and "AFFERO" in text:
        # words inside the text may be damaged by a past refactoring; names or notes were not added there
        plain = text.startswith("GNU AFFERO GENERAL PUBLIC LICENSE") and text.endswith("gnu.org/licenses/>.")
        unknown = {word for word in text.split() if word not in LICENSE_WORDS}
        return REPLACE if plain and len(unknown) <= 12 and all(map(OWN_HOLDER.match, holders)) else MANUAL
    if re.search("Apache License|MIT License|BSD", text) or not all(map(OWN_HOLDER.match, holders)):
        return FOREIGN
    rest = text
    for phrase in OWN_PHRASES:
        rest = phrase.sub("", rest)
    if not rest.strip():
        return REPLACE
    return MANUAL if holders or re.search(r"Affero|licen[sc]e", text, re.I) else INSERT


def with_header(source, old_end):
    """Puts the header in place of the old comment, which ends at old_end, or in front of the code."""
    newline = "\r\n" if "\r\n" in source else "\n"
    if old_end is None:
        code = source.lstrip("\ufeff\r\n")
        rest = newline * (1 if code.startswith("package") else 2) + code
    else:
        rest = source[old_end:]
    return HEADER.replace("\n", newline) + rest


def process(path, check):
    """Returns the state of the file; writes the header unless check is set."""
    source = path.read_bytes().decode("utf-8")
    comment = re.match(r"\ufeff?\s*(/\*.*?\*/)", source, re.S)
    if comment:
        state = classify(comment.group(1))
    else:  # an opened comment without an end needs a look, everything else has no comment
        state = MANUAL if source.lstrip("\ufeff \t\r\n").startswith("/*") else INSERT
    if state in (REPLACE, INSERT) and not check:
        path.write_bytes(with_header(source, comment.end() if state == REPLACE else None).encode("utf-8"))
    return state


def git(*arguments):
    return subprocess.run(["git", "-C", str(ROOT), *arguments], check=True, capture_output=True, text=True).stdout


def known_branch(name):
    """Returns the branch as git lists it, so that no other value can reach a git command."""
    for branch in git("for-each-ref", "--format=%(refname:short)", "refs/heads", "refs/remotes").splitlines():
        if branch == name:
            return branch
    sys.exit(f"unknown branch: {name}")


def changed_files(base):
    start = git("merge-base", known_branch(base), "HEAD").strip()
    fields = git("diff", "--name-status", "-z", "-M", "--diff-filter=ACMR", start).split("\0")
    files = []
    while len(fields) > 1:
        status = fields.pop(0)
        names = [fields.pop(0) for _ in range(2 if status[0] in "RC" else 1)]
        if status != "R100":  # moved without any change
            files.append(names[-1])
    files += git("ls-files", "--others", "--exclude-standard", "-z").split("\0")
    return [ROOT / name for name in files if name.endswith(".java")]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--base", default="origin/master")
    parser.add_argument("files", nargs="*", type=Path)
    options = parser.parse_args()
    failed = 0
    for path in options.files or changed_files(options.base):
        state = process(path, options.check)
        if state == FOREIGN:
            print(f"kept, notice of another author: {path}")
        elif state == MANUAL:
            failed += 1
            print(f"please fix by hand, the first comment mixes a license notice with other text or is not closed: {path}")
        elif state != OK:
            failed += options.check
            print(f"{'header missing' if options.check else 'header set'}: {path}")
    if failed and options.check:
        print("\nTo fix this, run: scripts/license-header.py")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
