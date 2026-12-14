# Change: Add deductible (Selbstbeteiligung) fields to the contact insurance blocks

## Why
For each of the three insurance blocks of a contact — general legal protection
(Rechtsschutz), traffic legal protection (Verkehrsrechtsschutz) and motor insurance
(Kfz-Versicherung) — it is relevant whether a deductible (Selbstbeteiligung, "SB") was
agreed and how high it is. These values are needed in the desktop form, in document
templates (placeholders), in the REST API and in the web client.

## What Changes
- Six new columns in `contacts` (snake_case) via Flyway migration `V3_6_0_72`:
  `deductible`, `deductible_amount`, `traffic_deductible`, `traffic_deductible_amount`,
  `motor_deductible`, `motor_deductible_amount` (flags `BIT(1) NOT NULL DEFAULT 0`,
  amounts `DECIMAL(12,2) NOT NULL DEFAULT 0.00`).
- `AddressBean`: six properties (`boolean` flags, `BigDecimal` amounts defaulting to 0).
- Desktop `AddressPanel`: per insurance block a checkbox "SB" and a formatted amount
  field "SB-Betrag" in the first row behind "Versicherungsschein"; `.form` kept in sync.
- Placeholders `{{###_RECHTSSCHUTZ_SB}}`, `{{###_RECHTSSCHUTZ_SBBETRAG}}`,
  `{{###_VRECHTSSCHUTZ_SB}}`, `{{###_VRECHTSSCHUTZ_SBBETRAG}}`, `{{###_KFZVERS_SB}}`,
  `{{###_KFZVERS_SBBETRAG}}` (party category).
- REST v1 + v2 contact POJOs: six additive, optional fields (`Short` flags 0/1,
  `BigDecimal` amounts). On PUT, a field that is absent (null) keeps the stored value, so
  existing clients that do not know the fields cannot reset them.
- Web client: contact editor and contact detail view show/edit the six fields.

## Impact
- Affected specs: `contact-insurance`
- Affected code: `AddressBean`, new migration, `AddressPanel.java/.form`, `PlaceHolders`,
  `PlaceHolderServerUtils`, `RestfulContactV1/V2`, `ContactsEndpointV1/V2`,
  `j-lawyer-web/frontend` contacts module + i18n.
- No breaking change; no new API version.
