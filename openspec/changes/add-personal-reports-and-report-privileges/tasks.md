## 1. Report catalog and settings (j-lawyer-server-common)

- [x] 1.1 Add constants `RPT_MY_INVOICES_ALL="my.invoices.all"`, `RPT_MY_INVOICES_OPEN="my.invoices.open"`, `RPT_MY_ACCOUNTS_EARNINGS="my.accounts.earnings"`, `RPT_MY_CASES="my.cases"` to `Reports.java`
- [x] 1.2 Add the four `ReportMetadata` entries (category "Meine Auswertungen", `SECURITY_COMMON`, date labels per design) to `ReportCatalog`. Mention the attribution by the current case lawyer in the descriptions.
- [x] 1.3 Add `ReportCatalog.findById(String)`; add a copy constructor or `copy()` to `ReportMetadata`
- [x] 1.4 Add `SERVERCONF_REPORTS_PRIVILEGE_PREFIX="jlawyer.server.reports.privilege."` with `@SettingAccess(read = LOGIN, write = ADMIN, prefix = true)` to `ServerSettingsKeys`
- [x] 1.5 Extend `ServerSettingsAccessCatalogTest`: the prefix resolves to read LOGIN / write ADMIN for e.g. `jlawyer.server.reports.privilege.invoices.all`
- [x] 1.6 Unit test: every report id in `Reports` has a catalog entry; the defaults equal the former `reportPrivs` map (regression guard)

## 2. Effective privilege (j-lawyer-server-ejb)

- [x] 2.1 In `ReportService`, replace the `reportPrivs` map with `resolvePrivilege(reportId)` (catalog default + setting override, invalid → default); keep the existing error messages
- [x] 2.2 `getAvailableReports()` returns copies with the effective `securityType`
- [x] 2.3 Extract the pure resolution logic (default + raw setting value → effective privilege) into a testable static helper and unit-test it (missing, `common`, `confidential`, garbage, case-insensitivity). Implemented as `ReportCatalog.resolveSecurityType` in server-common (shared with the client dialog), tests in `ReportCatalogTest`.
- [x] 2.4 Update the JavaDoc of `ReportServiceRemote.getAvailableReports` (effective privilege) and `invokeReport` (privilege enforcement), in English

## 3. Personal reports (j-lawyer-server-ejb)

- [x] 3.1 Add helper `appendPrincipal(params)` that appends `context.getCallerPrincipal().getName()` as a bind parameter
- [x] 3.2 Implement `my.invoices.all` (detail table `getTable(true, ...)` + aggregate), every query with `cases.lawyer = ?`
- [x] 3.3 Implement `my.invoices.open` (detail, aggregate, due-date chart). Check the parameter order of the calendar chart query carefully (overrideParams).
- [x] 3.4 Implement `my.accounts.earnings` (per month, per year, result per case)
- [x] 3.5 Implement `my.cases` (per month, per year by subject field, case list). Do not build SQL by string-concatenating lawyer or subject field values; use the chart series approach or bind parameters.
- [x] 3.6 Review: grep all `my.*` branches and confirm that each query has the lawyer predicate

## 4. Desktop client

- [x] 4.1 Mirror the prefix constant in `client/settings/ServerSettings.java`. Not needed: `ServerSettings` extends `ServerSettingsKeys` and inherits the constant.
- [x] 4.2 `ReportingPanel`: add the four personal report entries (`DynamicReportContainerPanel`, default date ranges); after building the list, apply the effective `securityType` from `getAvailableReports()` (fail silently and keep the defaults)
- [x] 4.3 New `configuration/ReportSettingsDialog` (.java + .form, NetBeans GUI builder compatible), title "Auswertungen", `JTabbedPane` with the single tab "Berechtigungen": table, privilege combo per row, "auf Standard zurücksetzen", Speichern/Abbrechen, hint text about case access
- [x] 4.4 Save logic: write override only if it differs from the default, otherwise remove the setting (empty value)
- [x] 4.5 Menu entry in `JKanzleiGUI` (+ `.form`) next to the other administration dialogs, guarded by `checkAdmin()`

## 5. Verification (manual, after the build)

- [ ] 5.1 Unconfigured installation: all existing reports behave as before (common vs. confidential)
- [ ] 5.2 Set "Offene Rechnungen" to confidential → a common-only user gets the permission error; the lock icon is shown
- [ ] 5.3 Non-admin `setSetting` on the prefix is rejected
- [ ] 5.4 Two lawyers with invoices/bookings: each personal report (tables, totals, charts) only contains the caller's cases
- [ ] 5.5 REST v7 `getAvailableReports` returns the effective `securityType`

## 6. Report overview in the new look (desktop client)

- [x] 6.1 `ReportCategoryStyle`: order, accent colour and symbol per category; round badge with the symbol in white
- [x] 6.2 `ReportGridLayout` (+ `GridPanel`): equally wide columns (1-4, min. 300px), row height = highest tile, relayout on width change
- [x] 6.3 `ReportTilePanel` (.java + .form, extends `EntryRowPanel`): badge, name, description (`WrappingLabel`), chips, click anywhere opens; locked look and hint
- [x] 6.4 `ReportingPanel` (+ .form): subtitle with counts, search field, sections per category in fixed order (fixes the broken sort comparator), "Zuletzt genutzt", new tab is selected
- [x] 6.5 `UserSettingsKeys.CONF_REPORTS_RECENT`; store max. 5 keys (report id or class name), most recent first
- [x] 6.6 Remove `ReportEntryPanel` (.java + .form)
- [ ] 6.7 Manual check: order/colours, 1-4 columns while resizing, search incl. empty hint, recent list across restarts, locked tiles with and without the confidential role, both forms open in the NetBeans GUI builder
