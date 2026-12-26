## 1. Server
- [x] 1.1 `InvoiceStatusSummary`: field `totalOpen`
- [x] 1.2 `InvoiceFacade.findOpenAmountSummaryByStatus`: per-invoice payments via subquery on case account entries, same status/due/visibility rules as `findSummaryByStatus`
- [x] 1.3 `InvoiceService.getInvoicesOpenAmountSummaryByStatus` and remote interface method (with JavaDoc)

## 2. Client
- [x] 2.1 `InvoicesOpenPanel`: configurable title, loading text and amount prefix; `isLoaded()`
- [x] 2.2 `InvoicesOpenTimerTask`: "outstanding" mode and visibility check (no server query while hidden)
- [x] 2.3 Register panel `invoicesoutstanding` in `DesktopPanel`, layout manager, grid configuration and layout dialog; hidden by default
- [x] 2.4 Load an invoice panel immediately when the user makes it visible and it has no data yet

## 3. Verification
- [x] 3.1 Partially paid invoice: "Offene Rechnungen" shows the gross total, the new widget only the remaining amount
- [x] 3.2 Fully paid invoice with open status is not shown in the new widget
- [x] 3.3 Invoices of cases not visible to the user are not counted
- [x] 3.4 Hidden widget does not query the server; after switching it on, data appears at once
- [x] 3.5 Visibility persists across restarts; compact/tabbed mode works
