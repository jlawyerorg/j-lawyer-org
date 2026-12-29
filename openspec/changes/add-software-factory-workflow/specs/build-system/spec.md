## ADDED Requirements

### Requirement: Automated Tests as Pull Request Gate
The pull request workflow SHALL execute the unit tests of all reactor modules and MUST fail when a test fails. Tests that require an external server MUST NOT decide the result of the gate.

#### Scenario: Failing unit test
- **WHEN** a pull request contains a change that makes a unit test fail
- **THEN** the pull request workflow fails and the test reports are available from the workflow run

#### Scenario: Pull request from a fork
- **WHEN** the workflow runs for a fork and repository secrets are unavailable
- **THEN** all tests that need no secrets run and decide the result

#### Scenario: External server unavailable
- **WHEN** an external FTP, SMB or Sipgate endpoint is unreachable
- **THEN** the gate does not fail for that reason

### Requirement: No Image Publication with Failing Tests
The main build workflow SHALL execute the same unit tests before publishing and MUST NOT push Docker images when one of them fails.

#### Scenario: Red test on master
- **WHEN** a commit on `master` makes a unit test fail
- **THEN** the workflow fails before the Docker images are built and pushed

#### Scenario: Green tests on master
- **WHEN** all unit tests pass on `master`
- **THEN** the workflow publishes the Docker images as before

### Requirement: Truthful Test Baseline
The unit tests SHALL pass on an unmodified `master` checkout without external credentials. A test that cannot run in the current environment MUST be reported as skipped, not as passed. A test disabled because of a known defect MUST reference an issue.

#### Scenario: Clean checkout without credentials
- **WHEN** a developer runs the tests on an unmodified checkout with no integration credentials set
- **THEN** no test fails and the credential-dependent tests are reported as skipped

#### Scenario: Office template tests
- **WHEN** the ODF and DOCX tests of `j-lawyer-server-ejb` run in the Maven layout
- **THEN** they find their templates and leave the versioned template files unchanged
