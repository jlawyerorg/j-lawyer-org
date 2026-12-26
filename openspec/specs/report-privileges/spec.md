# report-privileges Specification

## Purpose
Privileges of the server-side reports (common / confidential): defaults from the report catalog, per-installation overrides by administrators, enforcement on the server and the report settings dialog.
## Requirements
### Requirement: Default report privilege
Each server-side report SHALL have a default privilege, either common (`commonReportRole`) or confidential (`confidentialReportRole`), defined once in the report catalog. Without configuration, the default privileges SHALL equal the privileges that applied before this change.

#### Scenario: Unconfigured installation
- **WHEN** no privilege override is configured
- **THEN** "Offene Rechnungen", "Faellige Rechnungen", "Alle Rechnungen / Belege", "Alle Zahlungen" and "Akten mit nicht ausgeglichenem Fremdgeld" can be run with the common role
- **AND** "Ergebnis pro Akte", "Aktenkonto - Buchungen", "Umsatz pro Kunde / Kundin", "Akten pro Monat", "Gebuchte Zeiten pro Mitarbeiter" and "Mitarbeiterreport" require the confidential role

### Requirement: Configurable report privilege
An administrator SHALL be able to override the privilege of any server-side report per installation. Overrides SHALL be stored as server settings with key `jlawyer.server.reports.privilege.<reportId>` and value `common` or `confidential`. A missing or invalid value SHALL fall back to the default privilege.

#### Scenario: Make a common report confidential
- **WHEN** the administrator sets "Offene Rechnungen" to confidential
- **AND** a user with the common role only runs "Offene Rechnungen"
- **THEN** the server rejects the request with "Report benötigt erweiterte Berechtigungen"

#### Scenario: Make a confidential report common
- **WHEN** the administrator sets "Akten pro Monat" to common
- **THEN** a user with the common role only can run "Akten pro Monat"

#### Scenario: Invalid stored value
- **WHEN** the stored override of a report has a value other than `common` or `confidential`
- **THEN** the default privilege of the report applies

#### Scenario: Unknown report id
- **WHEN** a report id is requested that is not in the report catalog
- **THEN** the server rejects the request with "Report <id> ist nicht definiert", regardless of any stored setting

### Requirement: Privilege overrides are admin-only
Writing a report privilege override SHALL require the admin or sysadmin role. Reading SHALL be allowed for any logged-in user.

#### Scenario: Non-admin tries to downgrade a report
- **WHEN** a user without admin role writes `jlawyer.server.reports.privilege.invoices.all` via the generic server settings API
- **THEN** the server rejects the write and the privilege is unchanged

### Requirement: Effective privilege is enforced and reported
The server SHALL enforce the effective privilege (override, otherwise default) when a report is invoked. The list of available reports (EJB `getAvailableReports` and REST v7) SHALL return the effective privilege as `securityType`.

#### Scenario: Report list reflects overrides
- **WHEN** "Alle Rechnungen / Belege" is overridden to confidential
- **THEN** `getAvailableReports` returns it with the confidential security type
- **AND** the desktop report list shows the confidential marker for it

### Requirement: Report settings dialog
The desktop client SHALL provide an admin-only settings dialog "Auswertungen" for reporting. It SHALL be structured into sections (tabs) so that further report settings can be added later. Initially it SHALL contain the section "Berechtigungen", listing all server-side reports with category, name, default privilege and effective privilege. It SHALL allow changing the privilege per report and resetting all reports to their defaults. Saving SHALL store an override only where the chosen privilege differs from the default and SHALL remove it otherwise. The dialog SHALL state that report privileges do not restrict access to the data in the cases themselves.

#### Scenario: Reset to defaults
- **WHEN** the administrator clicks "auf Standard zurücksetzen" and saves
- **THEN** all report privilege overrides are removed and every report uses its default privilege

#### Scenario: Non-admin opens the dialog
- **WHEN** a user without admin role selects the menu entry
- **THEN** the dialog is not opened and the usual missing-permission message is shown

