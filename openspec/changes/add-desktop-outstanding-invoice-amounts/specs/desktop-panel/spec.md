## ADDED Requirements

### Requirement: Outstanding Invoice Amounts Panel
The desktop SHALL offer a panel "Ausstehende Rechnungsbeträge" in addition to "Offene Rechnungen".
It SHALL show, for invoices with an open status and a turnover-relevant invoice type of cases
visible to the user, one card for invoices not yet due and one for due or overdue invoices, each
with the number of invoices and the sum of the amounts still outstanding. The outstanding amount
of an invoice SHALL be its gross total minus the payments booked against it in the case account.
Invoices with no outstanding amount SHALL be neither counted nor summed. The panel SHALL be
hidden by default and SHALL be available in the context menu visibility toggles and in the
layout configuration dialog.

#### Scenario: Partially paid invoice
- **WHEN** an open invoice of 1,000.00 EUR gross has payments of 600.00 EUR booked against it
- **THEN** the panel counts the invoice and adds 400.00 EUR to the matching card
- **AND** the panel "Offene Rechnungen" still shows the gross total of 1,000.00 EUR

#### Scenario: Fully paid invoice with open status
- **WHEN** the payments booked against an open invoice reach or exceed its gross total
- **THEN** the invoice is neither counted nor summed in the panel

#### Scenario: Panel hidden by default
- **WHEN** a user starts the client for the first time after the panel was introduced
- **THEN** the panel is hidden and the existing layout is unchanged

### Requirement: Invoice Panels Load Only While Visible
The invoice panels "Offene Rechnungen" and "Ausstehende Rechnungsbeträge" SHALL query the server
in their periodic refresh only while they are visible. When the user makes such a panel visible
and it has not loaded data yet, it SHALL load its data immediately. The refresh button SHALL
always load.

#### Scenario: Hidden panel
- **WHEN** an invoice panel is hidden and its periodic refresh is due
- **THEN** no server query is made

#### Scenario: Panel switched on
- **WHEN** the user makes an invoice panel visible that has not loaded data yet
- **THEN** its data is loaded immediately instead of at the next periodic refresh
