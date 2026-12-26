# Change: Flexible Timesheet Tables via ZEP_/ZES_ Row Placeholders

## Why
Timesheet data can only be put into documents via `{{ZE_TABELLE}}` (positions) and `{{ZE_SUMMEN}}` (sums per person), which generate fixed tables. Template designers cannot choose columns, their order, widths or formatting. Invoices already support this through `{{BELP_*}}` row placeholders; timesheets should offer the same concept in addition to the existing placeholders.

## What Changes
- New per-timesheet-position row placeholders `{{ZEP_NR}}`, `{{ZEP_PERSON}}`, `{{ZEP_DATUM}}`, `{{ZEP_VON}}`, `{{ZEP_BIS}}`, `{{ZEP_DAUER}}`, `{{ZEP_SATZ}}`, `{{ZEP_NETTO}}`, `{{ZEP_UST}}`, `{{ZEP_NAME}}`, `{{ZEP_BESCHR}}`, `{{ZEP_PROJEKT}}` (new placeholder category "Zeitposition")
- New per-person row placeholders `{{ZES_PERSON}}`, `{{ZES_DAUER}}`, `{{ZES_NETTO}}`
- New scalar placeholders `{{ZE_SUM_DAUER}}`, `{{ZE_SUM_NETTO}}`
- Template rows containing `{{ZEP_*}}` / `{{ZES_*}}` are duplicated per timesheet position / per person, like `{{BELP_*}}` rows
- The row expansion in `LibreOfficeAccess` / `MicrosoftOfficeAccess` is extracted into a generic helper shared by invoices and timesheets
- `{{ZE_TABELLE}}` and `{{ZE_SUMMEN}}` remain unchanged

## Impact
- Affected specs: timesheet-templates (new capability)
- Affected code:
  - `j-lawyer-server-common`: `PlaceHolders.java`, `PlaceHolderCategory.java`, `PlaceHolderCatalog.java`, `StyledCalculationTable.java`, new `FlexibleTimesheetTableData.java`
  - `j-lawyer-server-ejb`: `PlaceHolderServerUtils.java`, `LibreOfficeAccess.java`, `MicrosoftOfficeAccess.java`
  - `j-lawyer-client`: `InvoiceDialog.java` / `.form`
  - `skills/j-lawyer-vorlagen`: placeholder catalog and documentation
