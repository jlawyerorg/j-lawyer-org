## ADDED Requirements

### Requirement: Calendar Entry Document Filter
The case document tab SHALL offer a filter by calendar entry. Its selection SHALL list the case's open calendar entries that have at least one linked document not in the recycle bin, and allow selecting one or more of them. While active, only documents linked to at least one selected entry SHALL be shown. The filter SHALL be combinable with the existing text, tag and full-text filters, and SHALL behave identically in the list and table views.

#### Scenario: Filter by one entry
- **WHEN** a user selects the entry "Frist Klageerwiderung" in the calendar entry filter
- **THEN** the document tab shows only the documents linked to that entry
- **AND** all regular document actions are available on them

#### Scenario: Child documents of a linked document
- **WHEN** a linked document has child documents, e.g. an e-mail with its attachments
- **THEN** the filter shows the linked document together with its child documents
- **AND** "In Akte zeigen" preselects only the linked documents, not their children

#### Scenario: Filter by several entries
- **WHEN** a user selects two entries in the filter
- **THEN** the documents linked to either entry are shown

#### Scenario: Combined with the tag filter
- **WHEN** the calendar entry filter and a tag filter are both active
- **THEN** only documents that satisfy both filters are shown

#### Scenario: Active filter is visible
- **WHEN** the calendar entry filter is active
- **THEN** its toolbar button shows an active state until the filter is reset

#### Scenario: Preset from the calendar detail panel
- **WHEN** a user chooses "In Akte zeigen" for an entry in the calendar tab
- **THEN** the document tab is shown with exactly that entry selected in the filter
- **AND** the documents linked to the entry are preselected, or only those selected in the detail panel
- **AND** this also works if the entry is already done

#### Scenario: Filter reset
- **WHEN** the user resets the document filters
- **THEN** the calendar entry filter is cleared together with the other filters
