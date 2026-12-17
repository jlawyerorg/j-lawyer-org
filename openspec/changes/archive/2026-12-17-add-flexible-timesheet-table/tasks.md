## 1. Placeholders and data carrier
- [x] 1.1 Add `ZEP_*`, `ZES_*`, `ZE_SUM_DAUER`, `ZE_SUM_NETTO` constants with `@PlaceHolderInfo` and add them to `ALLPLACEHOLDERS`
- [x] 1.2 Add category `ZEITPOSITION`, hide it in the e-mail context of `PlaceHolderCatalog`, extend `PlaceHolderCatalogTest`
- [x] 1.3 Add `FlexibleTimesheetTableData` and attach it to `StyledCalculationTable`

## 2. Client
- [x] 2.1 Build per-position, per-person and total data in `InvoiceDialog.getTimesheetPositionsAsTable`
- [x] 2.2 Mention the new placeholders in the tooltip of the timesheet document button (`.java` and `.form`)

## 3. Server
- [x] 3.1 Resolve the placeholders in `PlaceHolderServerUtils` (empty data object when there are no timesheet positions)
- [x] 3.2 Extract generic row expansion in `LibreOfficeAccess` and use it for BELP/BEL_UST and ZEP/ZES
- [x] 3.3 Extract generic row expansion in `MicrosoftOfficeAccess` and use it for BELP/BEL_UST and ZEP/ZES

## 4. Documentation
- [x] 4.1 Regenerate the skill placeholder catalog and document flexible timesheet tables

## 5. Verification
- [ ] 5.1 Manual test with DOCX and ODT templates (ZEP rows, ZES rows, sums, no timesheet positions, BELP regression)
