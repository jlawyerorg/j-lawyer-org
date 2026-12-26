# ai-scheduled-prompts Specification

## Purpose
TBD - created by archiving change add-scheduled-prompt-quick-toggle. Update Purpose after archive.
## Requirements
### Requirement: Scheduled Prompt Offers in Context Menus
The desktop client SHALL show a submenu "Zeitgesteuerte Prompts" in the Ingo context menus of a
case and in the context menu of a single selected document, for users with the AI agent role.
Existing schedules of all users that target a single case and have a recurring trigger SHALL serve
as templates for cases. Recurring schedules for new documents SHALL also serve as templates for
cases, whether they watch a single case or cases selected by tags; the case menu SHALL list them
after the case templates under the heading "für neue Dokumente in dieser Akte:". Schedules that
target a single document and have a recurring trigger SHALL serve as templates for documents. Schedules with a one-time trigger, schedules with other target
types and schedules whose prompt no longer exists SHALL NOT be offered. The submenu SHALL also
contain the entry that opens the detailed schedule configuration.

#### Scenario: Case menu lists case templates
- **WHEN** a user with the AI agent role opens the submenu for a case
- **THEN** every recurring schedule that targets a single case SHALL be offered as a template
- **AND** every recurring schedule for new documents SHALL be offered in a separate group for new documents in the case
- **AND** schedules that target single documents or cases selected by tags SHALL NOT be offered

#### Scenario: Document menu lists document templates
- **WHEN** a user with the AI agent role opens the submenu for a single document
- **THEN** every recurring schedule that targets a single document SHALL be offered as a template

#### Scenario: User without AI agent role
- **WHEN** a user without the AI agent role opens the case or document context menu
- **THEN** the submenu SHALL NOT be shown

### Requirement: Offer Grouping by Prompt and Trigger
Template schedules with the same target type, prompt, assistant configuration and trigger SHALL
form a single offer, regardless of name, owner, concrete target and interval start. For new
documents, the document tag filter SHALL also be part of the grouping, compared independently of
order and spacing, and SHALL be appended to the label, e.g. "(Etiketten: Posteingang)". Weekday
selections SHALL be compared independently of their order. Selecting all seven weekdays SHALL be
treated as selecting no restriction. Each offer SHALL be shown as a checkbox labelled with the
prompt name and a human-readable description of the trigger, e.g. "Fristenprüfung, täglich 07:00
Mo–Fr".

#### Scenario: Same prompt and trigger in several cases
- **WHEN** schedules with the same prompt and "daily 07:00 Mon–Fri" exist for several cases
- **THEN** the submenu SHALL show exactly one entry for them

### Requirement: Enabling and Disabling an Offer
Ticking an offer SHALL create a schedule for the case or document, owned by the current user. The
schedule SHALL be a copy of the most recently modified template of the offer: prompt, assistant
configuration, trigger, allowed tools and notification setting. It SHALL be validated like a
manually created schedule. If the current user already has a matching paused schedule for the
target, that schedule SHALL be resumed instead. Unticking an offer SHALL delete the current user's
matching schedules for the target and SHALL NOT affect schedules of other users.

#### Scenario: Enable for a case
- **WHEN** a user ticks an offer in the submenu of a case
- **THEN** a schedule for this case with the user as owner SHALL be created and its next due time calculated

#### Scenario: Enable new documents for a case
- **WHEN** a user ticks an offer for new documents in the submenu of a case
- **THEN** a schedule for new documents with this case as its only scope SHALL be created, keeping the template's document tag filter and without a case tag filter
- **AND** it SHALL process only documents added to the case after its creation

#### Scenario: Disable for a case
- **WHEN** a user unticks an offer they had enabled for a case
- **THEN** their matching schedule for this case SHALL be deleted

#### Scenario: Validation fails
- **WHEN** the copied schedule fails validation, e.g. because the prompt cannot process documents
- **THEN** the client SHALL show the server's message and leave the entry unticked

### Requirement: Activations by Other Users
An offer SHALL be shown ticked when the current user or another user has an active matching
schedule for the case or document. If only other users have one, the entry SHALL be disabled and
its tooltip SHALL name those users. Offers SHALL NOT reveal the names or targets of other users'
schedules.

