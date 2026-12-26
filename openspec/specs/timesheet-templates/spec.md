# timesheet-templates Specification

## Purpose
Template-defined timesheet tables in Word and LibreOffice document templates: rows with ZEP_/ZES_ placeholders are duplicated per timesheet position / per person, complemented by the total placeholders ZE_SUM_DAUER and ZE_SUM_NETTO.
## Requirements
### Requirement: Flexible Timesheet Position Rows
The template system SHALL support per-timesheet-position placeholders (`{{ZEP_NR}}`, `{{ZEP_PERSON}}`, `{{ZEP_DATUM}}`, `{{ZEP_VON}}`, `{{ZEP_BIS}}`, `{{ZEP_DAUER}}`, `{{ZEP_SATZ}}`, `{{ZEP_NETTO}}`, `{{ZEP_UST}}`, `{{ZEP_NAME}}`, `{{ZEP_BESCHR}}`, `{{ZEP_PROJEKT}}`) inside table cells of Word (.docx) and LibreOffice (.odt) templates. When a table row contains a `{{ZEP_*}}` placeholder, the server SHALL duplicate that row once per timesheet position of the invoice, keeping its formatting, and resolve the placeholders against that position. `{{ZEP_DAUER}}` SHALL be the duration rounded up to the interval of the timesheet, formatted as `hh:mm`.

#### Scenario: Custom column layout
- **WHEN** a template table contains a row with cells `{{ZEP_DATUM}}`, `{{ZEP_NAME}}: {{ZEP_BESCHR}}` and `{{ZEP_DAUER}}`
- **AND** the invoice has 3 timesheet positions
- **THEN** the generated table SHALL contain 3 rows with these 3 columns, resolved per position

#### Scenario: No timesheet positions
- **WHEN** a template contains a `{{ZEP_*}}` row
- **AND** the invoice has no timesheet positions
- **THEN** the template row SHALL be removed and no unresolved `{{ZEP_*}}` placeholder SHALL remain

#### Scenario: Backward compatibility
- **WHEN** a template uses `{{ZE_TABELLE}}` or `{{ZE_SUMMEN}}`
- **THEN** the server SHALL generate the same fixed tables as before

### Requirement: Flexible Timesheet Person Summary Rows
The template system SHALL support per-person placeholders (`{{ZES_PERSON}}`, `{{ZES_DAUER}}`, `{{ZES_NETTO}}`). A table row containing a `{{ZES_*}}` placeholder SHALL be duplicated once per person with timesheet positions, ordered by display name. `{{ZES_DAUER}}` SHALL be the sum of the person's rounded durations.

#### Scenario: Two persons
- **WHEN** a template table contains a row `{{ZES_PERSON}}` | `{{ZES_DAUER}}` | `{{ZES_NETTO}}`
- **AND** the timesheet positions were recorded by two persons
- **THEN** the generated table SHALL contain two rows, one per person, with their duration and net sums

### Requirement: Timesheet Total Placeholders
The template system SHALL support `{{ZE_SUM_DAUER}}` (sum of rounded durations, `hh:mm`) and `{{ZE_SUM_NETTO}}` (sum of position net amounts) as regular placeholders, usable in table footer rows or anywhere in the document. Without timesheet positions they SHALL resolve to an empty string.

#### Scenario: Footer row
- **WHEN** a template table contains a footer row `Summe` | `{{ZE_SUM_DAUER}}` | `{{ZE_SUM_NETTO}}`
- **AND** the timesheet positions have rounded durations 00:30 and 01:15 and net amounts 50.00 and 125.00
- **THEN** the footer row SHALL show `01:45` and `175,00` (formatted per table language DE)

