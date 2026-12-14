## ADDED Requirements

### Requirement: General Instant Messages From The Assistant
The tool `create_instant_message` SHALL create an instant message (Verfügung) in a case when
`caseId` is given. Without `caseId` it SHALL create a general message without case context. A
`documentId` SHALL only be accepted together with a `caseId` and SHALL belong to that case. The
tool SHALL accept several users to mention, comma separated, in `recipients` in addition to the
single `recipient`. Every mentioned user SHALL be validated against the existing users. The tool
SHALL behave identically on the server and in the desktop client.

#### Scenario: General message without case
- **WHEN** the assistant calls `create_instant_message` with content and recipients but without caseId
- **THEN** a message without case context SHALL be created that mentions every recipient

#### Scenario: Document without case
- **WHEN** the assistant passes a documentId without a caseId
- **THEN** the tool SHALL return an error and create no message

### Requirement: Unbilled Time Entries Filter
The tool `get_open_timesheets` SHALL accept an optional `unbilledOlderThanDays`. When it is given,
the tool SHALL return only open timesheets that have positions without invoice which started more
than that many days ago. For each such timesheet it SHALL also return the number, the sum and the
oldest start date of these positions and the users who recorded them. The tool SHALL behave
identically on the server and in the desktop client.

#### Scenario: Old unbilled entries
- **WHEN** the assistant calls `get_open_timesheets` with `unbilledOlderThanDays=60`
- **THEN** only timesheets with uninvoiced positions started more than 60 days ago SHALL be returned, with count, sum, oldest date and recording users
