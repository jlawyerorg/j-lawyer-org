## ADDED Requirements

### Requirement: Server-Side Tool Registry
The server SHALL provide a registry of Ingo tools implemented in `j-lawyer-server-ejb` against
the `*Local` EJB interfaces, independent of the client-side `ToolRegistry`. Each server tool
SHALL expose a tool definition (name, description, parameters) and a risk level. Names,
descriptions and parameters SHALL match the corresponding tools of the client-side
`ToolRegistry`. The first version SHALL contain every read-only tool of `ToolRegistry` except
`web_search` and `fetch_url`, plus every write tool of `ToolRegistry` with risk level `RISK_MEDIUM` except `send_email`,
`create_invoice`, `create_invoice_position` and `create_timesheet_position`.

#### Scenario: Parity of tool definitions
- **WHEN** the parity test compares server tools with the client `ToolRegistry`
- **THEN** every server tool SHALL exist in `ToolRegistry` with the same name and parameter names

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
