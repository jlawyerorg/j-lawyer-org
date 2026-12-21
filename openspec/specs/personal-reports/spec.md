# personal-reports Specification

## Purpose
Reports scoped to the calling user ("Meine Auswertungen"): invoices, open invoices, earnings and cases of the cases whose lawyer is the current user, filtered on the server - a convenience scope, not access control.
## Requirements
### Requirement: Personal reports
The system SHALL provide the reports "Meine Rechnungen / Belege" (`my.invoices.all`), "Meine offenen Rechnungen" (`my.invoices.open`), "Meine Einnahmen" (`my.accounts.earnings`) and "Meine Akten" (`my.cases`) in the category "Meine Auswertungen". Their default privilege SHALL be common. The existing reports "Meine gebuchten Zeiten (Zeitraum)" and "Meine gebuchten Zeiten (heute)" SHALL be listed in the same category instead of "Zeiterfassung".

#### Scenario: Personal reports listed
- **WHEN** a user with the common report role opens "Auswertungen"
- **THEN** the four personal reports are listed in the category "Meine Auswertungen" without the confidential marker
- **AND** "Meine gebuchten Zeiten (Zeitraum)" and "Meine gebuchten Zeiten (heute)" are listed in the same category

### Requirement: Scope by case lawyer of the caller
Every table and chart of a personal report, including aggregates and totals, SHALL only include data of cases whose lawyer (`cases.lawyer`) equals the principal id of the calling user. The principal SHALL be determined by the server from the security context and SHALL NOT be taken from request parameters.

#### Scenario: Own invoices only
- **WHEN** RA2 runs "Meine Rechnungen / Belege" for a period in which RA2 and RA3 issued invoices in their respective cases
- **THEN** only invoices of cases with lawyer RA2 are listed
- **AND** the totals by document type and status only sum invoices of cases with lawyer RA2

#### Scenario: Case without lawyer
- **WHEN** a case has no lawyer set
- **THEN** its data does not appear in any user's personal reports

#### Scenario: Case reassigned
- **WHEN** a case is reassigned from RA2 to RA3
- **THEN** its invoices and earnings appear in RA3's personal reports and no longer in RA2's

### Requirement: Case permissions still apply
Personal reports SHALL additionally apply the existing case permission filter to row-level tables, so that a user never sees rows of cases they may not access.

#### Scenario: Own case with restricted access
- **WHEN** a case has lawyer RA2 but is restricted to a group RA2 is not a member of
- **THEN** rows of that case are not shown in RA2's personal report tables

### Requirement: Personal report contents
- "Meine Rechnungen / Belege" SHALL list invoices created in the selected period with the columns of "Alle Rechnungen / Belege" and totals by document type and status.
- "Meine offenen Rechnungen" SHALL list open turnover invoices due in the selected period with the columns of "Offene Rechnungen", totals by document type and status, and a chart of amounts by due date.
- "Meine Einnahmen" SHALL show the earnings booked in the selected period per month and per year, and the result per case (earnings minus spendings).
- "Meine Akten" SHALL show the cases created in the selected period per month and per year, the distribution by subject field, and the list of these cases.

#### Scenario: Earnings per month
- **WHEN** RA2 runs "Meine Einnahmen" for January to March
- **THEN** a table and a chart show the sum of earnings bookings per month in cases with lawyer RA2

#### Scenario: Cases by subject field
- **WHEN** RA2 runs "Meine Akten" for a year
- **THEN** the number of cases with lawyer RA2 created per month is shown, broken down by subject field

