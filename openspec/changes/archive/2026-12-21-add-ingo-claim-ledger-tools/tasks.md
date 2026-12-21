## 1. Shared (j-lawyer-server-api, package `com.jdimension.jlawyer.services.claims`)
- [x] 1.1 `ClaimComponentInitialBooking`: the initial booking of a new position, extracted from
      `ClaimLedgerDialog.cmdAddComponentActionPerformed` (entry type MAIN_CLAIM for main claims,
      otherwise COST; date = start of the first interest rule, else today; same comment and
      `DecimalFormat("0.0")`, created per call). Builds the entry only and calls no service
- [x] 1.2 `ClaimLedgerToolJson`: argument parsing (amounts, dates `yyyy-MM-dd`, enum names,
      ledger selection, position with interest rule), JSON results with amounts as decimal
      strings, shared tool descriptions and the cap of bookings per result (`MAX_ENTRIES`)

## 2. Client
- [x] 2.1 `ClaimLedgerDialog` uses `ClaimComponentInitialBooking`; the service call stays in the
      dialog (handler body only, `.form` unchanged)
- [x] 2.2 New `ClaimLedgerToolSupport`: `list_claim_ledgers`, `get_claim_ledger`,
      `create_claim_ledger`, `add_claim_component`, `book_claim_payment` via
      `ClaimLedgerServiceRemote`
- [x] 2.3 `ToolRegistry`: the five definitions (read tools low risk, write tools medium risk),
      group `claims` in `initToolGroups()`, dispatch, approval summaries
- [x] 2.4 `create_claim_ledger`: defaults for name/description as in
      `ArchiveFilePanel.cmdNewClaimLedgerActionPerformed`; creditor/debtor must be case parties
      and are resolved before the ledger is created

## 3. Server (scheduled prompts, read only)
- [x] 3.1 `ToolServices.claimLedger()` returning `ClaimLedgerServiceLocal`
- [x] 3.2 New `ClaimLedgerTools implements ServerToolHandler` with `list_claim_ledgers` and
      `get_claim_ledger`, registered in `ServerToolExecutor`
- [x] 3.3 `ServerToolDefinitions`: the two read definitions identical to the client;
      `create_claim_ledger`, `add_claim_component`, `book_claim_payment` in `EXCLUDED_TOOLS`

## 4. Tests
- [x] 4.1 New `ClaimLedgerToolsTest` (ejb): parsing of amounts, dates and enums; ledger
      selection; position arguments incl. invalid combinations; initial booking (main claim with
      base-rate interest, costs with fixed interest, interest arrears as COST); JSON result
      (newest bookings first, cap, totals); server tools read-only and excluded write tools
- [x] 4.2 `ServerToolDefinitionsTest` unchanged; the new tools are either ported or excluded

## 5. Verification
- [x] 5.1 Run the unit tests (`ClaimLedgerToolsTest`, `ServerToolDefinitionsTest`)
- [x] 5.2 Ledger dialog: add a position with interest and one without; the initial bookings
      look the same as before the change
- [x] 5.3 Chat: create a ledger with a main claim (interest above base rate) and reminder costs;
      the ledger looks the same as one created in the dialog, incl. initial bookings
- [x] 5.4 Chat: balance today and at a key date matches the "Summen" tab
- [x] 5.5 Chat: book a payment; the allocation matches the dialog's automatic split
- [x] 5.6 Scheduled prompt: only the two read tools can be selected
- [x] 5.7 Asking for a dunning letter: no claims tool creates a document