#### Scenario: Enabled only by another user
- **WHEN** another user has an active matching schedule for the case and the current user has none
- **THEN** the entry SHALL be shown ticked and disabled, with the other user named in the tooltip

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

### Requirement: List Tags in Schedule Tag Filters
The case tag filter and the document tag filter of a scheduled prompt SHALL support list tags
(multi-value tags) in addition to plain tags. A list tag SHALL only be selectable with a concrete
value; the schedule editor SHALL show one selectable row per value of each list tag and SHALL NOT
offer list tags as plain tags. A filter entry for a list tag SHALL be stored as "name=value".

A case SHALL match a case tag filter if it has one of the selected plain tags or one of the
selected list tags with one of the selected values. A new document SHALL match a document tag filter
under the same rule applied to its document tags.

#### Scenario: Cases by list tag value
- **WHEN** a schedule targets cases with the case tag filter "Status=offen"
- **THEN** only cases whose list tag "Status" has the value "offen" SHALL be processed

#### Scenario: New documents by list tag value
- **WHEN** a schedule for new documents has the document tag filter "Eingang=beA"
- **THEN** only new documents whose list tag "Eingang" has the value "beA" SHALL be processed

#### Scenario: Plain and list tags combined
- **WHEN** the case tag filter is "Mandat,Status=offen"
- **THEN** cases with the plain tag "Mandat" and cases with "Status" set to "offen" SHALL be processed

### Requirement: Prompt Schedules
The system SHALL let a user with the AI agent role create schedules for existing Ingo prompts
(`AssistantPrompt`). A schedule SHALL store its owner, a name, the referenced prompt, an
active flag, a trigger, a target, the list of allowed tools, the next due time and the time of
creation and last change. Only prompts whose inputs can be supplied without user interaction
SHALL be schedulable; prompts that require interactive parameters or audio/vision input from
the user SHALL NOT be offered.

#### Scenario: User creates a schedule
- **WHEN** a user with the AI agent role creates a schedule for a prompt with a trigger and a target
- **THEN** the schedule SHALL be stored with the user as owner and with its next due time calculated

#### Scenario: User without AI agent role
- **WHEN** a user without the AI agent role tries to create a schedule
- **THEN** the server SHALL reject the request

#### Scenario: Interactive prompt cannot be scheduled
- **WHEN** a prompt requires parameters entered by the user at run time
- **THEN** the prompt SHALL NOT be selectable for a schedule

### Requirement: Scheduled-Only Prompts
A prompt SHALL carry a flag "nur zeitgesteuert ausführbar" (scheduled only), disabled by default
and editable in the prompt management. The desktop client SHALL NOT offer prompts with this flag
for manual start in its menus (Ingo menus, context menus, prompt popups) and SHALL NOT use them as
default prompt for document title or keyword suggestions. Such prompts SHALL remain selectable for
schedules, and stored chats created from them SHALL remain usable.

#### Scenario: Scheduled-only prompt hidden from menus
- **WHEN** a prompt is flagged "nur zeitgesteuert ausführbar"
- **THEN** it SHALL NOT appear in the client's menus for manual start
- **AND** it SHALL be selectable when a schedule is created

### Requirement: Schedule Triggers
A schedule SHALL support the trigger types: once at a date and time; daily at a time of day on a
selected set of weekdays; monthly on a day of the month at a time of day; and every N hours.
Times SHALL be interpreted in the server's default time zone. The system SHALL check for due
schedules every 5 minutes, so a run SHALL be queued no later than about 5 minutes after its due
time. The check SHALL run at an offset within the 5-minute interval that is chosen at random when
the server starts, so that installations do not send their requests to the assistant backend at
the same moment; times of day SHALL be selectable in 5-minute steps. After a run is queued, the next due time
SHALL be the next regular due time of the trigger after the current time, so that the check
interval does not shift later due times. A one-time schedule SHALL be deactivated after
it has been dispatched.

#### Scenario: Daily trigger on weekdays
- **WHEN** a schedule is set to daily at 07:00 on Monday to Friday
- **THEN** it SHALL be due at 07:00 on each of these days and SHALL NOT be due on Saturday or Sunday
- **AND** its run SHALL be queued between 07:00 and about 07:05

