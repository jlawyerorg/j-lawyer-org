# Change: Show relationships between case parties in the party list

## Why
Contacts can be related (managing director of a company, parent of a child, legal
representative). When both ends of such a relationship are parties of the same case, that
connection matters for the case — but today the party list does not show it; the user has
to open each party's actions or the network view to find out. The existing spec even
forbids showing relationships in the party list permanently.

## What Changes
- The party list of a case (desktop tab "Beteiligte" and web tab "Beteiligte") shows, per
  party, one line for each relationship to **another party of the same case**, with the
  direction-correct label, the other party's name and roles, coloured with the type colour.
  Clicking the line scrolls to the other party. Relationships to contacts that are not
  parties of the case are not shown.
- New read `AddressServiceRemote.getRelationsAmong(List<String>)`: all relationships whose
  two ends both lie in a given set of contacts, as flat `PartyRelationDTO`s — one read per
  case, no `AddressBean` loaded.
- New REST endpoint `GET /v8/cases/{id}/party-relations` (additive).
- **BREAKING (spec only)**: removes the rule that the party list never shows relationships.

## Impact
- Affected specs: `contact-relationships`
- Affected code: `PartyRelationDTO`, `ContactRelationFacade(Local)`, `AddressService(Local/Remote)`,
  `CasesEndpointV8(Local)`, `RestfulPartyRelationV8`, desktop `InvolvedPartiesPanel`,
  `InvolvedPartyEntryPanel(.form)`, `ArchiveFileDetailLoadAction`, `ArchiveFilePanel`,
  web `akten` module + i18n.
- No database change; no new API version.
