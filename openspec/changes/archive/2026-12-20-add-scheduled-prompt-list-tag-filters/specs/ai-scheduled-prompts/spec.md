## ADDED Requirements

### Requirement: List Tags in Schedule Tag Filters
The case tag filter and the document tag filter of a scheduled prompt SHALL support list tags
(multi-value tags) in addition to plain tags. A list tag SHALL only be selectable with a concrete
value; the schedule editor SHALL show one selectable row per value of each list tag and SHALL NOT
offer list tags as plain tags. A filter entry for a list tag SHALL be stored as "name=value".

A case SHALL match a case tag filter if it has one of the selected plain tags or one of the
selected list tags with one of the selected values. A new document SHALL match a document tag filter
under the same rule applied to its document tags.

#### Scenario: Cases by list tag value
- **WHEN** a schedule targets cases with the case tag filter "Status=offen"
- **THEN** only cases whose list tag "Status" has the value "offen" SHALL be processed

#### Scenario: New documents by list tag value
- **WHEN** a schedule for new documents has the document tag filter "Eingang=beA"
- **THEN** only new documents whose list tag "Eingang" has the value "beA" SHALL be processed

#### Scenario: Plain and list tags combined
- **WHEN** the case tag filter is "Mandat,Status=offen"
- **THEN** cases with the plain tag "Mandat" and cases with "Status" set to "offen" SHALL be processed
