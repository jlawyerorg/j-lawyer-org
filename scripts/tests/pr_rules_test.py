#!/usr/bin/env python3
# Copyright (C) 2026 Jens Kutschke
#
# This file is part of j-lawyer.org, licensed under the GNU Affero General Public License,
# version 3 or later. See the LICENSE file.
"""Tests license-header.py and openspec-archive-check.py in throwaway repositories."""
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent.parent
LICENSE = (SCRIPTS.parent / "LICENSE").read_text(encoding="utf-8")
FULL = "/*\n" + LICENSE.replace("*/", "") + "\n */\n"
CODE = "package a;\n\n/** Büro */\npublic class A {\n}\n"


class RulesTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        (self.root / "scripts").mkdir()
        for name in ("license-header.py", "openspec-archive-check.py"):
            shutil.copy(SCRIPTS / name, self.root / "scripts")
        (self.root / "LICENSE").write_text(LICENSE, encoding="utf-8")
        self.git("init", "-q", "-b", "master")
        self.git("config", "user.name", "test")
        self.git("config", "user.email", "test@example.invalid")
        self.write("Alt.java", FULL + CODE)
        self.write("Unberührt.java", FULL + CODE)
        self.write("Verschoben.java", FULL + CODE.replace("A", "V") + "// eindeutig\n")
        self.write("openspec/changes/alt/tasks.md", "- [x] 1.1 fertig\n")
        self.write("openspec/changes/neu/tasks.md", "- [x] 1.1 a\n- [ ] 1.2 b\n")
        self.commit()
        self.git("switch", "-q", "-c", "auftrag")

    def git(self, *arguments):
        subprocess.run(["git", "-C", str(self.root), *arguments], check=True, capture_output=True)

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "x")

    def write(self, name, text):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(text.encode("utf-8"))

    def read(self, name):
        return (self.root / name).read_bytes().decode("utf-8")

    def call(self, script, *arguments, expected=0):
        result = subprocess.run([sys.executable, str(self.root / "scripts" / script), "--base", "master", *arguments],
                                cwd=self.root, capture_output=True, text=True)
        self.assertEqual(expected, result.returncode, result.stdout + result.stderr)
        return result.stdout

    def header(self, *arguments, **options):
        return self.call("license-header.py", *arguments, **options)

    def test_new_and_changed_files_only(self):
        self.write("Alt.java", FULL + CODE + "// geändert\n")
        self.write("Neu.java", CODE)
        self.git("mv", "Verschoben.java", "Woanders.java")
        self.commit()
        self.write("Unversioniert.java", CODE)
        output = self.header("--check", expected=1)
        self.assertEqual(3, output.count("header missing"), output)
        self.assertTrue(self.read("Neu.java").startswith("package"))
        self.header()
        for name, code in (("Alt.java", CODE + "// geändert\n"), ("Neu.java", CODE)):
            self.assertTrue(self.read(name).startswith("/*\n * Copyright (C) 2026 Jens Kutschke\n"))
            self.assertTrue(self.read(name).endswith(" */\n" + code), name)
        self.assertTrue(self.read("Unberührt.java").startswith(FULL))
        self.assertEqual("", self.header("--check"))

    def test_windows_line_endings_are_kept(self):
        self.write("Neu.java", (FULL + CODE).replace("\n", "\r\n"))
        self.header()
        self.assertNotIn("\n", self.read("Neu.java").replace("\r\n", ""))

    def test_later_year_is_accepted(self):
        self.write("Neu.java", CODE)
        self.header()
        self.write("Neu.java", self.read("Neu.java").replace("(C) 2026", "(C) 2027"))
        self.assertEqual("", self.header("--check"))

    def test_class_comment_is_kept(self):
        self.write("Neu.java", "/** Beschreibung */\nclass A {}\n")
        self.header()
        self.assertTrue(self.read("Neu.java").endswith(" */\n\n/** Beschreibung */\nclass A {}\n"))

    def test_netbeans_template_is_replaced(self):
        self.write("Neu.java", "/*\n * Click nbfs://nbhost/x/license-default.txt to change this license\n */\n" + CODE)
        self.header()
        self.assertNotIn("nbfs", self.read("Neu.java"))

    def test_older_short_notices_are_replaced(self):
        for notice in ("Copyright (C) j-lawyer.org\n * Licensed under the GNU Affero General Public License, version 3.\n"
                       " * See the LICENSE file distributed with this project.",
                       "GNU AFFERO GENERAL PUBLIC LICENSE\n * Version 3, 19 November 2007"):
            self.write("Neu.java", f"/*\n * {notice}\n */\n{CODE}")
            self.header()
            self.assertEqual("", self.header("--check"))

    def test_notice_of_another_author_is_kept(self):
        for notice in ("/*\n * Copyright 2013 Fremde Person\n * Licensed under the Apache License\n */\n",
                       "/*\n * Copyright (C) 2020 Fremde Person\n */\n"):
            self.write("Neu.java", notice + CODE)
            self.assertIn("kept", self.header())
            self.assertIn("kept", self.header("--check"))
            self.assertEqual(notice + CODE, self.read("Neu.java"))

    def test_mixed_comment_needs_manual_work(self):
        for notice in (FULL.replace("/*\n", "/*\n Copyright (C) 2019 Fremde Person\n", 1),
                       FULL.replace("\n */", "\n Prüft Anrufe\n */"),
                       "/*\n * Copyright (C) 2026 j-lawyer.org\n * Prüft die Zuordnung der Anrufe.\n */\n"):
            self.write("Neu.java", notice + CODE)
            self.assertIn("by hand", self.header(expected=1))
            self.assertEqual(notice + CODE, self.read("Neu.java"))

    def test_unclosed_header_is_never_touched(self):
        notice = "/*\n * Copyright (C) j-lawyer.org\n * Licensed under the GNU Affero General Public License, version 3.\n"
        for code in (CODE, "package a;\nclass A {}\n"):  # with and without a later comment end
            self.write("Neu.java", notice + code)
            self.assertIn("by hand", self.header(expected=1))
            self.assertEqual(notice + code, self.read("Neu.java"))

    def test_base_must_be_a_known_branch(self):
        for script in ("license-header.py", "openspec-archive-check.py"):
            for value in ("--all", "gibt-es-nicht"):
                self.call(script, f"--base={value}", expected=1)

    def test_completed_change_must_be_archived(self):
        self.assertEqual("", self.call("openspec-archive-check.py"))
        self.write("openspec/changes/neu/design.md", "x\n")
        self.commit()
        self.assertEqual("", self.call("openspec-archive-check.py"))
        self.write("openspec/changes/neu/tasks.md", "- [x] 1.1 a\n- [x] 1.2 b\n")
        self.commit()
        output = self.call("openspec-archive-check.py", expected=1)
        self.assertIn("openspec archive neu --yes", output)
        self.assertNotIn("alt", output)
        (self.root / "openspec/changes/archive").mkdir()
        self.git("mv", "openspec/changes/neu", "openspec/changes/archive/2026-12-31-neu")
        self.commit()
        self.assertEqual("", self.call("openspec-archive-check.py"))


if __name__ == "__main__":
    unittest.main()
