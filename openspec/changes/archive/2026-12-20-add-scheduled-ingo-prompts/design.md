## Context
Ingo prompts (`AssistantPrompt`) are run today by the desktop client. It resolves case
placeholders (`TemplatesUtil`), collects the inputs (for example a document), sends the
request through `IntegrationServiceRemote.submitAssistantRequest` to j-lawyer-ai and, for the
`chat` request type, drives the tool-calling loop with `ToolRegistry`, asking the user to
approve each tool call. When the client is not running, nothing happens.

Running prompts on a schedule moves all of that onto the server: placeholder resolution, input
collection, the tool loop and the tools themselves. There is no user there to approve anything.

The MCP server that was planned in `add-mcp-server` would have brought server-side tools. It
has since been built as a standalone WAR in its own repository, talking to the backend from the
outside, so the EAR still has no tool layer of its own that it could call.

## Goals / Non-Goals
- Goals
  - Run existing prompts on a schedule with no context, in one or more cases, or on one or
    more documents, without a client.
  - Each run strictly has the owner's permissions; the history shows the owner as the actor.
  - Tool calling without interaction, limited by an allow-list per schedule.
  - Results end up as AI chats the owner can read and continue.
- Non-Goals
  - Event triggers (for example "on every new document" in real time). Only time-based
    triggers; new documents are picked up at the next due time.
  - Free cron expressions.
  - Results as documents, e-mails or notifications (the model can use
    `create_instant_message` or `create_note` if it is allowed to).
  - Feature parity with all 61 `ToolRegistry` tools in the first version.
  - Changes to j-lawyer-ai or the REST API.

## Decisions

### D1 -- Polling scheduler on top of a `next_run` column, no persistent EJB timers
A singleton bean with one non-persistent interval timer runs **every 5 minutes** and reads all
active schedules where `next_run <= now`. The timer is created programmatically at server start
(`TimerService.createIntervalTimer`, not persistent) at an offset within the five-minute grid that
is chosen at random per server start (0-299 s). A fixed `@Schedule(minute="*/5")` would make every
installation poll at the same second, so popular due times (e.g. 07:00) would reach the assistant
backend from all installations at once; the random offset spreads them over the five minutes while
the interval stays exactly five minutes. For each one it
calculates the following `next_run` as the next regular due time **after now** on the trigger's
grid (not "now plus interval", so the poll delay does not shift the times), saves it and queues
the run (D2). The trigger is stored as structured columns (`trigger_type`,
`time_of_day`, `weekdays`, `day_of_month`, `interval_hours`, `run_once_at`), and `next_run`
is the only thing the poller looks at.

- A missed run (server down) is caught up exactly once, because `next_run` lies in the past
  and the next value is the first regular due time after now.
- **Granularity of 5 minutes:** a run is queued at most about 5 minutes after its due time. The
  client therefore only offers times of day in 5-minute steps (07:00, 07:05, …). For "every N
  hours" the grid is anchored at the first due time, so the poll delay does not add up.
- The poller does not have to keep the queue moving: the runner starts the next queued run as
  soon as one finishes, and "Jetzt ausführen" kicks off queue processing directly (D2). The poll
  interval only affects when due schedules are detected and when hanging runs are found.
- No timer state in WildFly, nothing to migrate; this matches `ScheduledTasksService`.
- Time zone: the server's default time zone, as for every other scheduled task.

*Rejected:* a random interval (e.g. 4-6 minutes per tick): it spreads the load as well, but the
delay after a due time could grow to 6 minutes and would vary from run to run.

*Rejected:* programmatic persistent `TimerService` timers (one per schedule): state lives
outside the database, hard to inspect, and fragile on redeployments.

### D2 -- Concurrency: strictly serial, one run at a time across all schedules
- Server-wide, **at most one run is active** at any time. Scheduled prompts never run in
  parallel, neither the runs of different schedules nor several targets of one schedule. This
  keeps the load on the LLM backend and the server predictable and rules out conflicting tool
  writes from concurrent runs.
