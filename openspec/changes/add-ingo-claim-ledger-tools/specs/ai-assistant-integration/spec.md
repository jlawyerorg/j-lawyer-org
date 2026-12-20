## ADDED Requirements

### Requirement: Claim Ledger Tools
The assistant SHALL offer tools to list the claim ledgers of a case, to read one ledger with its
settings, parties, positions, interest rules, bookings and totals for a key date, to create a
ledger, to add a main or ancillary claim position with an optional interest rule, and to book a
payment. The tools SHALL be grouped in the tool group `claims`, loaded on demand. Amounts, interest,
payment allocation and balances SHALL be computed by the existing claim ledger service, never by
the model, and the tool descriptions SHALL say so. Only ledgers of cases the user may access SHALL
be read or changed. Creating a ledger, adding a position and booking a payment SHALL need the
user's approval in the chat.

#### Scenario: Read the current balance
- **WHEN** the assistant reads a ledger with keyDate 2026-12-31
- **THEN** the result SHALL contain the totals the ledger dialog shows for that date, including the open balance per position and the continuing interest
- **AND** the bookings SHALL be listed newest first and marked truncated if capped

#### Scenario: Ledger omitted for a case with one ledger
- **WHEN** the assistant reads a ledger by caseId without ledgerId and the case has exactly one ledger
- **THEN** that ledger SHALL be returned
- **AND** if the case has several ledgers, an error SHALL list them with their ids

#### Scenario: Create a ledger with a main claim
- **WHEN** the user approves creating a ledger and adding a main claim of 1000.00 EUR with interest of 9 percentage points above the base rate from 2026-04-01
- **THEN** the ledger SHALL contain the position with that interest rule
- **AND** an initial booking SHALL be created exactly as when the position is added in the ledger dialog

#### Scenario: Book a payment
- **WHEN** the user approves booking a payment of 150.00 EUR
- **THEN** the payment SHALL be allocated by the ledger's allocation mode as the desktop client allocates it
- **AND** the result SHALL contain the allocation per position and the new totals

#### Scenario: Payment exceeds the open claim
- **WHEN** the payment is higher than the amount owed
- **THEN** nothing SHALL be booked and the error of the service SHALL be returned

#### Scenario: Scheduled prompt
- **WHEN** a scheduled prompt runs on the server
- **THEN** only the read tools for claim ledgers SHALL be available
- **AND** creating ledgers, adding positions and booking payments SHALL NOT be possible

### Requirement: No Dunning Documents Through The Assistant
The assistant SHALL NOT offer tools that create dunning documents for claim ledgers: no tools for
dunning stages, dunning letters, court dunning procedures, enforcement measures or the claim
statement PDF.

#### Scenario: User asks for a dunning letter
- **WHEN** the user asks the assistant to create a dunning letter for a claim ledger
- **THEN** no claim ledger tool SHALL create, send or file a dunning document
