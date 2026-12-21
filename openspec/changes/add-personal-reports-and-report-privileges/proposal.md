# Change: Add personal reports and configurable report privileges

## Why

A customer runs a firm with several lawyers. The owner needs all reports; the employed lawyers should be able to pull their own figures (invoices, open invoices, earnings, cases) at any time, but should not see the firm-wide financial reports. All lawyers work in all cases, so case permissions (groups) are not an option.

Today this cannot be configured:

- The privilege of each report is hard-coded (`ReportService.invokeReport`, map `reportPrivs`; duplicated in `ReportCatalog` and the client's `ReportingPanel`). The firm-wide invoice, payment and escrow reports are `commonReportRole`. Anyone allowed to run reports at all therefore sees every invoice of every case they may access, which in this firm means every invoice of the firm.
- There are no reports scoped to the calling user's own cases. The only "my" reports cover timesheets (`RPT_TSHEETS_VALUES_USER`, `RPT_TSHEETS_VALUES_USER_TODAY`).

So the owner's only option today is to withhold reporting entirely.

Making the existing reports confidential globally would break other installations, where office staff work through "Offene Rechnungen" / "Fällige Rechnungen" with the common role only. The privilege therefore has to be configurable per installation, defaulting to today's values.

**Non-goal / explicit framing:** Personal reports are a *scope filter for convenience*, not access control. A user who can open a case still sees its invoices, account and timesheets in the case itself, in invoice search, REST and MCP. Confidentiality between colleagues remains the job of case permissions. The UI and documentation must not suggest otherwise.

## What Changes

- **Configurable report privileges**
  - The default privilege of each report has exactly one definition: `ReportMetadata.securityType` in `ReportCatalog`. The duplicate map in `ReportService` is removed.
  - An admin can override the privilege per report (common / confidential). Overrides are stored as server settings under the new prefix `jlawyer.server.reports.privilege.<reportId>` (read: LOGIN, write: ADMIN via `@SettingAccess`). A missing or invalid value falls back to the default.
  - `ReportService.invokeReport` enforces the *effective* privilege. `getAvailableReports` (EJB + REST v7) returns the effective privilege in `securityType`.
  - The desktop client shows the effective privilege (lock icon) in the report list. It gets a new admin dialog "Auswertungen" for report settings. For now its only tab is "Berechtigungen", which lists all reports with default and effective privilege, plus "auf Standard zurücksetzen". Further report settings can be added as tabs later.
- **Personal reports** (new category "Meine Auswertungen", default privilege common):
  - `my.invoices.all`: "Meine Rechnungen / Belege"
  - `my.invoices.open`: "Meine offenen Rechnungen"
  - `my.accounts.earnings`: "Meine Einnahmen"
  - `my.cases`: "Meine Akten"
  - The existing timesheet reports "Meine gebuchten Zeiten (Zeitraum)" / "(heute)" move from "Zeiterfassung" to this category (client list and `ReportCatalog`).
  - All of them filter server-side on `cases.lawyer = <caller principal>`. The principal is never taken from client parameters. The filter applies to *every* table and chart of the report, including aggregates, and is combined with the existing case permission filter.
- **Report overview in the new look** (desktop client): the list of report rows is replaced by a category tile grid (symbol and accent colour per category, 1-4 columns), a search field, a header with counts, a section "Zuletzt genutzt" stored in the user settings (`client.reports.recent`), and pale tiles with a hint for reports the user may not run.
- No database migration (server settings table only). No change to existing reports for installations that do not configure overrides.

## Impact

- Affected specs: new capabilities `report-privileges`, `personal-reports`, `report-overview`
- Affected code:
  - `j-lawyer-server-common`: `org/jlawyer/reporting/Reports.java`, `ReportCatalog.java` (new IDs + metadata, default lookup), `ServerSettingsKeys.java` (new prefix with `@SettingAccess`)
  - `j-lawyer-server-ejb`: `ReportService.java` (effective privilege resolution, new report queries), `ReportServiceLocal.java`
  - `j-lawyer-server-api`: `ReportServiceRemote.java` (JavaDoc for changed `getAvailableReports` semantics)
  - `j-lawyer-io`: `ReportsEndpointV7` (unchanged signature, returns effective privilege)
  - `j-lawyer-client`: `editors/reporting/ReportingPanel.java` + `.form` (overview), new `ReportTilePanel` (+ `.form`), `ReportGridLayout`, `ReportCategoryStyle`, removed `ReportEntryPanel`; `UserSettingsKeys.CONF_REPORTS_RECENT` (server-common)
  - `j-lawyer-client`: `ReportingPanel.java` (new entries, effective privilege), `settings/ServerSettings.java` (mirror constant), new `configuration/ReportSettingsDialog.java` + `.form`, `JKanzleiGUI.java` + `.form` (menu entry)
- Attribution caveat (documented, not solved): personal reports attribute figures via the case's *current* lawyer. Reassigning a case moves its historic figures with it.
