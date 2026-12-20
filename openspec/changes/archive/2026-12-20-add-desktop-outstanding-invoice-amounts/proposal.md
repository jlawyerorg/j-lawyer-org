# Change: Desktop widget "Ausstehende Rechnungsbeträge"

## Why
The desktop widget "Offene Rechnungen" sums up the gross totals of all invoices with an open
status. Partial payments are not deducted, so the widget shows far more money than is actually
still outstanding (GitHub issue #3870, related to #2576). The widget does what its name says and
stays as it is; an additional widget shows what is really still owed.

## What Changes
- New desktop widget "Ausstehende Rechnungsbeträge" with the same layout as "Offene Rechnungen":
  one card for invoices not yet due and one for due/overdue invoices, each with the number of
  invoices and the sum of the amounts still outstanding.
- Outstanding amount per invoice = gross total minus the payments booked against it (case
  account entries linked to the invoice: earnings - spendings + expenditures in). Invoices with
  nothing outstanding are neither counted nor summed, even if their status is still open.
- The new widget is hidden by default; existing layouts are not changed.
- Both invoice widgets only query the server while they are visible. When a widget is switched
  on and has not loaded data yet, it loads immediately.
- New remote method `InvoiceServiceRemote.getInvoicesOpenAmountSummaryByStatus`; the DTO
  `InvoiceStatusSummary` gets the field `totalOpen`. No schema change.

## Impact
- Affected specs: `desktop-panel`
- Affected code:
  - server: `InvoiceStatusSummary`, `InvoiceFacade(Local)`, `InvoiceService(Local)`, `InvoiceServiceRemote`
  - common: `UserSettingsKeys` (`client.desktop.section.invoicesoutstanding.visible`)
  - client: `InvoicesOpenPanel`, `InvoicesOpenTimerTask`, `DesktopPanel`, `DesktopLayoutPreset`,
    `DesktopLayoutManager`, `DesktopGridConfiguration`, `DesktopGridLayoutDialog`
