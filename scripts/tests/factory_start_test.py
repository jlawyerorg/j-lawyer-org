#!/usr/bin/env python3
"""Tests factory-start.py with simulated gh and orca commands, without network access."""
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent.parent / "factory-start.py"
# One program plays gh, orca and the status script; the world is a JSON file.
FAKE = '''#!%s
import json,os,sys,time,subprocess
from pathlib import Path
p=Path(os.environ["WORLD"]); w=json.loads(p.read_text()); a=sys.argv[1:]; me=Path(sys.argv[0]).name
w["calls"].append([me,*a])
def done(code=0):
    p.write_text(json.dumps(w)); sys.exit(code)
if me in w["fail"] or " ".join([me,*a[:2]]) in w["fail"]:
    print("simulated failure",file=sys.stderr); done(1)
if me=="gh" and a[1]=="graphql":
    r=[i for i in w["issues"] if "factory" in i["labels"] and i["state"]=="OPEN"]
    print(json.dumps({"data":{"repository":{
      "released":{"nodes":[{"number":i["number"],"title":i["title"],"lastEditedAt":i.get("edited"),
        "labels":{"nodes":[{"name":n} for n in i["labels"]]},
        "timelineItems":{"nodes":[{"__typename":"LabeledEvent","createdAt":i["at"],"actor":{"login":i["by"]},"label":{"name":"factory"}}]
          +([{"__typename":"RenamedTitleEvent","createdAt":i["renamed"]}] if "renamed" in i else [])}} for i in r]},
      "active":{"nodes":[{"number":i["number"]} for i in w["issues"] if "factory-aktiv" in i["labels"]]}}}}))
elif me=="gh":
    n,_,name=a[3].split("/issues/")[1].partition("/labels"); i=next(i for i in w["issues"] if str(i["number"])==n)
    if a[2]=="POST": i["labels"]=sorted({*i["labels"],a[5].split("=")[1]})
    elif name[1:] in i["labels"]: i["labels"].remove(name[1:])
    else: print("gh: Label does not exist (HTTP 404)",file=sys.stderr); done(1)
elif me=="orca" and a[1]=="ps":
    print(json.dumps({"result":{"worktrees":w["workspaces"],"truncated":w["truncated"]}}))
elif me=="orca":
    if w["create"]!="fails":
        d=Path(os.environ["ROOT"])/a[a.index("--name")+1]; d.mkdir(); subprocess.run(["git","init","-q",str(d)],check=True)
        w["workspaces"].append({"path":str(d),"linkedIssue":int(a[a.index("--issue")+1]),"agents":[],"liveTerminalCount":2})
    if w["create"]=="slow": p.write_text(json.dumps(w)); time.sleep(2)
    if w["create"]!="ok" and w["create"]!="slow": print("timeout",file=sys.stderr); done(1)
    print("{}")
done()
''' % sys.executable


class FactoryStartTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        (self.root / "bin").mkdir()
        for name in ("gh", "orca", "status"):
            (self.root / "bin" / name).write_text(FAKE)
            (self.root / "bin" / name).chmod(0o755)
        self.config()
        self.world = {"issues": [], "workspaces": [], "calls": [], "fail": [], "create": "ok", "truncated": False}
        self.env = dict(os.environ, PATH=f"{self.root / 'bin'}:{os.environ['PATH']}", ROOT=str(self.root),
                        WORLD=str(self.root / "world"), FACTORY_CONFIG=str(self.root / "config"),
                        FACTORY_CACHE=str(self.root / "cache"), FACTORY_STATUS_SCRIPT=str(self.root / "bin/status"))

    def config(self, working=1, opened=3):
        (self.root / "config").write_text(f'# test\nMAINTAINER=chef\nMAX_WORKING={working}\nMAX_OPEN={opened}\n'
                                          'STATUS_WORKING="In Progress"\nREPO_LABELS="factory-repo-a=geheim"\n')

    def issue(self, number, labels=("factory",), **values):
        issue = {"number": number, "title": f"[BUG] Büro & Ähnliches $(id) {number}", "state": "OPEN", "by": "chef",
                 "at": f"2026-12-30T10:00:{number:02}Z", "labels": list(labels), **values}
        self.world["issues"].append(issue)

    def workspace(self, name, state=None, issue=None, job=True):
        folder = self.root / name
        subprocess.run(["git", "init", "-q", str(folder)], check=True)
        if job:
            (folder / ".git/factory-job").touch()
        self.world["workspaces"].append({"path": str(folder), "linkedIssue": issue, "liveTerminalCount": 0,
                                         "agents": [{"state": state}] if state else []})

    def start(self, *arguments, expected=0):
        self.world["calls"] = []
        (self.root / "world").write_text(json.dumps(self.world))
        result = subprocess.run([sys.executable, str(SCRIPT), *arguments], env=self.env, capture_output=True, text=True)
        self.assertEqual(expected, result.returncode, result.stdout + result.stderr)
        self.world = json.loads((self.root / "world").read_text())
        return result.stdout

    def labels(self, number):
        return sorted(next(i for i in self.world["issues"] if i["number"] == number)["labels"])

    def created(self):
        return [c for c in self.world["calls"] if c[:3] == ["orca", "worktree", "create"]]

    def status_calls(self):
        return [c[1:] for c in self.world["calls"] if c[0] == "status"]

    def test_release_starts_one_job(self):
        self.issue(1)
        self.start()
        command = self.created()[0]
        self.assertEqual("issue-1-buero-aehnliches-id-1", command[command.index("--name") + 1])
        self.assertEqual("/factory:job #1", command[command.index("--prompt") + 1])
        self.assertIn("origin/master", command)
        self.assertEqual(["factory-aktiv"], self.labels(1))
        self.assertEqual([["1", "released"]], self.status_calls())
        self.assertTrue((self.root / "issue-1-buero-aehnliches-id-1/.git/factory-job").exists())
        self.start()
        self.assertEqual([], self.created())

    def test_label_by_someone_else(self):
        self.issue(1, by="fremd")
        self.assertIn("not set by the maintainer", self.start())
        self.assertEqual(([], [], ["factory"]), (self.created(), self.status_calls(), self.labels(1)))

    def test_text_or_title_changed_after_release(self):
        self.issue(1, edited="2026-12-30T11:00:00Z")
        self.issue(2, renamed="2026-12-30T11:00:00Z")
        self.start()
        self.assertEqual([], self.created() + self.status_calls())

    def test_change_before_release_is_allowed(self):
        self.issue(1, edited="2026-12-30T09:00:00Z", renamed="2026-12-30T09:00:00Z")
        self.start()
        self.assertEqual(1, len(self.created()))

    def test_working_limit_but_queued_once(self):
        self.workspace("a", "working")
        self.issue(1)
        self.assertIn("waits, 1 of 1 working", self.start())
        self.assertEqual(([], [["1", "released"]], ["factory"]), (self.created(), self.status_calls(), self.labels(1)))
        self.start()
        self.assertEqual([], self.status_calls())
        self.world["workspaces"][0]["agents"][0]["state"] = "waiting"
        self.start()
        self.assertEqual(1, len(self.created()))

    def test_open_limit(self):
        for name in "abc":
            self.workspace(name, "done")
        self.issue(1)
        self.assertIn("3 of 3 open", self.start())
        self.assertEqual([], self.created())

    def test_other_workspaces_do_not_count(self):
        for name in "abcd":
            self.workspace(name, "working", job=False)
        self.issue(1)
        self.start()
        self.assertEqual(1, len(self.created()))

    def test_oldest_release_first_and_limit_within_a_run(self):
        self.issue(5)
        self.issue(3)
        self.start()
        self.assertEqual((["factory"], ["factory-aktiv"], 1), (self.labels(5), self.labels(3), len(self.created())))

    def test_simultaneous_runs(self):
        self.issue(1)
        self.world["create"] = "slow"
        (self.root / "world").write_text(json.dumps(self.world))
        first = subprocess.Popen([sys.executable, str(SCRIPT)], env=self.env, stdout=subprocess.PIPE, text=True)
        while "create" not in str(json.loads((self.root / "world").read_text() or '{"calls":""}')["calls"]):
            pass
        second = subprocess.run([sys.executable, str(SCRIPT)], env=self.env, capture_output=True, text=True)
        self.assertIn("another run is active", second.stdout)
        first.communicate()
        self.world = json.loads((self.root / "world").read_text())
        self.assertEqual(1, len(self.created()))

    def test_repository_label(self):
        self.issue(1, labels=("factory", "factory-repo-a", "bug"))
        self.start()
        command = self.created()[0]
        self.assertEqual(["j-lawyer-org", "geheim"], [v for o, v in zip(command, command[1:]) if o == "--member"])
        self.assertNotIn("--base-branch", command)

    def test_unknown_repository_label(self):
        self.issue(1, labels=("factory", "factory-repo-x"))
        self.start()
        self.assertEqual(([], ["factory-fehler", "factory-repo-x"]), (self.created(), self.labels(1)))

    def test_failed_start_and_new_release(self):
        self.issue(1)
        self.world["create"] = "fails"
        self.start()
        self.assertEqual(["factory-fehler"], self.labels(1))
        self.start()
        self.assertEqual([], self.created())
        self.world["create"] = "ok"
        self.world["issues"][0]["labels"].append("factory")
        self.start()
        self.assertEqual(["factory-aktiv"], self.labels(1))

    def test_error_although_workspace_was_created(self):
        self.issue(1)
        self.world["create"] = "timeout"
        self.start()
        self.assertEqual(["factory-aktiv"], self.labels(1))

    def test_label_cannot_be_changed(self):
        self.issue(1)
        self.world["fail"] = ["gh api -X"]
        self.start(expected=1)
        self.assertEqual([], self.created())

    def test_aborted_run(self):
        self.issue(1, labels=("factory-aktiv",))
        (self.root / "cache").mkdir()
        (self.root / "cache/start-state.json").write_text('{"starting":[1]}')
        self.start()
        self.assertEqual(["factory-fehler"], self.labels(1))

    def test_deleted_workspace_of_closed_issue(self):
        self.issue(1, labels=("bug", "factory-aktiv"), state="CLOSED")
        self.issue(2, labels=("factory-aktiv",))
        self.workspace("b", "done", issue=2)
        self.start()
        self.assertEqual((["bug"], ["factory-aktiv"]), (self.labels(1), self.labels(2)))

    def test_incomplete_or_missing_workspace_list_changes_nothing(self):
        self.issue(1)
        self.issue(2, labels=("factory-aktiv",))
        for values in ({"truncated": True}, {"truncated": False, "fail": ["orca"]}):
            self.world.update(values)
            self.start(expected=1)
            self.assertEqual((["factory"], ["factory-aktiv"], []), (self.labels(1), self.labels(2), self.created()))

    def test_existing_workspace_for_the_issue(self):
        self.issue(1)
        self.workspace("a", "done", issue=1)
        self.start()
        self.assertEqual(([], ["factory-aktiv"]), (self.created(), self.labels(1)))

    def test_project_unavailable(self):
        self.issue(1)
        self.world["fail"] = ["status"]
        self.assertIn("project status not set", self.start())
        self.assertEqual(1, len(self.created()))

    def test_dry_run_changes_nothing(self):
        self.issue(1)
        self.issue(2, labels=("factory-aktiv",))
        self.issue(3, labels=("factory", "factory-repo-x"))
        output = self.start("--dry-run")
        self.assertIn("#1: would start", output)
        self.assertEqual((["factory"], ["factory-aktiv"]), (self.labels(1), self.labels(2)))
        self.assertEqual({("gh", "api", "graphql"), ("orca", "worktree", "ps")}, {tuple(c[:3]) for c in self.world["calls"]})
        self.assertEqual([], self.created())
        self.assertFalse((self.root / "cache/start-state.json").exists())

    def test_idle_run_asks_github_only(self):
        self.start()
        self.assertEqual(1, len(self.world["calls"]))

    def test_invalid_configuration(self):
        (self.root / "config").write_text("MAINTAINER=chef\nMAX_WORKING=viele\nMAX_OPEN=3\n")
        self.assertIn("ERROR", self.start(expected=1))
        self.assertEqual([], self.world["calls"])


if __name__ == "__main__":
    unittest.main()