#### Scenario: Installations check at different moments
- **WHEN** two servers start and both have a schedule due daily at 07:00
- **THEN** each server SHALL check for due schedules every 5 minutes at its own random offset
- **AND** each server SHALL queue the run between 07:00 and about 07:05

#### Scenario: Interval does not drift
- **WHEN** a schedule runs every 2 hours starting at 08:00 and the check finds it due at 08:04
- **THEN** its next due time SHALL be 10:00, not 10:04

#### Scenario: Missed run is caught up once
- **WHEN** the server was not running at the due times of three consecutive daily runs
- **THEN** the schedule SHALL be run exactly once after the server is back
- **AND** the next due time SHALL be the next regular time after that run

#### Scenario: One-time schedule
- **WHEN** a one-time schedule has been dispatched
- **THEN** it SHALL be marked inactive and SHALL NOT run again unless reactivated with a new time

### Requirement: Schedule Targets
A schedule SHALL have exactly one target type:
- `NONE`: the prompt runs once per due time without case or document context
- `CASE`: one fixed case
- `CASE_FILTER`: every case that carries at least one of the configured case tags, optionally
  excluding archived cases; one run target per matching case
- `DOCUMENT`: one fixed document
- `NEW_DOCUMENTS`: every document created since the last successful run, either in one fixed
  case or in the cases matched by a case tag filter, optionally restricted to documents that
  carry at least one of the configured document tags; one run target per document

Filters SHALL be evaluated at run time. The number of targets processed per run SHALL be limited
by a server setting; targets beyond the limit SHALL be recorded as skipped.

#### Scenario: Prompt without context
- **WHEN** a schedule with target type `NONE` becomes due
- **THEN** the prompt SHALL be executed once without case or document context

#### Scenario: Cases by tag
- **WHEN** a schedule with target type `CASE_FILTER` and case tag "Mahnverfahren" becomes due and three non-archived cases carry this tag
- **THEN** the prompt SHALL be executed once per case, each with the context of that case

#### Scenario: New documents since last run
- **WHEN** a schedule with target type `NEW_DOCUMENTS` for case X becomes due and two documents were added to case X since the last successful run
- **THEN** the prompt SHALL be executed once for each of the two documents
- **AND** documents that were already processed successfully by this schedule SHALL NOT be processed again

#### Scenario: First run does not process old documents
- **WHEN** a `NEW_DOCUMENTS` schedule runs for the first time
- **THEN** only documents created after the schedule was created SHALL be processed

#### Scenario: Failed target is retried
- **WHEN** processing one of the new documents fails
- **THEN** the watermark for new documents SHALL NOT advance
- **AND** the failed document SHALL be processed again on the next run

### Requirement: Server-Side Execution Without Client
Scheduled prompts SHALL be executed entirely on the server, triggered by the server's timer
infrastructure, independent of whether any client is connected. The system SHALL resolve the
prompt's placeholders for the target case, pass a target document as input, apply the prompt's
system prompt, model reference, configuration and anonymisation setting, and submit the request
to the configured assistant. For the `chat` request type with a tool-capable model the server
SHALL drive the tool-calling loop itself using the server-side tools.

#### Scenario: Runs while no client is open
- **WHEN** a schedule becomes due and no desktop client is running
- **THEN** the prompt SHALL be executed and its result stored

#### Scenario: Case placeholders are resolved
- **WHEN** a prompt containing case placeholders runs with a case target
- **THEN** the placeholders SHALL be replaced with the values of the target case before submission

#### Scenario: Document as input
- **WHEN** a prompt runs with a document target
- **THEN** the document SHALL be passed to the assistant as input
- **AND** the first user message SHALL name the document and its case with their ids

#### Scenario: Owner named in the context
- **WHEN** a chat prompt runs on a schedule
- **THEN** the first user message SHALL name the schedule owner by user name and display name
- **AND** SHALL state that the prompt runs on a schedule on the owner's behalf and with the owner's permissions