- When a schedule becomes due, the poller does not start it directly. It creates a run with
  status `QUEUED` (the queue time is stored). That makes the database the queue, so it survives a
  restart.
- A single worker processes the queue: if no run is `RUNNING`, the oldest `QUEUED` run is started
  through the `@Asynchronous` runner (FIFO by queue time). When a run finishes, the runner starts
  the next queued run right away; otherwise the next poller tick (at most 5 minutes later) does it. A guard in the singleton
  poller (a `@Lock(WRITE)` check-and-start against the database state) ensures that two runs
  are never started at the same time.
- A schedule that already has a run `QUEUED` or `RUNNING` is not queued again when it becomes due.
  Its due time is still moved forward (D1), so a long queue never produces several pending runs
  of the same schedule.
- "Jetzt ausführen" also only adds the schedule to the queue. The service then triggers queue
  processing directly, without waiting for the poller, so the run starts at once if nothing else
  is running.
- On server start, runs left in status `RUNNING` (interrupted by a shutdown or crash) are marked
  `FAILED`. `QUEUED` runs stay in the queue.
- A schedule that fans out over several targets (cases or documents by filter) works through its
  targets one after another inside a single run. Each target produces its own chat and its own
  entry in the run history. A setting caps the number of targets per run (default 50); targets
  beyond the cap are logged as skipped.
- A run that has been `RUNNING` for longer than the maximum run duration is marked `FAILED` by
  the next poller tick (so the effective limit is up to 5 minutes longer), and the queue moves on. Because runs are serial, this limit is what keeps
  one hanging run from blocking every other schedule.

### D3 -- Identity: Elytron run-as identity for the owner, explicit principal as fallback
The timer thread has no caller. Existing `*Local` methods read `context.getCallerPrincipal()`
for permission checks and for history entries.

