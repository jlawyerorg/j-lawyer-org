# Change: AI tools for mailbox folders, beA messages and scans

## Why
The event triggers of scheduled prompts (new e-mail, new beA message, new scan) process incoming
items, but a prompt cannot tidy up afterwards. Users lose track of what has been handled. In the
interactive chat, beA messages and scans are not reachable by the assistant at all.

## What Changes
- E-mail: `list_email_folders`, `move_email_to_folder` (target by id or by name below a parent
  folder, default inbox; optionally created).
- beA (new client tool group `bea`): `search_bea_messages`, `get_bea_message`, `list_bea_folders`,
  `move_bea_message_to_folder`, `save_bea_message_to_case` (.bea file with signature check report,
  like saving from the beA inbox; attachments optionally as documents of their own).
- Scans (new client tool group `scans`): `list_scans`, `get_scan_text`, `assign_scan_to_case`
  (optionally deleting the scan), `delete_scan`.
- All tools exist in the client (`ToolRegistry`, loaded on demand per group) and on the server for
  scheduled prompts, with identical names and parameters. `delete_scan` is allowed in scheduled
  prompts (opt-in per schedule) and needs approval (high risk) in the chat.
- The context of the event triggers names the tools that work with the given ids; the schedule
  editor suggests the matching tools per trigger (never `delete_scan`).
- `IntegrationServiceLocal` exposes listing, assigning and removing scans for the server-side tools.

## Impact
- Affected specs: ai-assistant-integration
- Affected code: server `ai/tools` (`MailTools`, new `BeaTools`, `ScanTools`, `CaseFiling`,
  `ServerToolDefinitions`, `ServerToolExecutor`), `IntegrationServiceLocal`, `AiScheduleRunner`;
  common `FolderMatch`; client `ToolRegistry`, new `BeaToolSupport`, `ScanToolSupport`,
  `AiScheduleEditorDialog`