### Requirement: Owner Identity And Permissions
Every run SHALL be executed with the identity and permissions of the schedule owner. Tools SHALL
only read or change data the owner is permitted to access, and history entries created by tools
SHALL name the owner. Before a run the system SHALL verify that the owner still exists and still
has the AI agent role; otherwise the run SHALL be recorded as skipped and the schedule SHALL be
paused. For each case or document target the system SHALL verify the owner's access to the case;
inaccessible targets SHALL be recorded as skipped.

#### Scenario: Owner lost access to case
- **WHEN** a schedule targets a case to whose groups the owner no longer belongs
- **THEN** the target SHALL be skipped and the prompt SHALL NOT be submitted for it

#### Scenario: Owner lost AI agent role
- **WHEN** a schedule becomes due and its owner no longer has the AI agent role
- **THEN** no prompt SHALL be submitted and the schedule SHALL be paused

#### Scenario: History names the owner
- **WHEN** a scheduled run creates a note in a case through a tool
- **THEN** the case history entry SHALL name the schedule owner

### Requirement: Allowed Tools Per Schedule
Each schedule SHALL store the list of server-side tools it may call. Only these tools SHALL be
offered to the model, and they SHALL be executed without interactive approval. A tool call for a
tool not on the list SHALL NOT be executed; an error result SHALL be returned to the model
instead. New schedules SHALL allow all read-only tools by default; write tools SHALL be enabled
individually. Tools that are excluded from unattended execution SHALL NOT be selectable. Tools
SHALL only be offered for the `chat` request type with a model that supports tools.

#### Scenario: Default allow-list
- **WHEN** a user creates a new schedule for a chat prompt with a tool-capable model
- **THEN** all read-only server tools SHALL be preselected and no write tool SHALL be preselected

#### Scenario: Not allowed tool is called
- **WHEN** the model requests `create_note` and the schedule does not allow it
- **THEN** no note SHALL be created
- **AND** the model SHALL receive a tool result stating that the tool is not permitted

### Requirement: Execution Limits And Concurrency
The system SHALL execute scheduled prompts strictly one after another: across all schedules and
users at most one run SHALL be active at any time, and the targets of a run SHALL be processed
sequentially. Due runs SHALL be placed in a persistent server-wide queue and started in the order
in which they were queued. A schedule that already has a queued or running run SHALL NOT be queued
again. Runs found running at server start SHALL be marked failed; queued runs SHALL remain queued.
The system SHALL limit the number of tool-calling rounds per target and the
duration of a run by server settings. A run exceeding the maximum duration SHALL be marked failed.
Administrators SHALL be able to enable or disable scheduled prompts globally; the feature SHALL be
disabled by default, and no schedule SHALL run while it is disabled.

#### Scenario: Previous run still active
- **WHEN** a schedule becomes due while its previous run is still queued or running
- **THEN** no second run SHALL be queued for it

#### Scenario: Two schedules due at the same time
- **WHEN** schedules A and B of different users are found due in the same check
- **THEN** only one of them SHALL be running at a time
- **AND** the other SHALL start only after the first has finished

#### Scenario: Hanging run does not block the queue forever
- **WHEN** the active run exceeds the maximum run duration
- **THEN** it SHALL be marked failed and the next queued run SHALL be started

#### Scenario: Tool round limit
- **WHEN** a target reaches the maximum number of tool-calling rounds
- **THEN** the loop SHALL stop and the target SHALL be recorded as failed with a corresponding message

#### Scenario: Feature disabled
- **WHEN** scheduled prompts are globally disabled
- **THEN** no schedule SHALL be executed, and schedules SHALL remain stored

### Requirement: Run History And Failure Handling
The system SHALL record each processed target as a run entry with queue, start and end time, status
(`QUEUED`, `RUNNING`, `SUCCESS`, `FAILED`, `SKIPPED`), target, resulting chat, number of tool
calls and error message. Finished runs and their target entries SHALL be deleted automatically
14 days after they finished, independent of how many runs a schedule has; queued and running runs
SHALL NOT be deleted. After three
consecutive failed runs the schedule SHALL be paused automatically and the owner SHALL be
notified by an instant message.

#### Scenario: Run is recorded
- **WHEN** a scheduled run for a case completes successfully
- **THEN** a run entry with status `SUCCESS` and a reference to the created chat SHALL be stored

