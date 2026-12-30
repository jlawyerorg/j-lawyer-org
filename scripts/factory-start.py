#!/usr/bin/env python3
"""Starts a job in Orca for issues released with the label "factory".

Runs on the Orca server from a systemd user timer and uses no model tokens. A job starts if
the maintainer set the label, title and text have not changed since and both limits allow it.

Usage: factory-start.py [--dry-run]     (--dry-run only prints what would happen)

Configuration: $FACTORY_CONFIG or ~/.config/j-lawyer-factory/config (KEY=value), see
openspec/changes/add-software-factory-workflow/orca-setup.md.
"""
import fcntl
import json
import os
import re
import shlex
import subprocess
import sys
import time
import unicodedata
from pathlib import Path

RELEASED, ACTIVE, ERROR = "factory", "factory-aktiv", "factory-fehler"
# written into the git directory of a job worktree, by this script and by /factory:job
MARKER = "factory-job"
HOME = Path.home()
CONFIG = Path(os.environ.get("FACTORY_CONFIG", HOME / ".config/j-lawyer-factory/config"))
CACHE = Path(os.environ.get("FACTORY_CACHE", HOME / ".cache/j-lawyer-factory"))
STATUS_SCRIPT = Path(os.environ.get("FACTORY_STATUS_SCRIPT", Path(__file__).with_name("factory-project-status.sh")))

QUERY = """query($owner:String!,$name:String!){repository(owner:$owner,name:$name){
 released:issues(first:50,states:OPEN,labels:["factory"]){nodes{number title lastEditedAt
  labels(first:50){nodes{name}}
  timelineItems(last:100,itemTypes:[LABELED_EVENT,RENAMED_TITLE_EVENT]){nodes{__typename
   ... on LabeledEvent{createdAt actor{login} label{name}}
   ... on RenamedTitleEvent{createdAt}}}}}
 active:issues(first:100,states:[OPEN,CLOSED],labels:["factory-aktiv"]){nodes{number}}}}"""


class Failure(Exception):
    pass


def log(message):
    print(message, flush=True)


def run(*command, timeout=60):
    try:
        result = subprocess.run(command, capture_output=True, text=True, timeout=timeout, stdin=subprocess.DEVNULL)
    except (OSError, subprocess.TimeoutExpired) as error:
        raise Failure(f"{command[0]} {command[1]}: {type(error).__name__}") from error
    if result.returncode != 0:
        raise Failure(f"{command[0]} {command[1]}: exit {result.returncode}: {result.stderr.strip()[:300]}")
    return result.stdout


def read_json(*command, **options):
    try:
        return json.loads(run(*command, **options))
    except json.JSONDecodeError as error:
        raise Failure(f"{command[0]} {command[1]}: no valid JSON") from error


def read_config():
    try:
        words = shlex.split(CONFIG.read_text(encoding="utf-8"), comments=True)
        config = dict(word.split("=", 1) for word in words)
        config["MAX_WORKING"], config["MAX_OPEN"] = int(config["MAX_WORKING"]), int(config["MAX_OPEN"])
        config["REPOS"] = dict(entry.split("=", 1) for entry in config.get("REPO_LABELS", "").split())
        if not config["MAINTAINER"]:
            raise ValueError("MAINTAINER is empty")
    except (OSError, ValueError, KeyError) as error:
        raise Failure(f"configuration {CONFIG} is missing or invalid: {error!r}") from error
    config.setdefault("ISSUE_REPO", "jlawyerorg/j-lawyer-org")
    config["ORCA_CLI"] = os.path.expanduser(config.get("ORCA_CLI", "orca"))
    config.setdefault("ORCA_PROJECT", "j-lawyer-org")
    config.setdefault("BRANCH_PREFIX", "j-dimension")
    return config