**Preferred:** before the run, the runner builds a `SecurityIdentity` for the owner from the
Elytron security domain (`SecurityDomain.getCurrent()`, `createAdHocIdentity(owner)` with the
owner's roles from `SecurityService`) and calls the tool logic inside `identity.runAs(...)`. The
existing EJB permission checks (`@RolesAllowed`, group checks via the caller principal) and the
history attribution then work unchanged.

**Fallback,** in case run-as does not propagate to the EJB tier (spike in task 1.1): the tool
layer calls only methods that take an explicit `principalId` and checks permissions itself with
`SecurityUtils.checkGroupsForCase(principalId, ...)`. Missing variants are added as
Local-only overloads.

**Decision (task 1.1):** the preferred variant is implemented. `ScheduleIdentity.runAs` takes
`SecurityDomain.getCurrent()`, derives the owner's identity with
`getAnonymousSecurityIdentity().createRunAsIdentity(principalId, false)` and runs the action
inside `identity.runAs(...)`. The fallback with explicit `principalId` overloads is not needed.

Either way, before every run:
- the owner must still exist and still have `aiAgentRole`, otherwise the run is skipped with
  status `SKIPPED` and the schedule is paused
- for a case or document target, the owner must still have access to the case, otherwise that
  target is `SKIPPED`

### D4 -- Separate server-side tool layer, `ToolRegistry` stays untouched
New package `com.jdimension.jlawyer.ai.tools` in `j-lawyer-server-ejb`:
- `ServerTool` interface: `ToolDefinition definition()`, `String riskLevel()`,
  `String execute(ToolContext ctx, Map<String,Object> args)`
- `ToolContext`: owner principal, schedule id, target case/document, plus a tool-call budget
- `ServerToolRegistry` (singleton bean): registry of all server-side tools
- Tool names, descriptions and parameters are taken **verbatim** from `ToolRegistry`, so that
  prompts that were written for the client chat behave the same. A parity test compares names
  and parameters.
- Output cap per tool result (for example 50,000 characters, truncated with a note), so that
  documents do not blow up the context.

The reasons not to share code with the client are the same as in `add-mcp-server` D3:
`ToolRegistry` depends on client infrastructure (`JLawyerServiceLocator`, `UserSettings`,
`EventBroker`). The duplication is limited to the tool bodies; the business logic stays in the
shared EJBs.

**Scope of the first version:** all read-only tools except `web_search` and `fetch_url` (no
outbound HTTP from the server on behalf of a prompt), plus all `RISK_MEDIUM` write tools except invoicing and time tracking: `create_note`, `create_event`, `update_event`, `set_tag`, `create_instant_message`; documents: `update_document_metadata`, `rename_document`, `set_document_parent`, `move_document_to_folder`, `create_case_folder`, `apply_folder_template`, `create_document_from_template`, `create_case_form`, `save_email_to_case`; cases and contacts: `create_case`, `update_case`, `add_party_to_case`, `create_contact`, `create_or_get_contact`, `update_contact`.
That covers analysis, deadlines and reminders, tagging, notification, filing and naming
documents, generating documents from templates, filing e-mails and maintaining case and contact
data.

**Not included for now:** `create_invoice`, `create_invoice_position` and
`create_timesheet_position`. Records produced automatically would be relevant for billing, and
nobody checks them in an unattended run. They can be added in a later change.

**Never available unattended:** `RISK_HIGH` tools (`delete_document`, `move_document_to_case`)
and `send_email`. They can't be undone, or they leave the firm.

Create tools for cases and contacts (`create_case`, `create_contact`, `create_or_get_contact`)
and the update tools carry a risk of duplicate or overwritten records. They are therefore never
preselected, and the dialog labels them as write tools (D5).

### D5 -- Approval through an allow-list instead of a dialog
Each schedule stores its allowed tool names (`allowed_tools`, comma-separated). Only these
tools are sent to j-lawyer-ai as `tools`. If the model still calls a tool that is not allowed,
the loop sends back an error result ("Tool nicht freigegeben") instead of running it. Default for
a new schedule: all read-only tools. Write tools have to be ticked one by one, and the dialog
labels them as write tools. Tools are offered only if the prompt's request type is `chat` and
the selected model reports `supportsTools`, as in the existing spec.

`load_tools_on_demand` is ignored for scheduled runs in the first version: the allow-list is
small and is sent in full.

### D6 -- Server-side tool loop
A new `AiToolLoop` (EJB-internal) works like the loop in `AssistantChatPanel`: submit, and on
`TOOL_CALL_PENDING` run all `toolCalls` in order, append the tool messages and submit again,
until `FINISHED`/`ERROR` or the round limit is hit (setting, default 15). An asynchronous
request is polled through `getAssistantRequestStatus`, with a timeout. Tool errors go back to
the model as tool results and do not abort the run.

### D7 -- Context per target type
| Target          | Placeholders                         | Inputs            | Chat assignment        |
|-----------------|--------------------------------------|-------------------|------------------------|
| None            | general ones only (date, user)       | --                | private, owner         |
| Case            | case placeholders (`ServerTemplatesUtil`/`PlaceHolderServerUtils`) | -- | case chat |
| Document        | placeholders of the document's case  | the document as `InputData` (file, or extracted text for chat) | case chat of the document's case |

In addition, a short context block goes into the first user message ("Akte: <Aktenzeichen>
(ID …)", "Dokument: <name> (ID …)"), so that the model can call tools with the right IDs.

Request types that need interactive parameters (`AssistantParameterDialog`) or audio/vision
input from the user cannot be scheduled. The dialog only offers prompts whose inputs can be
supplied without interaction.

### D8 -- New documents: watermark
For the "new documents" target type the schedule stores `last_success_watermark`, the start
time of the last successful run. The next run selects documents with a creation date after that
watermark. The watermark only moves forward when every target was processed, either
successfully or as `SKIPPED`. If a target failed, the old watermark stays, and the next run
processes the same documents again. Documents that already ran successfully are left out
(lookup in the run history via `target_id`). On the first run the watermark is the time the
schedule was created, so the run does not reprocess the whole existing stock.

### D9 -- Persistence
- `ai_prompt_schedules`: id, owner, name, prompt_id, assistant_config_id, active, trigger_type
  and trigger fields (run_once_at, time_of_day, weekdays, day_of_month, interval_hours,
  interval_anchor), next_run, target_type, target_case_id, target_document_id, case_tag_filter,
  document_tag_filter, exclude_archived, allowed_tools, notify_on_success, last_success_watermark,
  consecutive_failures, created, last_modified. `interval_anchor` is the grid origin of the
  "every N hours" trigger (default: the next full 5 minutes when the schedule is saved).
- `ai_prompt_schedule_runs` is queue and history at once: id, schedule_id (FK, cascade), parent_id,
  queued, started, finished, status (`QUEUED|RUNNING|SUCCESS|FAILED|SKIPPED`), target_type,
  target_id, target_label, chat_id, tool_calls, error_message (TEXT). A row without `parent_id` is
  a run of the schedule (the queue entry); every processed target gets a row with the run as
  `parent_id`. `target_label` keeps a readable target name (file number, document name) for the
  history even after the target is gone. Retention: finished runs are deleted with their target
  rows 14 days after they finished, independent of their number (the poller cleans up at most once
  per hour, also while the feature is disabled); queued and running runs are kept.
- `ai_chats.schedule_id` (nullable, no FK, so that deleting a schedule keeps its chats)
- Settings in `ServerSettings`: `jlawyer.server.ai.schedules.enabled` (default `false`),
  `…maxtargets` (50), `…maxtoolrounds` (15), `…maxruntime.minutes` (30)

### D10 -- Lifecycle
- Owner deleted → schedules and runs deleted (like `removePrivateChatsOfUser`).
- Fixed target case deleted → schedule deleted. Fixed target document deleted → schedule deleted.
- Prompt deleted → schedule paused, and the owner gets an instant message.
- Three `FAILED` runs in a row → schedule paused, and the owner gets an instant message.

### D11 -- Notification on success, controlled per schedule
Each schedule has a switch "Bei Erfolg benachrichtigen" (`notify_on_success`, default off).
When it is on, the owner gets **one** instant message per run (not one per target) once the
run has finished with at least one successful target. The message names the schedule and the
number of targets (successful/failed/skipped) and refers to the resulting chats (case
reference for case chats). Notification on errors (D10) is independent of this switch.

### D12 -- No live refresh of open chat lists
Chats from scheduled runs are not pushed to running clients (no server-to-client event). They
show up when the chat list is next reloaded. Notification, if wanted, happens through D11.

## Risks / Trade-offs
- **Unattended write access.** The set of write tools is large and includes tools that change
  master data (`update_case`, `update_contact`, `create_case`, …). Mitigated by: an explicit
  allow-list per schedule with no write tool preselected, no destructive, external or
  billing-relevant tools, the owner's permissions, and a full tool
  log in the chat plus the case history.
- **Cost and load.** Filter targets can trigger many LLM calls. Mitigated by the targets cap, the
  strictly serial execution (one run at a time server-wide) and the global switch (off by
  default).
- **Queue latency.** With serial execution a long run (many filter targets) delays all runs
  queued behind it, so a run may start noticeably after its due time. Accepted for the
  predictability; it is bounded by the targets cap and the maximum run duration, and the run
  history shows the queue time and the start time.
- **Tools exist twice** (client, MCP repository, now also server). Accepted; a parity test on
  names and parameters keeps the descriptions in step.
- **Elytron run-as** might not propagate to the EJB tier in WildFly 26. The spike comes first;
  if it fails, the fallback D3 applies (more overloads with an explicit principal).

## Migration Plan
- Flyway migration with the new tables and columns. The feature is off by default, so it has no
  effect without an administrator.
- Rollback: turn the feature off. The tables can stay.

## Open Questions
- None at the moment. Invoicing and time-tracking tools (`create_invoice`,
  `create_invoice_position`, `create_timesheet_position`) can be considered in a later change.
