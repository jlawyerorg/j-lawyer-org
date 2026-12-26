# Design: personal reports and configurable report privileges

## Context

- Reports are executed server-side in `ReportService.invokeReport(reportId, params...)` (`@RolesAllowed("commonReportRole")`). The confidential privilege is checked explicitly with `context.isCallerInRole("confidentialReportRole")`.
- Row filtering by case permission happens in `getTable(true, ...)` / `getBarChart(true, ...)` through `SecurityUtils.getAllowedCasesForUser`. Queries passed with `false` (aggregates, pivots) are **not** filtered.
- Report metadata exists three times: `ReportCatalog` (server-common, used by `getAvailableReports` and REST v7), the `reportPrivs` map in `ReportService`, and the hand-built `Report` list in the client `ReportingPanel`.
- Server settings have a declarative access catalog (`@SettingAccess` on `ServerSettingsKeys` constants, prefix rules supported, enforced in `SystemManagement.getSetting/setSetting`).
- `cases.lawyer` stores the principal id of the lawyer (set from `AppUserBean.getPrincipalId()` in the client).

## Goals / Non-Goals

- Goals: per-installation privilege per report with today's values as defaults; personal reports scoped to the caller; one source of truth for the default privilege.
- Non-Goals: a finer role model (per-report roles, report groups); confidentiality between colleagues (stays with case permissions); historic attribution (lawyer at time of invoicing); refactoring the client's hand-built report list into a server-driven list.

## Decisions

### Storage of overrides: server settings, not a new table
Key `jlawyer.server.reports.privilege.<reportId>`, value `common` or `confidential`. Declared once as a prefix constant:

```java
@SettingAccess(read = SettingRole.LOGIN, write = SettingRole.ADMIN, prefix = true)
public static final String SERVERCONF_REPORTS_PRIVILEGE_PREFIX = "jlawyer.server.reports.privilege.";
```

- Why: no migration. Write protection comes from the existing access catalog. **This is required:** without the `ADMIN` write rule any logged-in user could downgrade a report via the generic `setSetting`.
- Read is LOGIN because the client needs the effective privilege to render the lock icon. The privilege of a report is not sensitive.
- Alternative considered: dedicated remote methods `getReportPrivileges/setReportPrivilege`. Rejected for now. The access catalog already gives the needed protection, and the client can compute defaults from `ReportCatalog` (on its classpath via server-common).

### Effective privilege resolution (server)
`ReportService` gets a private `resolvePrivilege(reportId)`:
1. Look up the `ReportMetadata` in `ReportCatalog`. Unknown id → exception "Report ... ist nicht definiert" (as today).
2. Read the setting `PREFIX + reportId` via `ServerSettingsBeanFacadeLocal`. `common` → COMMON, `confidential` → CONFIDENTIAL, anything else/missing → `metadata.getSecurityType()`.
3. CONFIDENTIAL and caller not in `confidentialReportRole` → exception "Report benötigt erweiterte Berechtigungen" (as today).

`getAvailableReports()` returns **copies** of the catalog entries with `securityType` set to the effective value. `ReportCatalog` itself stays immutable. The `reportPrivs` map is removed. `ReportCatalog` gets `findById(String)`.

### Client
- `ReportingPanel` keeps its hand-built list (it carries client-only data: panel class, default dates). After building the list, it calls `getAvailableReports()` once and overwrites `securityType` per `reportId`. If the call fails (e.g. the user lacks `commonReportRole`), the hard-coded values stay. The server enforces anyway; the icon is cosmetic.
- `ReportSettingsDialog` (NetBeans form), title "Auswertungen": the general settings dialog for reporting. It uses a `JTabbedPane` from the start, so later settings become additional tabs without reworking the layout. Its only tab for now, "Berechtigungen", holds a table with columns Kategorie, Auswertung, Standard, Freigabe. Freigabe is a combo with "alle mit Auswertungsrecht" / "nur erweitertes Recht". Source is `ReportCatalog.getAllReports()` plus the current settings. Saving writes `common`/`confidential` only where the value differs from the default and clears the setting where it equals the default, so later changes of a default still take effect. Opened via the Einstellungen/Administration menu, guarded by `checkAdmin()`.

### Personal reports
- The principal comes from `context.getCallerPrincipal().getName()` and is appended as a bind parameter (pattern of `RPT_TSHEETS_VALUES_USER`). It is never concatenated into SQL and never taken from `params`.
- Every query of a personal report contains `cases.lawyer = ?`, **including aggregate/pivot/chart queries** that run unfiltered by case permission. Rationale: existing reports such as `invoices.all` add an unfiltered aggregate ("kumulierte Werte nach Belegstatus") over *all* invoices. Copying that pattern would leak firm-wide totals into a "my" report.
- Detail tables additionally use `getTable(true, ...)`, so the case permission filter still applies (intersection).
- Content:
  - `my.invoices.all` (date: erstellt): invoice list like `invoices.all` + totals by Belegart/Status, both restricted to own cases.
  - `my.invoices.open` (date: fällig): open turnover invoices like `invoices.open` + totals + chart by due date, restricted.
  - `my.accounts.earnings` (date: Buchungsdatum): earnings per month and per year (`case_account_entries.in_earnings`) + result per case (earnings − spendings) for own cases.
  - `my.cases` (date: Erstellungsdatum der Akten): own cases created per month and per year, by Sachgebiet, plus the list of cases.
- Category "Meine Auswertungen", default privilege COMMON.

## Risks / Trade-offs

- *False sense of confidentiality.* Mitigation: the dialog shows a hint text, and the documentation explains that personal reports are not access control.
- *Attribution by current lawyer.* Accepted; documented in the report description.
- *Client/server metadata drift* (three lists). Partly reduced (server privilege map removed). The client list stays hand-maintained; out of scope.
- *Override for a report removed in a future version.* An orphaned setting is ignored.

## Migration Plan

None. Without overrides all reports behave exactly as before. Rollback = remove the settings.

## Open Questions

- Should "Meine fälligen Rechnungen" (overdue) be a separate report or is the "TageFaellig" column of "Meine offenen Rechnungen" enough? Proposal: not separate.
- Should the assistant (`cases.assistant`) also count as "own"? Proposal: no, lawyer only.