class Starter:
    def __init__(self, config, dry_run):
        self.config, self.dry_run = config, dry_run
        self.state_file = CACHE / "start-state.json"
        # queued: issue -> time of the label already reported to the project
        # starting: issues whose start has begun, to detect an aborted run
        self.state = {"queued": {}, "starting": []}
        if self.state_file.exists():
            try:
                self.state.update(json.loads(self.state_file.read_text(encoding="utf-8")))
            except ValueError:
                log("state file is damaged, starting with an empty one")

    def save(self):
        if not self.dry_run:
            temporary = self.state_file.with_suffix(".tmp")
            temporary.write_text(json.dumps(self.state), encoding="utf-8")
            temporary.replace(self.state_file)

    def label(self, number, add=(), remove=()):
        if self.dry_run:
            log(f"#{number}: would change labels: {' '.join(['+' + n for n in add] + ['-' + n for n in remove])}")
            return
        # REST instead of "gh issue edit": older gh versions fail on the retired classic projects
        labels = f"repos/{self.config['ISSUE_REPO']}/issues/{number}/labels"
        for name in add:
            run("gh", "api", "-X", "POST", labels, "-f", f"labels[]={name}")
        for name in remove:
            try:
                run("gh", "api", "-X", "DELETE", f"{labels}/{name}")
            except Failure as error:
                if "HTTP 404" not in str(error):  # 404: the label is already gone
                    raise

    # --- state of GitHub and Orca -------------------------------------------------------------

    def issues(self):
        owner, name = self.config["ISSUE_REPO"].split("/")
        data = read_json("gh", "api", "graphql", "-f", f"query={QUERY}", "-f", f"owner={owner}", "-f", f"name={name}")
        repository = data["data"]["repository"]
        return repository["released"]["nodes"], [node["number"] for node in repository["active"]["nodes"]]

    def workspaces(self):
        result = read_json(self.config["ORCA_CLI"], "worktree", "ps", "--limit", "500", "--json")["result"]
        # an incomplete list would look like deleted workspaces and free places
        if result.get("truncated") or not isinstance(result.get("worktrees"), list):
            raise Failure("Orca returned an incomplete list of workspaces")
        return [w for w in result["worktrees"] if not w.get("isMainWorktree") and not w.get("isArchived")]

    @staticmethod
    def git_dir(path):
        for folder in (Path(path), Path(path) / "j-lawyer-org"):
            if (folder / ".git").exists():
                return Path(run("git", "-C", str(folder), "rev-parse", "--absolute-git-dir").strip())
        return None

    def is_job(self, workspace):
        directory = self.git_dir(workspace.get("path") or "/nonexistent")
        return directory is not None and (directory / MARKER).exists()

    @staticmethod
    def is_working(workspace):
        agents = workspace.get("agents") or []
        if agents:
            return any(agent.get("state") == "working" for agent in agents)
        return bool(workspace.get("liveTerminalCount"))  # setup is running, no agent yet

    # --- rules --------------------------------------------------------------------------------

    def release_time(self, issue):
        """Time of the valid release, or None with the reason logged."""
        events = issue["timelineItems"]["nodes"]
        labeled = [e for e in events if e["__typename"] == "LabeledEvent" and e["label"]["name"] == RELEASED]
        if not labeled:
            log(f"#{issue['number']}: not started, the label event was not found")
            return None
        last = max(labeled, key=lambda event: event["createdAt"])
        if (last["actor"] or {}).get("login") != self.config["MAINTAINER"]:
            log(f"#{issue['number']}: not started, the label was not set by the maintainer")
            return None
        changes = [e["createdAt"] for e in events if e["__typename"] == "RenamedTitleEvent"]
        changes.append(issue["lastEditedAt"] or "")
        if max(changes) >= last["createdAt"]:
            log(f"#{issue['number']}: not started, title or text changed after the release; set the label again")
            return None
        return last["createdAt"]

    def repositories(self, issue):
        names = {node["name"] for node in issue["labels"]["nodes"]}
        wanted = sorted(n for n in names if n.startswith(RELEASED + "-") and n not in (ACTIVE, ERROR))
        unknown = [name for name in wanted if name not in self.config["REPOS"]]
        if unknown:
            raise Failure(f"unknown repository label: {', '.join(unknown)}")
        return [self.config["REPOS"][name] for name in wanted]

    def workspace_name(self, issue):
        title = re.sub(r"^\s*\[[^\]]*\]\s*", "", issue["title"])
        for umlaut, text in (("ä", "ae"), ("ö", "oe"), ("ü", "ue"), ("ß", "ss")):
            title = title.lower().replace(umlaut, text)
        title = unicodedata.normalize("NFKD", title).encode("ascii", "ignore").decode()
        slug = re.sub(r"[^a-z0-9]+", "-", title)[:30].strip("-")
        return "-".join(part for part in ("issue", str(issue["number"]), slug) if part)

    # --- actions ------------------------------------------------------------------------------

    def clean_up(self, active, workspaces):
        linked = {w.get("linkedIssue") for w in workspaces}
        for number in active:
            if number in linked:
                continue
            if number in self.state["starting"]:
                log(f"#{number}: the last start was aborted")
                self.label(number, add=[ERROR], remove=[ACTIVE])
            else:
                log(f"#{number}: workspace deleted, job finished")
                self.label(number, remove=[ACTIVE])
        self.state["starting"] = []
        self.save()

    def report_queued(self, number, released_at):
        if self.state["queued"].get(str(number)) == released_at:
            return
        if self.dry_run:
            log(f"#{number}: would be set to the released status in the project")
            return
        try:
            run(str(STATUS_SCRIPT), str(number), "released")
        except Failure as error:
            log(f"#{number}: project status not set: {error}")
        self.state["queued"][str(number)] = released_at
        self.save()

    def start(self, issue, repositories):
        number, name = issue["number"], self.workspace_name(issue)
        command = [self.config["ORCA_CLI"], "worktree", "create", "--project", self.config["ORCA_PROJECT"],
                   "--issue", str(number), "--name", name, "--branch", f"{self.config['BRANCH_PREFIX']}/{name}"]
        if repositories:
            for repository in (self.config["ORCA_PROJECT"], *repositories):
                command += ["--member", repository]
        else:
            command += ["--base-branch", "origin/master"]
        command += ["--no-parent", "--setup", "run", "--agent", "claude", "--surface", "terminal",
                    "--prompt", f"/factory:job #{number}", "--json"]
        if self.dry_run:
            log(f"#{number}: would start: {shlex.join(command)}")
            return
        self.state["starting"].append(number)
        self.save()
        stale = [ERROR] if any(n["name"] == ERROR for n in issue["labels"]["nodes"]) else []
        # the label changes first: whatever happens next, one release starts at most one job
        self.label(number, add=[ACTIVE], remove=[RELEASED, *stale])
        try:
            read_json(*command, timeout=300)
        except Failure as error:
            log(f"#{number}: {error}")
        workspace = next((w for w in self.workspaces() if w.get("linkedIssue") == number), None)
        if workspace is None:
            self.label(number, add=[ERROR], remove=[ACTIVE])
            log(f"#{number}: start failed")
        else:
            directory = self.git_dir(workspace["path"])
            if directory:
                (directory / MARKER).touch()
            log(f"#{number}: started in {workspace['path']}")
        self.state["starting"].remove(number)
        self.save()

    def run(self):
        released, active = self.issues()
        if not released and not active:
            return
        workspaces = self.workspaces()
        self.clean_up(active, workspaces)

        candidates = []
        for issue in released:
            released_at = self.release_time(issue)
            if released_at is None:
                continue
            try:
                candidates.append((released_at, issue, self.repositories(issue)))
            except Failure as error:
                log(f"#{issue['number']}: {error}")
                self.label(issue["number"], add=[ERROR], remove=[RELEASED])
                continue
            self.report_queued(issue["number"], released_at)

        jobs = [w for w in workspaces if self.is_job(w)]
        working, opened = sum(map(self.is_working, jobs)), len(jobs)
        for _, issue, repositories in sorted(candidates, key=lambda candidate: candidate[0]):
            number = issue["number"]
            if any(w.get("linkedIssue") == number for w in workspaces):
                log(f"#{number}: already has a workspace, no second job")
                self.label(number, add=[ACTIVE], remove=[RELEASED])
            elif working >= self.config["MAX_WORKING"] or opened >= self.config["MAX_OPEN"]:
                log(f"#{number}: waits, {working} of {self.config['MAX_WORKING']} working, "
                    f"{opened} of {self.config['MAX_OPEN']} open")
            else:
                self.start(issue, repositories)
                working, opened = working + 1, opened + 1


def main():
    arguments = sys.argv[1:]
    if arguments not in ([], ["--dry-run"]):
        print(__doc__, file=sys.stderr)
        return 2
    try:
        config = read_config()
        CACHE.mkdir(parents=True, exist_ok=True)
        with open(CACHE / "start.lock", "w", encoding="utf-8") as lock:
            try:
                fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                log("another run is active")
                return 0
            Starter(config, bool(arguments)).run()
    except Failure as error:
        log(f"ERROR {time.strftime('%F %T')} {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
