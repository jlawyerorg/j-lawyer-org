## 1. Server
- [x] 1.1 `PartyRelationDTO` in j-lawyer-server-api
- [x] 1.2 `ContactRelationFacade.findPartyRelationsAmong` (scalar JPQL projection)
- [x] 1.3 `AddressService(Remote/Local).getRelationsAmong` incl. JavaDoc
- [x] 1.4 REST `GET /v8/cases/{id}/party-relations` + `RestfulPartyRelationV8`

## 2. Desktop client
- [x] 2.1 `InvolvedPartyEntryPanel` (.java + .form): relationship lines panel, click scrolls + highlights
- [x] 2.2 `InvolvedPartiesPanel.refreshPartyRelations()` with direction resolution helper
- [x] 2.3 Call after case load, after adding and after removing a party

## 3. Web client
- [x] 3.1 Model + service call, render lines in parties tab, scroll + highlight, i18n de/en
- [x] 3.2 Reload after adding/removing a party

## 4. Verification
- [x] 4.1 Unit test for the direction resolution
- [ ] 4.2 Build, REST check, desktop and web manual checks
