# Change: Event triggers for scheduled prompts (new e-mail, new beA message, new scan)

## Why
Scheduled prompts only start by the clock (once, daily, monthly, every N hours). Many office
routines react to incoming mail instead: classify an e-mail, summarise a beA message, file a scan.
Offices want these to run automatically as soon as something arrives.

## What Changes
- Three new trigger types: "Bei neuer E-Mail", "Bei neuer beA-Nachricht", "Bei neuem Scan". They
  are checked on every poll of the scheduler queue (every five minutes) and have no time fields.
- The target is implicit: every e-mail / beA message / scan received since the last run is processed
  in a run and chat of its own, with its metadata and text as context. Only chat prompts are allowed.
- The very first run only sets the starting point; nothing already in a mailbox or the scan folder
  is processed. Creating the schedule, changing the trigger type or the selected mailboxes starts
  again from scratch.
- E-mail: inboxes of the mailboxes the owner may access, optionally restricted to selected
  mailboxes. beA: inboxes of the owner's beA postboxes (owner's certificate), optionally restricted;
  the message content is fetched. Scan: the central scan folder; scans wait until OCR is done.
- The watermark moves forward only after a complete run without errors; items processed
  successfully are never processed twice. Checks that find nothing new leave no run history entry.
- New column `ai_prompt_schedules.source_filter` (Flyway `V3_6_0_71`), new field
  `MailMessageDTO.receivedDate`, new local method `EmailServiceLocal.listInboxMessagesSince` that does
  not reset the users' "new messages" indicator.

## Impact
- Affected specs: ai-scheduled-prompts
- Affected code: `AiPromptSchedule`, `ScheduleTrigger`, `ScheduleTarget`, `ScheduleTargets`,
  `AiScheduleRunner`, `AiScheduleService`, `ToolServices`, `EmailService`, `IntegrationServiceLocal`,
  `MailMessageDTO`; client `AiScheduleEditorDialog` (+ .form), `AiScheduleDialog`
