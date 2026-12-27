## ADDED Requirements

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