#### Scenario: Old runs are cleaned up
- **WHEN** a run finished more than 14 days ago
- **THEN** the run and its target entries SHALL be deleted from the run history
- **AND** the chats created by the run SHALL be kept

#### Scenario: Automatic pause after failures
- **WHEN** a schedule fails three times in a row
- **THEN** the schedule SHALL be paused
- **AND** the owner SHALL receive an instant message naming the schedule and the last error

### Requirement: Success Notification
Each schedule SHALL have a setting "notify on success", disabled by default. When it is enabled,
the system SHALL send the owner one instant message per finished run that processed at least one
target successfully. The message SHALL name the schedule, state the number of successful, failed
and skipped targets and reference the resulting chats. When the setting is disabled, no message
SHALL be sent for successful runs. Failure notifications SHALL be sent regardless of this setting.

#### Scenario: Notification enabled
- **WHEN** a schedule with "notify on success" enabled finishes a run over three cases successfully
- **THEN** the owner SHALL receive exactly one instant message naming the schedule and the three processed cases

#### Scenario: Notification disabled
- **WHEN** a schedule with "notify on success" disabled finishes a run successfully
- **THEN** no instant message SHALL be sent

### Requirement: Schedule Lifecycle
Schedules and their run entries SHALL be deleted when their owner is deleted. A schedule SHALL be
deleted when its fixed target case or fixed target document is deleted. When the referenced prompt
is deleted, the schedule SHALL be paused and the owner notified by an instant message. Chats
produced by a schedule SHALL be retained when the schedule is deleted.

#### Scenario: Target case deleted
- **WHEN** the case targeted by a `CASE` schedule is deleted
- **THEN** the schedule SHALL be deleted

#### Scenario: Prompt deleted
- **WHEN** a prompt used by a schedule is deleted
- **THEN** the schedule SHALL be paused and the owner SHALL be notified

### Requirement: Schedule Management UI
The desktop client SHALL provide a dialog "Zeitgesteuerte Prompts" to list, create, edit, pause,
resume, delete and immediately run schedules and to view the run history with links to the
resulting chats. The dialog SHALL be reachable from the Ingo menu, from the case view (with the
current case preset as target) and from the document context menu (with the selected document
preset as target). Regular users SHALL see and manage only their own schedules; administrators
SHALL see and manage the schedules of all users. The global settings (enable switch and limits)
SHALL be editable by administrators in the assistant configuration.

#### Scenario: Create from case view
- **WHEN** a user opens "Prompt zeitgesteuert ausführen" in a case
- **THEN** the dialog SHALL open with target type `CASE` and the current case preset

#### Scenario: Run now
- **WHEN** the owner chooses "Jetzt ausführen" for a schedule
- **THEN** the schedule SHALL be added to the run queue without changing its next due time
- **AND** it SHALL start immediately if no other scheduled run is active

#### Scenario: Users see only their own schedules
- **WHEN** a non-administrator opens the dialog
- **THEN** only schedules owned by that user SHALL be listed

### Requirement: Default Scheduled Prompts
The system SHALL ship a set of default prompts for recurring office routines. Each default prompt
SHALL be a chat prompt, SHALL be flagged scheduled only, SHALL be placed in a sub menu named
after its reference object: "Zeitgesteuert/Akte" for case prompts, "Zeitgesteuert/Dokument" for
document prompts and "Zeitgesteuert" for prompts running without case context, and SHALL use the assistant's default model.

Every default prompt SHALL carry a system prompt stating these rules:
- the run is unattended and asks no questions
- no information may be invented
- nothing is written when there is nothing to do
- existing data is not changed
- every created deadline, follow-up or appointment is marked as an AI suggestion, after checking for duplicates
- e-mails are only stored as drafts and never sent

Shipping the prompts SHALL NOT create any schedules.

#### Scenario: Default prompts after update
- **WHEN** an installation is updated to the version containing the default prompts
- **THEN** the prompts SHALL be available in the prompt management under "Zeitgesteuert", "Zeitgesteuert/Akte" or "Zeitgesteuert/Dokument" and flagged scheduled only
- **AND** no schedule SHALL have been created

#### Scenario: Nothing to report
- **WHEN** a default prompt runs and finds nothing to act on
- **THEN** it SHALL NOT create messages, events, notes or drafts

