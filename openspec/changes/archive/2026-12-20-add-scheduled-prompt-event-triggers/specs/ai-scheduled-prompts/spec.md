## ADDED Requirements

### Requirement: Event Triggers for New E-Mails, beA Messages and Scans
The system SHALL offer the trigger types "new e-mail", "new beA message" and "new scan" for
scheduled prompts. A schedule with such a trigger SHALL be checked on every poll of the scheduler
queue and SHALL have no time fields and no explicit target. Each item received since the last run
SHALL be processed in a run and chat of its own, with the item's metadata and text as context. Only
chat prompts SHALL be allowed with these triggers.

- New e-mail: messages received in the inboxes of the mailboxes the schedule owner may access,
  restricted to the selected mailboxes if any are selected.
- New beA message: messages received in the inboxes of the owner's beA postboxes, restricted to the
  selected postboxes if any are selected; the message content SHALL be fetched.
- New scan: files added to the central scan folder; a scan SHALL wait until its text recognition is
  done.

#### Scenario: First run sets the starting point
- **WHEN** a schedule with an event trigger runs for the first time
- **THEN** it SHALL process nothing and only remember the time of the run as starting point

#### Scenario: New e-mail after the first run
- **WHEN** an e-mail arrives in a selected mailbox after the starting point
- **THEN** the next run SHALL process it exactly once, in a private chat of the owner

#### Scenario: Changed source starts again
- **WHEN** the trigger type or the selected mailboxes of a schedule are changed
- **THEN** the next run SHALL be treated as first run again

#### Scenario: Incomplete run
- **WHEN** a run does not process every new item, because of the target limit, the maximum run time, an error or a pending text recognition
- **THEN** the starting point SHALL NOT move forward
- **AND** items already processed successfully SHALL NOT be processed again

#### Scenario: Nothing new
- **WHEN** a check finds no new item
- **THEN** no entry SHALL be added to the run history

#### Scenario: Users' new mail indicator
- **WHEN** the e-mail trigger reads a mailbox
- **THEN** the "new messages" indicator of the users' clients SHALL NOT be reset
