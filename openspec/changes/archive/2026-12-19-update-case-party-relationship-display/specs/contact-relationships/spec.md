## ADDED Requirements

### Requirement: Relationships Between Case Parties Are Shown In The Party List

The party list of a case SHALL show, for each party, the relationships that connect it to
**another party of the same case**. A relationship SHALL only be shown when both of its
contacts are parties of that case; a relationship to a contact that is not a party SHALL
NOT appear.

Each such relationship SHALL be shown at both parties, each time with the label that applies
as seen from that party, together with the other party's name and its role(s) in the case,
in the colour of the relationship type. The note of the relationship SHALL be available
without opening anything else. Activating the line SHALL bring the other party into view.
The order of the party list SHALL NOT change; a party without such relationships SHALL look
as it does today.

All relationships among the parties of a case SHALL be obtained with a single read for the
whole set of parties, not one read per party, and that read SHALL transport only the fields
the display needs. The display SHALL be brought up to date when a party is added to or
removed from the case.

This SHALL exist in every client that shows the party list of a case.

#### Scenario: Both contacts are parties

- **GIVEN** a GmbH and its managing director are both parties of a case
- **WHEN** the case is opened
- **THEN** the GmbH's entry shows a line naming the managing director with the label as seen
  from the GmbH
- **AND** the managing director's entry shows "ist Geschäftsführer von" naming the GmbH

#### Scenario: Only one contact is a party

- **GIVEN** a party has a relationship to a contact that is not a party of the case
- **WHEN** the case is opened
- **THEN** no relationship line is shown for that relationship

#### Scenario: Symmetric relationship

- **GIVEN** two spouses are both parties of a case
- **WHEN** the case is opened
- **THEN** both entries read "ist Ehepartner von" naming the other spouse

#### Scenario: One read per case

- **WHEN** a case with ten parties is opened
- **THEN** the relationships among them are read once for all ten parties

#### Scenario: Party added or removed

- **GIVEN** a contact related to an existing party is added to the case
- **WHEN** the party list is updated
- **THEN** the relationship line appears at both entries without reopening the case
- **AND** removing one of them again removes the line from the other

#### Scenario: Jumping to the related party

- **WHEN** the user activates a relationship line
- **THEN** the entry of the other party is scrolled into view and highlighted briefly

#### Scenario: Web client

- **GIVEN** two parties of a case are related
- **WHEN** the parties tab of the case is opened in the web client
- **THEN** the relationship is shown at both parties with the direction-correct labels

## MODIFIED Requirements

### Requirement: Relationships Are Never Loaded With A Contact

Relationships SHALL NOT be part of the contact itself. Loading a contact SHALL NOT load its
relationships, and the contact entity SHALL NOT expose them as a mapped collection, so that
no access path can walk from one contact into the surrounding network.

Relationships SHALL only be obtainable through their own reads: for one contact at a time,
or restricted to a given set of contacts, returning only relationships whose two ends both
lie in that set. The restricted read SHALL NOT reach any contact outside the given set and
SHALL transport only flat fields, no contact entities.

Every consumer SHALL follow that rule: the contact editor SHALL read them when its
relationship section is first opened rather than on every contact load, the graph SHALL load
one ring at a time and only expand further on an explicit request, the delete warning
SHALL read counts rather than the relationships themselves, and the party list of a case
SHALL use the restricted read once for all its parties. Creating a relationship SHALL take
the two contacts by their identifiers, not as loaded contacts.

#### Scenario: Opening a contact loads no relationships

- **WHEN** a contact is opened in the desktop client
- **THEN** no relationship of that contact is read
- **AND** the relationships are read only once the relationship section is opened

#### Scenario: No traversal through the contact

- **WHEN** a contact is read through any interface
- **THEN** the result contains no relationships and therefore no related contacts
- **AND** no lazy access on it can reach the network

#### Scenario: Graph grows ring by ring

- **WHEN** the network view is opened for a contact
- **THEN** only that contact's own relationships are read
- **AND** a further ring is read only when the user expands a node

#### Scenario: Delete warning stays cheap

- **WHEN** several contacts are selected for deletion
- **THEN** one read returns the number of relationships per contact
- **AND** no relationships or related contacts are transported for it

#### Scenario: Restricted read stays inside the set

- **GIVEN** contacts A, B and C, where A relates to B and B relates to C
- **WHEN** the relationships among A and B are read
- **THEN** only the relationship between A and B is returned

### Requirement: Adding A Related Contact As A Case Party

A party of a case SHALL offer adding one of its related contacts to the same case as a
further party — the managing director of a party company, the legal representative of a
party, the spouse in a family matter. The offer SHALL be reachable from the party's own
actions in the case's party list, SHALL name each candidate with the direction-correct label
and the contact's name, and SHALL let the user pick the role (Beteiligtentyp) the new party
takes in the case.

The offer SHALL exist in every client that can add a party to a case, so the shortcut is not
a desktop privilege.

Adding SHALL use the same path as adding any other party, so the new party appears in the
list immediately and is stored the same way. A related contact that is already a party of
that case SHALL be shown as such and SHALL NOT be addable twice. Where the party has no
relationships, the offer SHALL be visibly unavailable rather than silently missing.

Determining the candidates SHALL NOT happen while the case is being loaded; it SHALL happen
when the user asks for them.

#### Scenario: Managing director added from the company

- **GIVEN** a GmbH is a party of the case and has a related contact labelled
  "ist Geschäftsführer von"
- **WHEN** the user opens that party's actions and chooses the related contact
- **THEN** the user is asked for the role the new party takes in the case
- **AND** the contact is added as a party of the case and appears in the party list at once

#### Scenario: Already a party

- **GIVEN** a related contact of a party is itself already a party of the case
- **WHEN** the user opens the offer
- **THEN** that contact is marked as already involved and cannot be added again

#### Scenario: Party without relationships

- **WHEN** the user opens the actions of a party that has no relationships
- **THEN** the offer is shown as unavailable

#### Scenario: Shortcut in the web client

- **GIVEN** a party of the case has related contacts
- **WHEN** the user adds a party in the web client
- **THEN** that party's related contacts are offered with their label as a shortcut
- **AND** choosing one pre-fills the contact so only the role has to be picked

#### Scenario: Case load stays unaffected

- **WHEN** a case with ten parties is opened
- **THEN** no party's relationship candidates for the offer are read
- **AND** they are read only for the party whose offer the user opens
