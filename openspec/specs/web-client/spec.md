# web-client Specification

## Purpose
Behaviour of the browser-based web client. Its main requirements come with the pending change add-web-client; this spec currently holds the read-only display of documents linked to calendar entries.
## Requirements
### Requirement: Linked Documents of Calendar Entries in the Web Client
The web client SHALL show the linked documents of calendar entries read-only. Wherever it lists calendar entries, namely the calendar view, the desktop due-date widgets and the case's due dates, it SHALL show a paperclip indicator for entries with linked documents. The event detail view, or event editor, SHALL list the names of the linked documents. The web client SHALL NOT offer creating or removing links.

#### Scenario: Indicator in the calendar view
- **WHEN** the calendar view shows an entry with two linked documents
- **THEN** a paperclip indicator is shown, and the names of both documents can be revealed, e.g. in a tooltip

#### Scenario: Case due dates
- **WHEN** a user opens a case in the web client
- **THEN** its due dates show the paperclip indicator for entries with links
- **AND** the links are loaded with one request for the whole case

#### Scenario: Event editor lists documents read-only
- **WHEN** a user opens an entry with linked documents in the event editor
- **THEN** the linked document names are listed
- **AND** no control to add or remove links is offered

#### Scenario: Saving an event keeps its links
- **WHEN** a user changes and saves an entry with links in the web client
- **THEN** the links of the entry are unchanged

