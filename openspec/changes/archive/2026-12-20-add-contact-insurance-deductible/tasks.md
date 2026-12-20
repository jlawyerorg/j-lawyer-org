## 1. Data model
- [x] 1.1 `AddressBean`: six properties with getters/setters and JavaDoc
- [x] 1.2 Migration `V3_6_0_72__ContactsAddDeductibles.sql` (snake_case columns, db version 3.6.0.72)

## 2. Desktop client
- [x] 2.1 `AddressPanel.form` + `.java`: checkbox + amount field per insurance block in first row
- [x] 2.2 Wire load, clear, read-only, change detection, write-back; amount field enabled only with SB

## 3. Placeholders
- [x] 3.1 `PlaceHolders`: six constants with `@PlaceHolderInfo`, add to `ALLPLACEHOLDERS`
- [x] 3.2 `PlaceHolderServerUtils`: values ("ja"/"nein", amount formatted `#,##0.00`, empty without SB)

## 4. REST API (additive)
- [x] 4.1 `RestfulContactV1` / `RestfulContactV2`: fields, accessors, `toAddressBean`/`fromAddressBean`
- [x] 4.2 `ContactsEndpointV1` / `ContactsEndpointV2` PUT: copy only non-null values

## 5. Web client
- [x] 5.1 DTO types, editor field type `amount`, detail section, i18n de/en

## 6. Verification
- [x] 6.1 Build, migration, desktop round-trip, placeholders, REST round-trip incl. PUT without new fields, web editor
