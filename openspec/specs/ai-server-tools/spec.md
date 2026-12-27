# ai-server-tools Specification

## Purpose
TBD - created by archiving change add-scheduled-ingo-prompts. Update Purpose after archive.
## Requirements
### Requirement: Server-Side Tool Registry
The server SHALL provide a registry of Ingo tools implemented in `j-lawyer-server-ejb` against
the `*Local` EJB interfaces, independent of the client-side `ToolRegistry`. Each server tool
SHALL expose a tool definition (name, description, parameters) and a risk level. Names,
descriptions and parameters SHALL match the corresponding tools of the client-side
`ToolRegistry`. The first version SHALL contain every read-only tool of `ToolRegistry` except
`web_search` and `fetch_url`, plus every write tool of `ToolRegistry` with risk level `RISK_MEDIUM` except `send_email`,
`create_invoice`, `create_invoice_position` and `create_timesheet_position`. In addition it SHALL
contain the server-only write tool `save_email_draft_to_case`, which has no counterpart in
`ToolRegistry`.

#### Scenario: Parity of tool definitions
- **WHEN** the parity test compares server tools with the client `ToolRegistry`
- **THEN** every server tool SHALL exist in `ToolRegistry` with the same name and parameter names

#### Scenario: Server-only tools are exempt from parity
- **WHEN** the parity test compares server tools with the client `ToolRegistry`
- **THEN** `save_email_draft_to_case` SHALL be skipped and SHALL NOT exist in `ToolRegistry`

#### Scenario: Invoicing and time tracking are absent
- **WHEN** the server tool registry is listed
- **THEN** it SHALL NOT contain `create_invoice`, `create_invoice_position` or `create_timesheet_position`

#### Scenario: Web tools are absent
- **WHEN** the server tool registry is listed
- **THEN** it SHALL NOT contain `web_search` or `fetch_url`

### Requirement: Tools Excluded From Unattended Execution
The system SHALL exclude tools with risk level `RISK_HIGH` (`delete_document`,
`move_document_to_case`) and `send_email` from unattended server-side execution; these tools SHALL
NOT be selectable for a schedule.

#### Scenario: Destructive tool not selectable
- **WHEN** a user edits the allowed tools of a schedule
- **THEN** `delete_document`, `move_document_to_case` and `send_email` SHALL NOT be offered

### Requirement: Server-Side Tool-Calling Loop
The server SHALL drive the tool-calling conversation with the assistant: when the response status
is `TOOL_CALL_PENDING`, it SHALL execute each requested tool call in order with the run's tool
context, append the tool results to the conversation and resubmit, until the request finishes,
fails or the configured maximum number of rounds is reached. Asynchronous requests SHALL be polled
until completion or timeout. An exception during tool execution SHALL be returned to the model as
the tool result and SHALL NOT abort the run.

#### Scenario: Tool call round trip
- **WHEN** the assistant requests `get_events_for_case` for the target case
- **THEN** the server SHALL execute the tool with the owner's permissions
- **AND** resubmit the conversation including the tool result

#### Scenario: Tool error is reported to the model
- **WHEN** a tool throws an exception because the referenced case does not exist
- **THEN** the error message SHALL be returned to the model as the tool result and the loop SHALL continue

### Requirement: E-Mail Draft Tool
The server SHALL provide the write tool `save_email_draft_to_case`, the draft mode of the client's
`send_email` as a tool of its own. It SHALL build the message from a mailbox the owner may access,
with the mailbox signature unless disabled and with case documents as attachments, and SHALL file
it as an `.eml` document in the given case, named with the client's draft prefix, tagged `Entwurf`
plus optional further tags, with the first recipient as correspondent and a case history entry in
the owner's name. The tool SHALL NOT send any message and SHALL offer no parameter to do so. It
SHALL apply the limits of `send_email` (at most 20 recipients, attachments at most 20 MB in total).

#### Scenario: Draft is filed, nothing is sent
- **WHEN** a scheduled run calls `save_email_draft_to_case` for case X
- **THEN** a draft `.eml` tagged `Entwurf` SHALL be stored in case X
- **AND** no e-mail SHALL be sent

#### Scenario: Draft tool is not allowed by default
- **WHEN** a new schedule is created
- **THEN** `save_email_draft_to_case` SHALL NOT be preselected in its allow-list

### Requirement: Tool Execution With Owner Permissions
Server tools SHALL execute with the identity of the schedule owner. They SHALL NOT return or modify
data the owner is not permitted to access, and changes SHALL be attributed to the owner in the case
history.

#### Scenario: Case of a foreign group
- **WHEN** a tool is asked to read a case belonging to a group the owner is not a member of
- **THEN** the tool SHALL return an access-denied result and no case data

### Requirement: Tool Result Size Limit
Each tool result SHALL be limited to a configured maximum length. Longer results SHALL be truncated
and SHALL carry a note that they were truncated.

#### Scenario: Large document text
- **WHEN** `get_document_text` extracts more text than the maximum result length
- **THEN** the result SHALL be truncated to the maximum length and marked as truncated

### Requirement: Calendar Tools Support Document Links
The calendar tools `create_event` and `update_event` SHALL accept an optional list of document ids to link. `get_events_for_case` and `get_open_events` SHALL return, per event, the ids and names of the linked documents that are not in the recycle bin. This SHALL apply to the server-side tool registry and to the client-side tool registry, and the same same-case, recycle-bin and permission rules as in the desktop client SHALL apply.

#### Scenario: Create an event with documents
- **WHEN** a tool call `create_event` includes `documentIds` with two document ids of the case
- **THEN** the event is created linked to both documents

#### Scenario: Update without documentIds
- **WHEN** `update_event` is called without the `documentIds` parameter
- **THEN** the existing links are unchanged

#### Scenario: Update with an empty list
- **WHEN** `update_event` is called with an empty `documentIds` list
- **THEN** all links of the event are removed

#### Scenario: Read events with linked documents
- **WHEN** `get_events_for_case` returns an event with linked documents
- **THEN** each event in the result lists the linked document ids and names

#### Scenario: Invalid document id
- **WHEN** `documentIds` contains a document of another case
- **THEN** the tool returns an error message and changes nothing

