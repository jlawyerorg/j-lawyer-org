## ADDED Requirements

### Requirement: Reproducible Orca Worktree Setup
The repository SHALL contain an Orca configuration that prepares a new job worktree before the agent starts. The preparation MUST provide the non-Central Maven artifacts in the worktree and MUST NOT modify tracked files. Each worktree MUST own its copy of these artifacts.

#### Scenario: New job worktree
- **WHEN** Orca creates a worktree for a job with setup enabled
- **THEN** the agent starts only after setup has succeeded, the required artifacts are available, and `git status` reports no changes

#### Scenario: Setup fails
- **WHEN** the required JDK is missing or preparing the artifacts fails
- **THEN** setup ends with an error and the agent does not start on an incomplete worktree

#### Scenario: Worktree without Orca
- **WHEN** a contributor uses a plain git worktree without Orca
- **THEN** the documented build scripts work as before

### Requirement: Remote Execution with Desktop Acceptance
Jobs SHALL run on the paired Orca server and continue while the desktop client is disconnected. Changes to the desktop client's user interface MUST be accepted by the maintainer on a desktop from the draft pull request branch, in a checkout separate from the maintainer's ongoing work.

#### Scenario: Desktop disconnected
- **WHEN** the desktop client disconnects while a job is running
- **THEN** the job continues on the server and its state is available after reconnecting

#### Scenario: User interface change
- **WHEN** a job changes a Swing form
- **THEN** the pull request remains a draft until the maintainer has recorded the desktop acceptance

### Requirement: Guarded Server Permissions
Agents on the Orca server MUST NOT run in a mode that bypasses all permission prompts. The server SHALL be configured to reject force pushes by an agent and to ask before push, pull request creation and merge. Local commits on a job branch MUST NOT require a prompt. The documentation MUST state that these rules prevent mistakes but are not a security boundary while the server uses the maintainer's GitHub login. The server MUST NOT hold client data or credentials for production systems.

#### Scenario: Agent attempts a direct push to master
- **WHEN** an agent on the server runs `git push origin master`
- **THEN** the command waits for the maintainer's approval

#### Scenario: Agent commits on the job branch
- **WHEN** an agent commits its changes in a job worktree
- **THEN** the commit succeeds without a prompt and nothing leaves the server

### Requirement: Job Start by Label
The server SHALL start a job for an open issue in `j-lawyer-org` that carries the release label, provided that the maintainer set the label, the issue text has not changed since, and the job limits allow it. Each release MUST start at most one job. The label MUST NOT count as approval of a proposal, push, pull request, merge or migration. A start that fails MUST be visible on the issue. Checking for released issues MUST NOT consume model tokens.

#### Scenario: Maintainer releases an issue
- **WHEN** the maintainer sets the release label and the limits allow another job
- **THEN** a workspace linked to the issue is created, the agent starts, and the label changes to the active state

#### Scenario: Label set by someone else
- **WHEN** another person sets the release label
- **THEN** no job starts

#### Scenario: Issue edited after release
- **WHEN** the issue title or text changes after the maintainer set the label
- **THEN** no job starts until the maintainer sets the label again

#### Scenario: Limit reached
- **WHEN** an issue is released while a limit is reached
- **THEN** the issue keeps its label and starts later without further action

#### Scenario: Feature request without a proposal
- **WHEN** a released issue needs a proposal under `openspec/AGENTS.md`
- **THEN** the agent writes the proposal and waits for approval before implementation

#### Scenario: Start fails
- **WHEN** the workspace cannot be created or a repository label is unknown
- **THEN** the issue receives the error label and no further attempt is made until the maintainer releases it again

### Requirement: Job Results Survive Workspace Cleanup
Automatic workspace cleanup MUST NOT remove a job worktree that contains uncommitted or unpushed work.

#### Scenario: Cleanup during an open job
- **WHEN** a cleanup runs while a job worktree contains uncommitted changes
- **THEN** the worktree and its changes remain available

### Requirement: Documented Orca Operation
The repository SHALL document the setup of desktop and server, the permission model, the daily job procedure, updating, and troubleshooting for Orca. The documentation MUST NOT contain server addresses, access links or tokens, and MUST name the Orca version it was verified against.

#### Scenario: Server is set up again
- **WHEN** a maintainer sets up a replacement server using only the documentation
- **THEN** a test worktree passes setup and module verification

#### Scenario: Orca behaves differently after an update
- **WHEN** a documented command or setting no longer matches the installed Orca version
- **THEN** the documentation is corrected together with the version it names
