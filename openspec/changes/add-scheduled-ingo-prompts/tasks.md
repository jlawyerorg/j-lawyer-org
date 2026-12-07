## 1. Spike and foundations
- [ ] 1.1 Spike: Elytron run-as identity (`SecurityDomain.getCurrent()`, ad-hoc identity for a principal plus roles, `runAs`) from an `@Asynchronous` bean triggered by a timer; check that `getCallerPrincipal()` and `@RolesAllowed` take effect in the `*Local` EJBs. Decide between D3 preferred and D3 fallback and write the decision into `design.md`
- [ ] 1.2 Flyway migration (next free `V3_6_0_x`): `ai_prompt_schedules`, `ai_prompt_schedule_runs`, `ai_chats.schedule_id`
- [ ] 1.3 Entities `AiPromptSchedule`, `AiPromptScheduleRun` (no "Bean" suffix) plus facades; add `scheduleId` to `AiChat`
- [ ] 1.4 Server settings keys for enable, maxtargets, maxtoolrounds, maxruntime, each with a default

## 2. Server-side tool layer (`com.jdimension.jlawyer.ai.tools`)
- [ ] 2.1 `ServerTool`, `ToolContext`, `ServerToolRegistry` (singleton), result size cap, error-to-tool-result handling
- [ ] 2.2 Port the read-only tools from `ToolRegistry` against `*Local` EJBs, with permission checks (cases, documents, contacts, calendar, history, links/network, date/time, invoices/timesheets, tags)
- [ ] 2.3 Write tools, part 1: `create_note`, `create_event`, `update_event`, `set_tag`, `create_instant_message`
- [ ] 2.4 Write tools, part 2 (documents): `update_document_metadata`, `rename_document`, `set_document_parent`, `move_document_to_folder`, `create_case_folder`, `apply_folder_template`, `create_document_from_template`, `create_case_form`, `save_email_to_case`
- [ ] 2.5 Write tools, part 3 (cases and contacts): `create_case`, `update_case`, `add_party_to_case`, `create_contact`, `create_or_get_contact`, `update_contact`
- [ ] 2.6 Exclusion list (`RISK_HIGH`, `send_email`, `web_search`, `fetch_url`, `create_invoice`, `create_invoice_position`, `create_timesheet_position`) as a constant; the registry refuses to register these tools
- [ ] 2.7 Unit test: parity of names and parameters against `ToolRegistry`
- [ ] 2.8 Unit tests: permission check (foreign group → access denied), output truncation

## 3. Tool loop and prompt execution
- [ ] 3.1 `AiToolLoop`: submit → `TOOL_CALL_PENDING` → run tools → resubmit; round limit, polling with timeout, allow-list check
- [ ] 3.2 Context building per target type: server-side placeholder resolution for the case (`ServerTemplatesUtil`/`PlaceHolderServerUtils`), document as `InputData`, context block in the first user message
- [ ] 3.3 Store the result as an `AiChat` (case chat or private chat, title from schedule name and time, owner as author, `scheduleId`)
- [ ] 3.4 Unit tests for the loop with a mocked assistant (finish, tool round, disallowed tool, round limit, tool error)

## 4. Scheduler and runner
- [ ] 4.1 Trigger calculation (`once`, `daily` + weekdays, `monthly`, `every N hours`) as a pure class: the next due time on the trigger grid after now, no drift from the poll delay; plus unit tests (catch-up, month end, DST change, interval anchor)
- [ ] 4.2 Poller singleton with `@Schedule(minute="*/5")`: global switch, select due schedules, set `next_run`, add them to the queue as `QUEUED` (not when a run of the schedule is already `QUEUED`/`RUNNING`), mark hanging runs `FAILED`, mark leftover `RUNNING` runs `FAILED` on server start
- [ ] 4.3 Serial queue processing: start the oldest `QUEUED` run only if no run is `RUNNING` (`@Lock(WRITE)` check-and-start); the `@Asynchronous` runner starts the next run when it finishes; "Jetzt ausführen" only adds to the queue
- [ ] 4.3a Unit/integration test: two schedules due at the same time never run concurrently; FIFO order; a hanging run is cancelled after the maximum duration and the queue moves on
- [ ] 4.4 Target resolution: `CASE_FILTER` (case tags, archive flag), `NEW_DOCUMENTS` (watermark, document tags, already processed targets), targets cap, `SKIPPED` entries
- [ ] 4.5 Pre-run checks (owner exists, `aiAgentRole`, case access) and run under the owner's identity
- [ ] 4.6 Failure counter, auto-pause after 3 failures, instant message to the owner; run history retention (100 per schedule)
- [ ] 4.7 Notification on success: when `notify_on_success` is on, one instant message per run with a summary (successful/failed/skipped targets, references to the chats)

## 5. Service API and lifecycle
- [ ] 5.1 `AiScheduleServiceRemote` (JavaDoc in English) + `AiScheduleServiceLocal` + implementation: CRUD, pause/resume, run now, list of own/all schedules (admin), run history, list of selectable server tools with risk level, check whether a prompt can be scheduled
- [ ] 5.2 Lifecycle hooks: user deleted, case deleted, document deleted, prompt deleted (pause + notify)
- [ ] 5.3 Server-side permission checks: owner-only for non-admins, `aiAgentRole` required

## 6. Client
- [ ] 6.1 Dialog "Zeitgesteuerte Prompts" (`.form` + `.java`): list, editor (prompt, trigger with times in 5-minute steps, target type with case/document picker and tag filters, tool allow-list with write tools labelled, switch "Bei Erfolg benachrichtigen"), run history with links to the chats, "Jetzt ausführen"
- [ ] 6.2 Entry points: Ingo menu, case view (case preset), document context menu (document preset)
- [ ] 6.3 Marker for scheduled chats in `AiChatListCellRenderer`/the chat lists
- [ ] 6.4 Global settings (switch and limits) in the assistant configuration for admins

## 7. Validation
- [ ] 7.1 `openspec validate add-scheduled-ingo-prompts --strict`
- [ ] 7.2 Manual test with the client closed: daily schedule without context, `CASE_FILTER` over two tagged cases, `NEW_DOCUMENTS` with a new upload; check the chats, the history attribution to the owner and the run history
- [ ] 7.3 Manual test: owner without access to a target case → `SKIPPED`; disallowed write tool → no change; feature turned off → no run
