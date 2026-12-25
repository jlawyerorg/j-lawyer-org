## ADDED Requirements

### Requirement: Linked Documents in the Projected Calendar Entry
The projected cross-case calendar entry SHALL carry only the ids and names of its linked documents that are not in the recycle bin, and nothing for entries without links. These SHALL be resolved with a bounded number of queries independent of the number of entries, and SHALL NOT include document content or document entities.

#### Scenario: Entry with linked documents
- **WHEN** the overview loads an entry with two linked documents
- **THEN** the projected entry contains both document ids and names
- **AND** no `ArchiveFileDocumentsBean` is part of the response

#### Scenario: Entry without linked documents
- **WHEN** an entry has no links, or only links to trashed documents
- **THEN** the projected entry carries no document data on the wire, and its accessors return empty lists

#### Scenario: Link change changes the calendar version
- **WHEN** the links of any calendar entry are created or removed
- **THEN** the calendar version value differs from the value read before the change
