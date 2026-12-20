# Change: Ingo tools for claim ledgers (Forderungskonten)

## Why
Issue #3340: Ingo cannot read, create or fill claim ledgers. Users have to transfer claims from
invoices, reminders and other case documents into a ledger by hand and look up the current balance
in the ledger dialog. The issue discussion also asks for reading existing ledgers (settings,
bookings, current balance), for booking payments and, later, for scheduled checks of outstanding
payments (#3388).

Interest, payment allocation and the balance SHALL keep being computed by the existing j-lawyer
logic (`ClaimLedgerService`, `ClaimInterestCalculator`, `PaymentSplitCalculator`), never by the model.

## What Changes
- New client tool group `claims` (loaded on demand via `load_tools`, listed in its catalog):
  "Forderungskonten lesen, anlegen und befüllen (Haupt- und Nebenforderungen, Zinsen), Zahlungen
  verbuchen, Forderungsstand ermitteln".
- Read tools (low risk, no approval):
  - `list_claim_ledgers(caseId)`: the ledgers of a case with name, description, allocation mode,
    number of positions and the open balance as of today.
  - `get_claim_ledger(caseId, ledgerId?, keyDate?)`: one ledger with settings, parties, positions
    incl. interest rules, bookings (newest first, capped, `truncated`) and the totals as of the key
    date (default today) incl. balances per position and per debtor and continuing interest.
    `ledgerId` may be omitted if the case has exactly one ledger.
- Write tools (medium risk, need approval in the chat):
  - `create_claim_ledger(caseId, name?, description?, allocationMode?, creditorContactId?,
    debtorContactId?)`: creates a ledger with the same defaults as the desktop client; creditor and
    debtor must be parties of the case.
  - `add_claim_component(ledgerId, type, name, amount, claimDate?, interestType?, interestRate?,
    interestFrom?, interestOnService?, claimReason?, claimReasonReference?, paymentClaim?,
    comment?)`: adds a main or ancillary claim with an optional interest rule (none, fixed rate,
    percentage points above the base rate) and creates the initial booking exactly as the ledger
    dialog does.
  - `book_claim_payment(ledgerId, amount, paymentDate, description?)`: books a payment with the
    ledger's allocation mode (as `bookPaymentAutomatically`); the result contains the allocation
    per position (interest, costs, principal) and the new totals.
- Scheduled prompts: only the two read tools are available on the server (`ServerToolDefinitions`,
  new `ClaimLedgerTools`). The three write tools are added to `EXCLUDED_TOOLS`, like the invoice
  write tools.
- Tool descriptions state that amounts, interest and balances come from j-lawyer and must not be
  computed by the model.
- The initial-booking logic of `ClaimLedgerDialog` moves into a shared helper used by the dialog
  and the tool, so both behave the same. The helper only builds the booking; the dialog keeps its
  own service call.

## Out of Scope
- **No dunning documents through Ingo.** There are no tools for dunning stages, dunning letters,
  court dunning (Mahnverfahren) or enforcement, and no tool that renders the claim statement PDF
  (`storeClaimStatement`). The tool descriptions do not suggest generating letters.
- REST endpoints for claim ledgers stay task 5.4 of `add-dunning-and-enforcement`.
- MCP: no separate work; the planned MCP server (`add-mcp-server`) ports the `ToolRegistry` tools.
- Not yet: editing or deleting positions and bookings, recurring main claims
  (`MAIN_CLAIM_RECURRING`), main-claim catalogue fields, default interest proposals, titles and
  procedural costs.
- No change to the EJB service API (`ClaimLedgerServiceRemote` / `ClaimLedgerServiceLocal`).

## Impact
- Affected specs: ai-assistant-integration
- Affected code: new shared package `com.jdimension.jlawyer.services.claims` in
  j-lawyer-server-api (`ClaimLedgerToolJson`, `ClaimComponentInitialBooking`); client
  `ToolRegistry`, new `ClaimLedgerToolSupport`, `ClaimLedgerDialog` (handler body only, `.form`
  unchanged); server `ai/tools` (new `ClaimLedgerTools`, `ToolServices`, `ServerToolDefinitions`,
  `ServerToolExecutor`); tests: new `ClaimLedgerToolsTest`, `ServerToolDefinitionsTest`
  (parity, unchanged)
- Related: #3340, #3388, `add-dunning-and-enforcement` (claim-ledger capability), `add-mcp-server`
