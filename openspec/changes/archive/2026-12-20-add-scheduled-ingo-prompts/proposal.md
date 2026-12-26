# Change: Run Ingo prompts on a schedule on the server

## Why
Today an Ingo prompt runs only when a user starts it in an open desktop client. Recurring
work like "summarise this morning's deadlines", "check every case tagged *Mahnverfahren* for
open steps each Monday" or "write a short summary of every new document in case X" therefore
needs someone to remember it and trigger it by hand. Letting prompts run unattended on a
schedule, on the server, makes Ingo useful for routine monitoring and preparation, including
at times when no client is running.

## What Changes
- **New: scheduled prompts (`ai-scheduled-prompts`).** A user with the AI agent role can
  schedule any of the existing Ingo prompts (`AssistantPrompt`). A schedule has:
  - a **trigger**: once at a date/time, daily at a time (with a choice of weekdays), monthly
    on a day of the month, or every N hours
  - a **target** (the context the prompt runs in):
    - *no context*: the prompt runs once, on its own
    - *fixed case*: one case chosen when the schedule is created
    - *cases by filter*: every case that has one or more given case tags, optionally only
      cases that are not archived. Each matching case gets its own run.
    - *fixed document*: one document chosen when the schedule is created
    - *new documents*: every document added since the last successful run, either to one
      fixed case or to the cases matched by a tag filter, optionally restricted by document
      tag. Each document gets its own run.
  - the **allowed tools**: the server-side tools the prompt may call without asking (see below)
  - active/paused state, the next due time, and a run history
- Runs are carried out **entirely on the server** by the EJB timer infrastructure. No client
  has to be running. Each run uses the **owner's identity and permissions**: it can only see
  and change what the owner could see and change.
- Case context is resolved as in the client: placeholders in the prompt and system prompt
  are filled for the target case. For a document target, the document is passed as input.
  Anonymisation, model and configuration of the prompt are honoured.
- **New: server-side Ingo tools (`ai-server-tools`).** Ingo's tools exist today only inside the
  desktop client (`ToolRegistry`). The MCP server lives in its own repository, deployed as a
  separate WAR, and gives the EAR nothing it can call. This change adds a tool layer to
  `j-lawyer-server-ejb` that is built on the `*Local` EJB interfaces, plus a server-side
  tool-calling loop against j-lawyer-ai. The first version covers:
  - every read-only tool of `ToolRegistry` except `web_search` and `fetch_url`
  - all write tools of `ToolRegistry` except invoicing and time tracking: `create_note`, `create_event`, `update_event`, `set_tag`, `create_instant_message`; documents: `update_document_metadata`, `rename_document`, `set_document_parent`, `move_document_to_folder`, `create_case_folder`, `apply_folder_template`, `create_document_from_template`, `create_case_form`, `save_email_to_case`; cases and contacts: `create_case`, `update_case`, `add_party_to_case`, `create_contact`, `create_or_get_contact`, `update_contact`
  - server-only: `save_email_draft_to_case`, the draft mode of `send_email` as a tool of its own,
    so that an unattended run can file a mail draft into a case but can never send a mail
  - not included for now: `create_invoice`, `create_invoice_position`,
    `create_timesheet_position` (relevant for billing)
  - `RISK_HIGH` tools (`delete_document`, `move_document_to_case`) and `send_email` are
    **never** available in unattended runs
- No interactive approval: only the tools the owner allowed when creating the schedule are
  offered to the model. Read-only tools are allowed by default; each write tool has to be
  allowed individually. Every tool call is recorded in the stored chat.
- **Result (`ai-chat-history`, ADDED requirement).** Each run is stored as an AI chat. For a
  case or document target the chat is a case chat of that case; otherwise it is a private chat
  of the owner. Chats from a schedule are marked as scheduled and name the schedule. The owner
  can continue them in the client like any other chat.
- **Robustness:** global on/off switch for administrators. Scheduled prompts **never run in
  parallel**: across all schedules at most one run is active at any time, and further due runs
  wait in a server-wide queue in order of their due time. There are limits for tool rounds per run,
  targets per run and run duration. A missed run is caught up once. After three failures in a row
  the schedule pauses itself and the owner gets an instant message.
- **Notification on success:** a switch per schedule (default off). When it is on, the owner
  gets one instant message per finished run with a summary. Running clients do not refresh their
  chat lists live; scheduled chats show up at the next reload.
- **Client UI:** a "Zeitgesteuerte Prompts" dialog for creating, editing, pausing, deleting and
  starting schedules right away, with the run history. It opens from the Ingo menu, and from the
  case view and the document context menu with the target already filled in. Administrators see
  every user's schedules there and can manage them. The global settings sit in the existing
  assistant configuration.

## Impact
- Affected specs: `ai-scheduled-prompts` (new), `ai-server-tools` (new), `ai-chat-history`
  (ADDED requirement)
- Affected code:
  - `j-lawyer-server-entities`: new entities `AiPromptSchedule`, `AiPromptScheduleRun`, new
    column `ai_chats.schedule_id`, Flyway migration (next free `V3_6_0_x` at implementation time)
  - `j-lawyer-server-ejb`: new `AiScheduleService` (Local + Remote), a scheduler bean,
    a runner bean, the package `com.jdimension.jlawyer.ai.tools` (tool framework and tools),
    a server-side tool-calling loop on top of `IntegrationService.submitAssistantRequest`
  - `j-lawyer-server-api`: `AiScheduleServiceRemote` (JavaDoc in English)
  - `j-lawyer-client`: schedule management dialog (with `.form`), menu entries in the Ingo menu,
    case view and document context menu, a marker for scheduled chats in the chat list,
    global settings in the assistant configuration
  - Lifecycle hooks: delete schedules when their owner, target case or target document is deleted
- Dependencies: builds on `add-ingo-tool-calling` (DTOs `ToolDefinition`, `toolCalls`,
  `TOOL_CALL_PENDING`) and on j-lawyer-ai's v2 tool calling, which already exists. No
  changes to j-lawyer-ai.
- Not affected: `ToolRegistry` and the interactive client chat stay as they are; the REST API is
  unchanged.
- No breaking changes. The feature is off until an administrator turns it on.
