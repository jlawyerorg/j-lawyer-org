## 0. Reference data (prepared alongside the phases that consume it)

- [x] 0.1 Compile the main claim catalogue (Hauptforderungskatalog) of the dunning courts as
      shipped reference data — number, designation, and per number the additional entries it
      requires. Needed by 1.5 and 3.12; the catalogue is published by the dunning courts and is
      *not* part of the Satzbeschreibungen. Shipped as `BundledMainClaimCatalogue` behind the
      `MainClaimCatalogue` interface (56 entries), together with `BundledContractTypeCatalogue`
      (278 contract types for catalogue no. 28, which no. 28 requires as its additional entry).
      Carried in code for now rather than seeded — that decision is revisited in 5.7
- [x] 0.2 Compile the seed for the central dunning courts — official name, postal code and place
      (the EDA application addresses the court by these), XJustiz identifier as the matching key,
      address, accepted channels — feeding 3.2 and the dunning rule table of 3.3. Shipped as
      `BundledDunningCourtDirectory` behind the `DunningCourtDirectory` interface: all twelve
      courts with their XJustiz identifiers from `gds.gerichte`, plus the assignment of the federal
      states, which is a list rather than a map because North Rhine-Westphalia is divided between
      two courts. Carried in code for now rather than seeded into the court master data — that
      decision is revisited in 5.7 and acted on in 5.8
- [x] 0.3 Decide source and storage format of the fee tables (RVG value table, Nr. 1100 KV GKG,
      GvKostG positions), then ship them as maintainable data; consumed by 3.5 and 4.6.
      *Decided and shipped for the value scales:* § 13 Abs. 1 RVG and § 34 Abs. 1 GKG are not tables
      but one algorithm with different numbers, and the printed Anlage 2 of each act is only a
      rendering of it that stops at 500,000 euro while the rule does not. Stored is therefore the
      rule — `fee_scales` plus `fee_scale_brackets`, with validity ranges, because fee law changes on
      a fixed date and § 60 RVG has earlier matters billed under the previous law. Seeded with the
      state after the KostBRÄG 2025 (in force 1 June 2025), verified against all 42 published rows of
      each table. The fee items that sit on those scales follow the same shape and are shipped with
      them in `fee_items`: Nr. 3305, 3308, 1008, 7002 VV RVG, the credit of Vorbem. 3 Abs. 4 VV RVG
      and Nr. 1100 KV GKG, all taken from the official Vergütungs- and Kostenverzeichnis. *Still
      open:* the GvKostG positions for 4.6, and the pre-2025 scale and items, which an installation
      needs for matters commissioned before 1 June 2025 (§ 60 RVG)
      *Closed on 23.12.2026 by decision, without the two remainders:*
      - **Matters commissioned before 1 June 2025 are not supported.** The fee proposals of the
        dunning procedure and of enforcement always use the scale valid today
        (`DunningService` calls `proposeFees` with `at = null`); the day of instruction asked for in
        the export step (C10) is passed to the court, not to the fee calculation. A pre-2025 scale
        alone would therefore change nothing, and wiring the day of instruction through is not worth
        it for a shrinking number of old matters. The court fee is unaffected: it follows the day
        of filing, for which today's table is right.
      - **The GvKostG is not tabled.** The bailiff's costs follow from his acts, the number of
        services and the distances travelled, not from the value, so any figure proposed in
        advance would be an estimate replaced by his actual bill. The cost dialog keeps its
        position without an amount, to be filled from that bill (see 4.6).
- [x] 0.4 The official ZVFV forms are in, and their field names are recorded. All eight annexes of
      the ZVFV 2022, version of 01.09.2024, obtained from the BMJ — they were not findable under
      justiz.de — and kept under `j-lawyer-server/j-lawyer-server-ejb/src/test/resources/zvfv/`
      together with three Hinweisblätter, which carry no fields. As annexes of a Rechtsverordnung
      they are amtliche Werke under § 5 Abs. 1 UrhG, so keeping them in the repository is
      unproblematic.
      `felder/` holds one index per form — page, technical name, kind, admissible values, label —
      read with the same PDFBox the server uses. 1894 fields across the eight.
      *Two findings that shape 4.2 and 4.3.* The technical names carry no meaning whatsoever:
      `Textfeld 353`, `Kontrollkästchen 3036`. What a field is stands only in its tooltip — and
      every field of all eight forms has one, which is what makes a mapping profile writable at all
      rather than a search on the printed form. And every one of the 663 check boxes uses the same
      on-state, `Ja`. The filler will still read it instead of assuming it: a later version may
      change it, and a wrong on-state produces a form that prints as ticked and reads as empty.
      *Also worth knowing:* Anlage 4 is the application and Anlage 5 the draft order the court
      adopts, which is why the draft has five times the fields (411 against 84). Both are needed;
      the court expects the draft with the application.
      `ZvfvFormFieldIndexTest` binds the index to the files: a replaced form whose index was not
      regenerated would send the mapping after fields that no longer exist. It also holds the two
      properties above, so that if a future version drops a tooltip or changes an on-state, that
      shows up here rather than in a form filed with a court.
- [x] 0.5 Register for the EDA (Kennziffer) and agree a test exchange with the dunning court.
      Organisational and not doable from here, but on the critical path: phase 3 cannot be verified
      end to end without a Kennziffer of the firm's own.
      *Correction to the earlier wording of this task:* there is no formal approval procedure for the
      software. What is binding is the registration; the test is recommended, not required.
      Section 7.4 of the EDA-Konditionen: "Zur Vermeidung von Massenfehlern wird empfohlen,
      Mahnbescheidsanträge vor der erstmaligen Einreichung mit dem Mahngericht zu testen. Zum Test
      müssen bereits alle Voraussetzungen für den Echtbetrieb erfüllt sein (Kennziffer, Signatur,
      Datenbezeichnung, etc.) ... Ein Test wird insbesondere dann empfohlen, wenn eine eigene
      Schnittstellensoftware eingesetzt wird. Die im Handel verfügbaren Schnittstellen sind in der
      Regel bereits geprüft. Die Vorgehensweise für das Testverfahren bei DFÜ ist mit dem jeweiligen
      Mahngericht abzustimmen." A test can return messages from the test processing on request
      (Kosten-/Erlassnachricht MB, Monierung) — which is exactly what the import path of 3.10 needs
      to be exercised against something real. It presupposes the firm's own Kennziffer; one borrowed
      from another firm is of no use here, since it names that firm as the Prozessbevollmächtigter
      and the test result attaches to their registration.

      **Where this is written down.** *EDA-Konditionen Format 4.X*, the binding document
      (https://www.mahngerichte.de/wp-content/uploads/EDA-Konditionen.pdf, valid since 01.02.2014,
      last changed 22.09.2017, OLG Stuttgart – IuK-Fachzentrum Justiz), linked from
      https://www.mahngerichte.de/publikationen/eda-konditionen/ . Chapter 6 covers participation and
      the Kennziffer, 7.2 the Ausbaugrad, 7.4 the test. Section 2.3: "Die in der Schnittstelle
      beschriebenen Standards (einschließlich der Datenformate) sind für das Verfahren verbindlich!"

      **Contacts** (cover page of the Konditionen): technical questions, development and *test* —
      Oberlandesgericht Stuttgart, IuK-Fachzentrum Justiz, Referat Mahnverfahren,
      mahn@iuk-fz.justiz.bwl.de . Productive exchange — Amtsgericht Stuttgart, Mahnabteilung,
      70154 Stuttgart, 0711/921-3308.

      **What the registration asks for** (6.1.1, applied for at the Mahnabteilung of the competent
      Amtsgericht; forms at https://www.mahngerichte.de/verfahrenshilfen/kennziffernantraege-der-mahngerichte/
      and .../verfahrenshilfen/allgemeiner-kennziffernantrag/): the EDA-Art (currently DFÜ only), the
      Ausbaugrad, which Kennziffer participates — "soweit ein Prozessbevollmächtigter beteiligt ist,
      ist dieser immer auch EDA-Teilnehmer" — and acceptance of the Konditionen. A Kennziffer is an
      eight-digit numeric key into the court's own database holding designation, address,
      representation, bank details, EDA parameters and the SEPA mandate (6.2); those for a
      Prozessbevollmächtigter are exchanged between the federal states and work at almost all dunning
      courts (6.3).

      **Two points that bear on what is built here.** The transmission route (2.4) is exclusively
      DFÜ over defined internet paths, for lawyers Web-DFÜ-beA — which is the route the export of
      3.17 assumes. And the Ausbaugrad (7.2) is a parameter of the *Kennziffer*, not of the software:
      it decides which court messages come back as EDA records at all, so with an Ausbaugrad of zero
      the import of 3.10 would have nothing to work on. The same section notes that a monition always
      comes on paper in parallel, and that for Widerspruchs- and Abgabenachrichten "die entscheidende
      Nachricht ist hier immer die Papiernachricht (insbesondere wegen Beifügungen)" — one more
      reason the import proposes rather than books

## 1. Phase 1 — Claim ledger foundation

- [x] 1.1 Add ledger party model (creditors/debtors, sequence, representatives, effective creditor
      count, consumer flag) with migration and entity classes: `AddressBean` reference as the
      party's identity with `ON DELETE SET NULL` like `invoices.contact_id`, an optional
      `ArchiveFileAddressesBean` reference for the case role it was derived from, and the
      designation/address snapshot written on first use towards a court
- [x] 1.2 Add sub-ledger reference, allocation mode, surplus handling and consumer-loan flag to
      `ClaimLedger`
- [x] 1.3 Add `EnforcementTitle` entity with prerequisites (Titel/Klausel/Zustellung) and 30-year
      limitation computation plus follow-up creation
- [x] 1.4 Extend `ClaimComponentType` (the EDA pre-court cost categories Auslagen, Mahnkosten,
      Auskunftskosten, Bankrücklastkosten, Inkassokosten, Nr. 2300 VV RVG, andere Nebenforderungen;
      assessed costs; interest arrears; recurring monthly claims) and add the interest start mode
      "on service"
- [x] 1.5 Add the main claim classification to `ClaimComponent`: catalogue number or free-text
      marker, plus the additional entries certain numbers require (property postal code/place for
      17/19/20/90, contract designation for 28, and the account, meter or service details of the
      remaining special numbers), with migration
- [x] 1.6 Consolidate the two interest implementations: make `PaymentSplitCalculator` use the
      period-splitting engine of `ArchiveFileService` (removing its hard-coded `3.62` base rate),
      and fix `ClaimLedgerEntryFacade.findByComponentAndType`, which runs the wrong named query
      with an undeclared parameter
- [x] 1.7 Extend `PaymentSplitCalculator` with § 497 Abs. 3 BGB, target-directed, per-debtor and
      manual allocation; persist the mode and the deviation warning
- [x] 1.8 Extend `ClaimLedgerTotals` with per-debtor totals and continuing-interest data
- [x] 1.9 Implement the conversion of non-interest-bearing costs into assessed costs
- [x] 1.10 Implement `bookProceduralCost` (ledger booking + optional `CaseAccountEntry` + origin
      reference + reversal)
- [x] 1.11 Move ledger operations from `ArchiveFileServiceRemote` to `ClaimLedgerServiceRemote`
      (English JavaDoc) keeping the old methods delegating for compatibility
- [x] 1.12 Claim statement document (PDF/editable, key date, storable in the case, CSV/JSON export)
- [x] 1.13 Balance list over all accessible ledgers with filters, sums and CSV export
- [x] 1.14 Desktop UI: restructure `ClaimLedgerDialog` (+ `.form`) into the tabbed ledger workspace
      and implement the tabs `Stammdaten`, `Titel` and `Buchungen` (parties, title, new component
      types, allocation modes, catalogue classification of main claims incl. the additional entries
      it demands)
- [x] 1.15 Desktop UI: status badges on the `ClaimLedgerEntryPanel` cards in
      `Finanzen → Forderungskonto` (open total, next deadline) and the claim statement dialog
      (+ `.form`)
- [x] 1.16 Unit tests for interest (incl. base-rate changes inside a period), allocation modes,
      per-debtor totals and statement/itemisation consistency, asserting that the payment split and
      the ledger totals report the same interest

## 2. Phase 2 — Pre-court dunning

- [x] 2.1 Reminder stage configuration (template, period, charge, default-triggering) with admin UI
- [x] 2.2 Stage execution: generate document, record stage and deadline, create follow-up, book the
      charge
- [x] 2.3 § 288 BGB default interest proposal (5/9 percentage points from `interest_base`) and the
      § 288 Abs. 5 BGB lump sum incl. the consumer exclusion
- [x] 2.4 Ledger view showing the dunning stage state and the next escalation
- [x] 2.5 Tests for stage escalation, charge bookings and interest proposals

## 3. Phase 3 — Court dunning procedure

- [x] 3.1 `DunningCase` entity, status model and history with migration
- [x] 3.2 Court directory: `courts` and `court_scopes` with migration, service and remote interface
      (English JavaDoc), administration UI (+ `.form`) and the repeatable seed from 0.2, matched on
      the XJustiz identifier. The court data stops being carried in code here:
      `BundledDunningCourtDirectory` is the source the seed was generated from, so the two cannot
      drift apart. Replacing it in `ReferenceData` is *not* part of this task — that implementation
      also has to answer which court serves which state, and those rules arrive with the rule table
      of 3.3; until then the bundled directory stays the one `ReferenceData` hands out
- [x] 3.3 Dunning rule table over the directory (selection key incl. OLG district / postal-code
      range, special-rule marker, channels, Kennziffer and direct-debit flags) and the § 689
      Abs. 2, 3 ZPO derivation with manual override. With the rules in place, replace
      `BundledDunningCourtDirectory` in `ReferenceData` with an implementation reading the court
      master data and these rules. Keep the responsibility list as a list: North Rhine-Westphalia is
      divided along the OLG district of Cologne and applicants seated abroad are assigned to one
      court, so a schema assuming one court per state would lose both
- [x] 3.4 Deadline engine: rules for Widerspruch (2 weeks), VB application, § 701 ZPO six-month
      lapse, Einspruch (2 weeks); creation, recalculation and closing of case events
- [x] 3.5 Fee/cost proposal and booking for MB/VB (Nr. 3305, 3308, 1008 VV RVG, Vorbem. 3 Abs. 4
      credit, Nr. 1100 KV GKG) driven by the fee tables of 0.3
- [x] 3.6 Assembly and validation of the application data set (all problems reported in one list),
      callable as a readiness check from client and REST. The completeness and consistency checks
      are in place and reachable through `DunningServiceRemote.validateApplication`; the REST
      endpoint that wraps it lands with 3.9, and the field lengths and value domains of the
      Satzbeschreibung join the same list with the EDA core of 3.11
- [x] 3.7 Import of the court EDA messages (record types `03`, `05`, `16`, `18`, `20`, `22`, `90`)
      with matching on the echoed own reference, status/date update and confirmation before applying.
      Messages are read from a document of a case, which is how they arrive: through beA, filed with
      their attachments, and processed from there. `analyseCourtMessages` proposes an assignment per
      message and changes nothing; `applyCourtMessages` applies what the user confirmed.
      *Three things the Satzbeschreibungen established, each of which changed the design:* the courts
      send collective files — the trailer counts the messages in one — so a document can carry news
      for many procedures in many cases, and matching is global by the echoed reference rather than
      scoped to the document's case. The receipt confirmation (Satzart 90) carries no reference at
      all, so it is reported and never treated as an assignment that failed. And *no inbox is needed*:
      the source file stays in the case as a document, so a message left unassigned is not lost and
      the import can simply be run again — an inbox would have stored a second copy of data that
      already persists. A message that would move a procedure backwards is reported and skipped,
      because re-running an import is now the normal way to pick up what was left open.
      *Still open:* the ledger booking of the service date for components whose interest starts on
      service, and the dialog itself — both belong with the Mahnverfahren tab of 3.10
- [x] 3.8 Dunning worklist (filters, CSV, navigation, start VB application from the list) — the
      server side: filtering by status, court, overdue deadlines and above all by "objection period
      run without an enforcement order applied for", each row carrying the next open deadline, plus
      the CSV. Only procedures in cases the user may open appear; the list is a view of their own
      work. The expiry of the objection period is computed rather than read from the deadline
      records, so the answer does not depend on whether the calendar entries were ever created. The
      list view itself belongs with the other cross-case lists in the frame of 5.3 rather than in the
      ledger tab of 3.10, since the question it answers is not about one case; starting the VB
      application from it additionally needs the export step of 3.17
- [x] 3.9 `DunningServiceRemote` (English JavaDoc) and the REST endpoint — note the endpoint is
      `DunningEndpointV7`, see 3.15. The interface covers the procedures themselves (list, create,
      update, record a status, read the journal) alongside validation, export and message import.
      *Gap found and closed while doing this:* status changes were not being journalled at all,
      although `dunning_case_events` existed for it and the spec requires date, user and source to be
      recorded. Every move now writes an entry, and the source distinguishes what a person entered
      from what a court message reported — which is the first thing to look at when a procedure turns
      out to have been recorded wrongly
- [x] 3.10 Desktop UI: `Mahnverfahren` tab of the ledger workspace (reminder stages, dunning case,
      status timeline, message import) (+ `.form` files). Split into two tabs rather than one,
      because the pre-court reminders and the gerichtliches Mahnverfahren are two different
      procedures and only the second has procedural dates that deadlines run from: the reminder
      stages keep their panel under the name `Mahnungen` — which is what they are — and
      `Mahnverfahren` now holds the new `ClaimLedgerCourtDunningPanel` with the procedure, the
      court, the references and the journal of its course. The journal is a table and not a status
      field on purpose: what matters is the sequence of dated events, and each row says whether a
      person entered it or a court message reported it.
      `DunningStatusDialog` records a status and says, per status, what the date is taken to mean —
      the day of service, for instance, is where the objection period of § 692 Abs. 1 Nr. 3 ZPO and
      the six months of § 701 ZPO start — and refuses an entry without a valid date, since a status
      without its date carries no deadline. Determining the court asks the *creditor's* address
      (§ 689 Abs. 2 ZPO) and leaves an ambiguous OLG division to the user rather than guessing. Where
      nothing can be determined — which in practice usually means the applicant's federal state is
      simply not recorded in the address — every configured responsibility is offered instead, led by
      its federal state, with the reason for the failure above the list: the choice is the user's in
      any case, and a dead end helps nobody.
      The Kennziffer is chosen by *person*, not typed: it is granted to one lawyer by the court, and
      in a firm with several lawyers each has their own, so the selector offers the lawyers who have
      one (`AppUserBean.lawyer` with a `dunning_kennziffer` from 3.14) and takes the number from
      them. Typing eight digits by hand is a way of filing under a colleague's number without
      noticing. A new procedure starts with the Kennziffer of whoever creates it, and a number that
      belongs to no current user — a lawyer who has left — is shown as it stands rather than dropped,
      since losing it silently would file the next application under a different one.
      `DunningMessageImportDialog` is the document-driven flow: pick the EDA file the beA inbox
      already filed to the case, analyse it, assign each position on its own — a message file is
      collective — and book. There is no inbox to keep in step with the case.
      Also closed here, because it is what makes a recorded service date worth anything: a
      Mahnbescheid served now starts the interest of the components awarded interest *ab
      Zustellung*. Until then such a rule carried no start and nothing would ever have given it one,
      so interest the court awarded would quietly never have been claimed. The decision which rules
      move sits in `ServiceDateInterestPlanner`, apart from the storing: a rule with a start of its
      own is left alone, but one carrying exactly the service date recorded before moves along with
      a correction. Both paths do it — the manual entry and the court message.
      The cross-case worklist *view* announced in 3.8 is not here: it belongs with the other
      cross-case lists in the frame of 5.3, and starting a VB application from it needs the export
      step of 3.17
- [x] 3.11 `com.jdimension.jlawyer.eda` core: data-driven record layouts (field, offset, length,
      type), the 128-byte fixed-length writer and parser, `AA`/`BB` framing and the CP-850 codec
      that refuses unencodable characters. The Satzbeschreibungen are published as PDFs at
      https://www.mahngerichte.de/publikationen/eda-konditionen/ — freely downloadable, individually
      and as one archive, without registration; only the barcode application is tied to the test and
      approval procedure of 0.5. The mechanics are in place - layout model with per-field offsets
      derived from the lengths, the 128-byte writer and parser, AA/BB framing with trailer counts
      computed from the file, and the CP-850 codec. Transcribed so far are the Dateivorsatz, the
      Dateinachsatz and the Kennsatz C01; the remaining record areas are transcribed with the mapper
      of 3.12, against the same builder that already refuses a layout not adding up to 128 bytes
- [x] 3.12 EDA mapper for the Mahnbescheid application (record type `01`, format 4.0.00): key
      record, parties and their representatives, catalogued claims (number from 1.5, with the
      additional record each special number demands) and free-text claims, running and already
      computed interest, consumer-credit data, and the seven ancillary-claim areas — with the
      mapping documented in the code. Complete: key record, applicant and defendant with their
      statutory representatives (C05/C06 and C17/C18, which the format attaches to the party
      immediately preceding them — position is the only link, so the builder emits them there),
      the filing lawyer (C07–C11 via `EdaRepresentativeMapper`), catalogued and free-text claims
      with the additions their catalogue number demands, running interest (C26), already computed
      interest (C19), assignment (C25), consumer-credit data (C27), and the trailer sums.
      One rule of the format shaped the lawyer's area: a Kennziffer for the Prozessbevollmächtigter
      closes C07–C09 — a firm filing under its own Kennziffer has told the court who it is once, and
      repeating it is rejected — while C10 stays open because its fee declarations are made per
      application and cannot be stored in a Kennziffer. C10 is therefore where the day of
      instruction belongs, which decides the applicable RVG version under § 60 Abs. 1 S. 1 RVG;
      the ledger holds no such date, so it is asked for in the export step of 3.17 rather than
      guessed here. The seven ancillary-claim areas C28–C34 are mapped: the ledger's own cost types
      correspond to them one for one, which makes the mapping a lookup rather than a judgement — and
      a necessary one, since a court decides differently on a reminder charge than on collection
      costs. No record area of Satzart 01 is left unmapped
- [x] 3.12a **Offene Frage: der Auslagenbetrag des Prozessbevollmächtigten (`ASPVMBAUSL`, Satz
      C10).** Das Feld wird von uns nie gefüllt. Der Erzeuger könnte es — `EdaRepresentativeMapper`
      schreibt es aus `EdaProcessRepresentative.disbursements`, richtig beschränkt auf Fälle, in
      denen das RVG gilt —, aber nichts setzt diesen Wert: `DunningService.representativeOf()` lässt
      ihn aus, `DunningCase` hat kein Feld dafür, und `setDisbursements(...)` wird ausschließlich in
      Tests aufgerufen. Dass es ein Versehen und keine Entscheidung ist, zeigt das Nachbarfeld:
      `VV2300MBET` ist über `dunningCase.getOffsetAmount()` angebunden, in derselben Methode.
      *Nicht zu verwechseln mit den Auslagen des Gläubigers.* Die sind buchbar
      (`ClaimComponentType.PRECOURT_POSTAGE` → C28/`VPBET`, `PRECOURT_EXPENSES` → C28/`MBSKOBET`,
      seit 3.17c); dieser Weg funktioniert
      nachweislich, die Mahnkosten einer echten Testdatei stehen als C29/`MAHNK` darin. `ASPVMBAUSL`
      gehört dagegen in den Vergütungsblock der eigenen Kanzlei und ist keine Forderungsposition —
      die gesetzliche Verfahrensgebühr rechnet das Gericht selbst aus dem Streitwert, die Auslagen
      muss der Antrag nennen.
      *Warum offen und nicht einfach gebaut:* es ist unklar, welchen Betrag das Gericht erwartet und
      ob die Angabe verlangt ist. Die Referenzdatei `01-natperson-katalog11.eda` führt 12,00 €,
      während ihre Erfassungsanleitung für denselben Fall *„Auslagen/Nebenforderungen: keine"*
      festhält; 20 % der Verfahrensgebühr bei 5.000 € Streitwert wären gedeckelte 20 € (Nr. 7002
      VV RVG), nicht 12. Im selben Satz ist der Unterschied zwischen leer und `0,00` an anderer
      Stelle ein Verzicht (`IKUBET`, siehe A.7 der Referenz-README) — ein Feld, dessen Belegung eine
      rechtliche Erklärung sein kann, wird nicht auf Vermutung angebunden.
      *Zu klären mit dem Mahngericht:* welcher Betrag gehört in `ASPVMBAUSL`, ist die Angabe
      verlangt, und bedeutet leer dort einen Verzicht? Danach: Feld an `DunningCase` mit Migration,
      Eingabe und Vorbelegung im Export-Schritt (3.17), Durchreichen in `representativeOf()`, Tests.
      *Gefunden* beim Gegenlesen der Testdatei vom 02.10.2026 — durch einen satzartweisen Vergleich
      gegen die Referenzdateien, der zugleich zeigte, dass genau dieser Vergleich im Build fehlt
      (siehe `eda/reference/README.md`, Abschnitt „Was damit gebaut wird")
      *Geklärt am 26.12.2026 aus der Satzbeschreibung* (EDA-SB Satzart 01, Format 4.0.00, C10 Feld 6,
      Stand 27.10.2026), ohne Rückfrage beim Gericht (Ticket #3892 geschlossen): „Auslagenbetrag -
      nur wenn abweichend von Pauschale nach Nr. 7002 VV RVG", zulässig nur bei Anrede 1, 2, 3, 5, 6,
      7, und Fußnote 2: „Achtung: Eintragung 0,00 bedeutet hier Verzicht auf Auslagen (7001 und
      7002 VV RVG)!" Leer heißt also: das Gericht setzt die Pauschale selbst an. Die Datenübersicht
      des Online-Mahnantrags beschriftet das Feld genauso („Abweichende Auslagen von Nr. 7002 VV
      RVG"); die 12,00 € der Referenzdateien 01-09 sind eine Testeingabe in diesem Feld, nicht die
      Pauschale, und deshalb kein Widerspruch zu „Auslagen/Nebenforderungen: keine".
      *Entscheidung:* keine Eingabe dafür. Leer ist der Regelfall und richtig; konkrete Auslagen
      über 20 € im Mahnverfahren kommen praktisch nicht vor. Festgeschrieben ist dagegen der Schutz
      vor dem versehentlichen Verzicht: `EdaRepresentativeMapper` schreibt `ASPVMBAUSL` nur bei einem
      Betrag über null (`zeroDisbursementsAreNeverWrittenBecauseTheyWouldWaiveTheFlatRate`). Die
      Beschriftung im EDA-Viewer heißt jetzt „Abweichende Auslagen (statt Pauschale Nr. 7002 VV
      RVG)". Nebenbei: C10 steht in der Satzbeschreibung jetzt auf 27.10.2026; geändert wurde nur der
      Verweis in Feld 9 (§ 13b → § 13e RDG), der Satzaufbau nicht - im Code nachgezogen.
- [x] 3.13 Structural verifier (record length, framing, record order, per-area frequency, trailer
      counts, character set) with violations reported per record and field
- [x] 3.14 `AppUserBean` lawyer identification number (Kennziffer) with migration and the user
      administration field shown only for lawyer users (+ `.form`)
- [x] 3.15 Export operation in the EJB layer and the REST endpoint (export + validate), storing the
      file as a tagged case document linked to the dunning case. The export validates first, builds,
      verifies the finished file structurally, and only then stores the document and moves the
      status. *Deviation from the plan, deliberately:* the endpoint is `DunningEndpointV7`, not V8.
      A new resource is additive and breaks no existing client, and CLAUDE.md has new endpoints go
      into the current version — creating a version for it would fragment the API for nothing. It
      exposes the readiness check; exporting through REST follows once the confirmation step of 3.17
      has settled what a caller must supply
- [x] 3.16 EDA mapper and export for the Vollstreckungsbescheid application (record type `08`,
      format 4.1.00), reusing the record core. All eleven record areas are transcribed and the
      application is assembled. Note what the reuse does *not* extend to: the defendant records of
      this application are genuinely different — no salutation key at all, the designation across
      four name fields, the legal form in the address record — so they have their own mapping rather
      than the Mahnbescheid's. The record core, the value formatting and the framing are shared
- [x] 3.10a Delete a dunning procedure that has not left the firm, from the `Mahnverfahren` tab
      (`removeDunningCase` on the service and the interface, "Entfernen" in the panel + `.form`).
      The need is real because "Neue Mahnsache" creates at once, without a dialog: a mis-click
      otherwise leaves a procedure that can only be dragged along through the status field.
      Where the line runs, and why it runs there: a procedure still in preparation - no court file
      number, no procedural date recorded - is an entry somebody made, and deleting it removes a
      mistake. Once the application has gone to the court it is the firm's record of a court matter,
      and deleting would not undo the procedure at the court; it would only destroy what the firm
      knows about it - the journal with its dates, users and sources, the deadlines computed from the
      procedural dates, and the service date from which the interest of the components awarded
      interest *ab Zustellung* runs. Those procedures are ended with a status instead, which the
      model already has: `WITHDRAWN` and `COMPLETED`. `WITHDRAWN` is explicitly no route back to
      deletion - it is the answer to "this should not have been started", not a way to unsay it.
      The rule sits on `DunningCase` itself as `getRemovalRefusal()` / `isRemovable()`, next to the
      data it judges and following `EnforcementTitle.getMissingPrerequisites()`. That way the server
      enforces it and the panel can say *why* beforehand rather than greying a button out for reasons
      the user cannot see - and neither side can drift from the other.
      One cleanup the database does not do: `dunning_case_events` and `dunning_case_deadlines` hang
      off the procedure with `ON DELETE CASCADE`, but the follow-ups those deadlines created do not -
      `DunningCaseDeadline.reviewId` points at an `ArchiveFileReviewsBean` with no cascade behind it.
      They would have stayed in the calendar pointing at a procedure that no longer exists, so the
      deletion takes them with it. Note the difference from a *lapsed* deadline, which marks its
      follow-up done rather than deleting it: there something happened in the case, here nothing did
- [x] 3.17 Export confirmation step in the ledger workspace, pre-filled from the dunning case, with
      write-back of changed values (+ `.form`). `DunningExportDialog`, opened from "Antrag erzeugen"
      in the `Mahnverfahren` tab. A confirmation step and not one button, because the export is not
      undoable in any useful sense: it writes the file into the case, moves the procedure to
      "Mahnbescheid beantragt", starts the deadlines, and from then on the procedure can only be
      ended by a status (3.10a), not deleted.
      Three things are asked for that the ledger does not know. *Which positions go in* — a claim
      ledger is not an application, a position may be disputed, paid or deliberately left out, so
      every one is listed and ticked individually, with its amount, invoice number and interest-to
      date editable; the value in dispute follows the ticks. *The day of instruction*, which under
      § 60 Abs. 1 S. 1 RVG decides which version of the RVG the court applies to the fees it sets.
      *The offsetting* of Vorbem. 3 Abs. 4 VV RVG — only the part to be set off against Nr. 3305 VV
      RVG, not the whole pre-court fee — together with the declaration of unusual extent or
      difficulty (VV2300M).
      Those three are stored on the procedure by `V3_6_0_24` (`order_date`, `offset_amount`,
      `special_effort`, plus `file_name` for the six-character EDAID of the last export) and written
      back before the file is built, so a repeated export starts from what was applied for rather
      than from a blank form. They belong to the application and not to the Kennziffer — the
      Satzbeschreibung says so in as many words.
      The rest of the C07–C11 area needs no second entry: the lawyer is found by the Kennziffer of
      the procedure, and their bank details from the user profile become the account the defendant is
      told to pay into (C11). C07–C09 stay out, since the Kennziffer closes that area.
      *Found while writing the instructions for the reference files (see
      `src/test/resources/eda/reference/README.md`) and fixed here:* the key record never carried the
      general declarations at all. `VGLM1`/`VGLM2` say whether the claim depends on a
      counter-performance and, where it does, that it has been rendered — § 688 Abs. 2 Nr. 2 ZPO
      makes a Mahnbescheid inadmissible where it depends on one still owed, so an application
      without either declaration is monited. The Online-Mahnantrag refuses to reach its download
      without it; our files went out without it and would have come back. `ASTRVM` is the request
      under § 696 Abs. 1 ZPO to refer the matter on an objection.
      Added by `V3_6_0_33` as three flags on the procedure, written into the key record, asked for in
      the export step, and demanded by the validator: at least one counter-performance declaration,
      or the application is not ready. Deliberately two flags rather than one choice — the
      Satzbeschreibung says "Bei mehreren Ansprüchen können auch beide Felder belegt sein!", so they
      do not exclude each other and the validator must not read both as a contradiction.
      Two further defects fixed on the way. `toClaims` passed a null amount straight through, which would
      have applied for a position with an empty amount field; an input without an amount now applies
      for the position as it stands.
      And a bug class the first real export exposed: `java.util.Date.toInstant()` was called on
      values read back from JPA. A field mapped `@Temporal(DATE)` returns a `java.sql.Date`, whose
      `toInstant()` throws `UnsupportedOperationException` by contract — only `java.sql.Timestamp`
      converts. It surfaced in `EdaValues.date` on the new `order_date`, but the same idiom sat in
      four more places reading DATE-mapped fields: `DunningDeadlineCalculator.toLocalDate` (every
      procedural date), `DunningStagePlanner.dueDate` (`DunningStageEvent.sentDate`), and two follow-
      up computations in `ClaimLedgerService` (the reminder deadline and `EnforcementTitle`'s
      limitation date). Two of those sit inside `try`/`catch` blocks that log and continue, so the
      failure would have been silent — no deadlines, no follow-up, no error. All now convert through
      `Instant.ofEpochMilli(date.getTime())`, which is right for all three date classes. The
      remaining conversions in `ClaimInterestCalculator` read TIMESTAMP-mapped fields and are sound;
      its caller-supplied key date is hardened all the same, since a stored date can be handed in.
      A third one the first export exposed: `EdaFieldLengthException` and `EdaEncodingException` live
      in the EJB module and are not on the desktop client's classpath, so letting one escape a remote
      method turned a precise sentence — which value, which field, how much too long — into
      "Failed to read response" with a `ClassNotFoundException` underneath. `exportApplication` now
      translates both into a plain `Exception` carrying their message, and the dialog walks the chain
      of causes rather than showing a wrapper's empty message. No EDA type appears in any remote
      signature; these two escaped as thrown exceptions only.
      And the document tab does not poll: a file created from a dialog only appears once the case is
      reopened unless a `DocumentAddedEvent` is published. The export does that now — and so does
      `ClaimStatementDialog`, which stored the claim statement without one since it was written
- [x] 3.17a Title from the Vollstreckungsbescheid (09.12.2026). The court's issuance message
      moved the procedure to `VB_ISSUED` but left the title to be typed again - court, file number,
      dates - although the procedure knows all of it. `DunningTitleDraft` drafts the title from the
      procedure; `ClaimLedgerServiceRemote.getOrDraftTitleForDunningCase` returns the stored title
      of a procedure or that draft. The link is `enforcement_titles.dunning_case_id` (migration
      3.6.0.69, `ON DELETE SET NULL`), and `addTitle` refuses a second title for one procedure.
      In the client: button "Titel..." in the `Mahnverfahren` tab once the VB is issued, and after a
      message import that reported a VB, a question per procedure; both open the title on the
      `Titel` tab. Nothing is stored without the user saving.
      *Covered positions are a proposal:* which positions an application carried is chosen in the
      export dialog and not recorded at the procedure, so all positions apart from enforcement costs
      are pre-ticked. *Debtors are not set*, as the title dialog does not edit them either.
      Alongside: a Vollstreckungsbescheid no longer reports a missing clause (§ 796 Abs. 1 ZPO) -
      `EnforcementTitleType.isClauseRequired()`, used by `EnforcementTitle` and the measure planner.
- [x] 3.17b Litigation court list (10.12.2026). The court picker in the party dialog offered the
      court master data unfiltered - in practice the twelve dunning courts with the postcode of their
      dunning department, wrong as a litigation court - and pointed to a beA import that fills the
      contacts, not the court directory. The EDA application names the court by kind, postcode and
      place only (C16: PGM, PGPLZ, PGO), so no address is needed - but the postcode has to be the one
      of the street address. Now `litigation-courts.txt` in `referencedata` (638 AG, 115 LG) from the
      Orts- und Gerichtsverzeichnis (address list Stand 07/2023, released under the LIFG BW), read by
      `BundledLitigationCourtDirectory`, chosen in the new `LitigationCourtSelectionDialog` (+ `.form`)
      with free-text search pre-filled with the debtor's place.
      *Why not the beA directory:* a sample of 80 courts in 12 postcode areas matched in 72 cases,
      but gave the bulk-recipient postcode for AG München (80315 instead of 80333), AG Nürnberg and
      AG Tiergarten - exactly the error the dunning court rejected for Stuttgart - and carries
      neither kind of court nor XJustiz id. The XJustiz ids were checked against GDS.Gerichte 3.7
      (02/2026); the only change since 07/2023 is the division of the Landgericht Berlin
      (Landgericht Berlin II, F6529, for civil matters), recorded in the file.
      *Open:* permission of the Koordinierungsstelle to ship the list (asked for by Jens), and a
      current state of the list.
- [x] 3.17c Findings of the court's test run (11.12.2026, ten applications K1-K10a). All ten files
      were accepted technically; K1, K3, K4, K8 and K10a were issued, K2 (applicant outside the
      test court's district - expected), K5, K6, K7 and K9 were monished. Fixed:
      *Outlays (K9).* Every outlay went into C28/`VPBET` with its name in `MBSKOBG`; the court
      monished both - `VPBET` admits forms and postage only, and the reason belongs to `MBSKOBET`.
      New cost type `PRECOURT_POSTAGE` ("Auslagen für Vordruck/Porto") → `VPBET`;
      `PRECOURT_EXPENSES` is now "sonstige Auslagen des Gläubigers" → `MBSKOBET` + `MBSKOBG`. Both
      share one C28 record (`EdaAncillaryClaimMapper.mapExpenses`).
      *Monition date.* `EdaMessageReader` did not read `MOD` from the monition key record; the
      message came without a date.
      *Validator.* Refuses: default interest on a consumer loan above five points over the base
      rate (§ 497 Abs. 1 BGB, K7); other outlays named only "Auslagen" (K9), or reasons longer than
      35 characters. Warns: a fee under Nr. 2300 VV RVG above 1,3 with flat rate and VAT unless
      special effort is declared (K9); collection costs beside that fee (K9); an offset above 0,75
      of the fee (K9); postage booked as other outlays; for catalogue 19, 20 and 90 a litigation
      court that is no Amtsgericht or sits in another place than the flat (§ 29a ZPO, § 43 WEG;
      K5, K6). The 1,0 fee comes from `DunningFeeServiceLocal.lawyerSingleFee`.
      *Open:* K10a - the agreed fee in `IKUBET` was printed as "Vergütung Inkassodienstleistung"
      without the lawyer's fee; to be clarified with the court. Error keys of monitions (`FSCHL`)
      are shown as numbers only; a Rechtspfleger monition (K9) carries no data records at all.
- [x] 3.17d Findings of the court's second test run (14.12.2026, the ten applications again, each
      in a case of its own). All accepted technically; eight issued, K2 and K9 monished. Fixed:
      *Input tax (K9, key 593).* C10 `VORSTM` was mapped but never set, so the court took every
      applicant as entitled to deduct input tax: it set the 3305 fee without VAT on all issued
      orders and monished a 2300 fee claimed with VAT as excessive. New declaration
      `DunningCase.applicantWithoutInputTax` (nullable, migration 3.6.0.74), a checkbox in the
      export dialog, passed on in `representativeOf()`. Undecided, it defaults from the address
      book: set where no applicant's contact is marked "vorsteuerabzugsberechtigt"
      (`DunningCase.defaultApplicantWithoutInputTax`). That flag is rarely maintained, so a company
      under the declaration is warned about.
      *Validator.* The maximum of the 2300 fee includes VAT only under that declaration (net 248,80
      instead of 296,07 at 2.000 €). Refuses a company without legal form and a legal representative
      without function (K2: the court read the GmbH as a person without names and missed the
      Vertretungsverhältnis; the clerk may confirm neither).
      *Error keys.* The court's list (Stand 14.12.2026, 899 keys) is shipped as
      `eda/fehlerschluessel.txt` and read by `EdaErrorKeys`; a monition now names each key with its
      text and the values the court quotes from the application, and says so where a monition
      through the clerk carries no data records (reasons in writing only). The import dialog shows
      the full text as tooltip and on selection.
      *Clarified with the court:* the agreed fee under § 4 Abs. 2 RVG is printed as
      "Vergütung Inkassodienstleistung" for a lawyer too - nothing to change (K10a).
- [x] 3.17e Court messages at a glance. The import dialog marks each position with an icon -
      green for good news, yellow for news that needs a look or carries a warning, red for a failure
      (monition, failed service; `EdaMessageInterpreter.isFailure`). The EDA viewer shows a court's
      file by message as well: the heading counts what it contains (failures in red), the formatted
      tab groups the records under one node per message with the same icons, its meaning, the
      matter and the figures it carries (claim, costs, payee, payment in euros), and the second tab
      ("Nachrichten") lays the messages out as a page that can be filed like the application page
      (`EdaMessageSummarizer`, same PDF writer).
- [x] 3.18 EDA viewer: formatted view resolving record types, section markers and fields, raw
      record view, tabbed panel and integration into the document viewer of `ArchiveFilePanel`
      (+ `.form` files). `EdaPanel` implements `PreviewPanel` and is registered in
      `DocumentViewerFactory` for `.eda`, so an exchange file opens in the case's document preview
      like any other document, without a route of its own.
      Both views earn their place. The formatted one resolves every record against its
      Satzbeschreibung and names the fields, because 128 bytes with nothing between the fields means
      reading by counting columns. The raw one keeps the file exactly as it stands, because when a
      court complains about a file the question is what is actually in it, byte for byte.
      The heading answers the direction first — an application the firm sent or a message the court
      sent back — and derives it from the record type in the file header rather than from where the
      document sits in the case, which is what 3.10's message import needed too.
      The resolving happens server-side, where the Satzbeschreibungen live: `EdaDocumentDescriber`
      turns a file into the serialisable `EdaDocumentView`, reached through
      `describeEdaDocument(documentId)` with the case's access check. The client draws it and does
      the raw view from the bytes it already holds. A record no description covers is still shown
      with its raw line and no fields, so a file from a newer format version stays partly readable
      instead of appearing empty; filler is left out, since reserved space would bury the fields that
      do say something. Tests write a file with the builder and read it back with the describer, so
      what is verified is that writer and reader agree — a description that had drifted from the
      writer would be worse than none, because it would be believed.
      The fields are named too, not only the records: `EdaFieldLabels` carries the "Feldname lang"
      column of the Satzbeschreibungen for all 267 field names, so the tree reads
      "Anspruchsbetrag [ASPBET]" rather than "ASPBET". The short name stays beside the long one on
      purpose — it is what a monition of the court will name. The table is deliberately apart from
      the layouts: a layout says where a field sits and how long it is, which is what writing and
      parsing need and must not depend on a label; a field with no entry is shown under its short
      name rather than suppressed. A test walks all three layout registries and fails on any field
      the table does not name, since drift would leave raw short names exactly where the file is
      least self-explanatory.
      One thing the first stored file showed: the document was named after the own reference, which
      is normally the case file number — and a German one carries a slash. That is a path separator
      to every program that saves the file locally afterwards. All three document names the feature
      produces now go through `ServerFileUtils.sanitizeFileName`: the exchange file, the claim
      statement (where the name can be supplied by the caller) and the reminder letter (whose name
      comes from the freely configured stage name, "1./2. Mahnung" being a plausible one)
- [x] 3.19 Tests: status transitions, deadline generation/recalculation, fee credit, message import.
      Three of the four were already covered by the classes that carry the decisions:
      `DunningDeadlineCalculatorTest` (18) for generation and recalculation including the shift to
      the next working day under § 222 Abs. 2 ZPO, `DunningFeeCalculatorTest` (16) for the fee
      credit, and `EdaMessageReaderTest` (11) plus `EdaMessageInterpreterTest` (12) for the import —
      which message moves a procedure and which only reports.
      What was missing sat inside `DunningService` where no test could reach it, and two pieces of it
      are decisions rather than plumbing, so they moved out. `DunningStatusPolicy` holds the
      regression guard and the procedural dates: the guard is what makes re-reading a court file safe
      at all, and since the import works from a document of the case rather than an inbox, re-reading
      one is the normal case and not an accident. `DunningWorklistSelector` holds the filtering, the
      "objection period run" question — computed from the service date rather than read from the
      deadline records, so it answers even where the calendar entries were never created — the
      earliest open deadline, and the CSV.
      Two things the new tests pinned down that the code got right but nothing was holding: on the
      last day of the objection period nothing has expired yet, because the period ends with the
      expiry of that day (§ 188 Abs. 2 BGB); and a semicolon in a party name is quoted, since
      otherwise it shifts every following column of that row into the wrong one
- [x] 3.20 Tests: record layouts against the worked examples of the Satzbeschreibungen, mapping per
      claim and ancillary-claim type incl. catalogued claims with their required additional record,
      interest from service written with an empty start date, CP-850 round-trip incl. umlauts,
      validation and verification failure paths, export document storage and re-export history.
      *Covered so far:* interest from service with an empty start date, the CP-850 round trip with
      umlauts, the validation and verification failure paths, catalogued claims with their required
      additional record, the seven ancillary-claim types each into its own area, and the party
      records against the official "Eintragungsbeispiele" — which
      caught a real error: a GmbH & Co. KG takes salutation key 4 with an empty legal-form field,
      while an AG & Co. KG, which looks like its near relative, takes no key and carries its legal
      form; the mapper had treated both as ordinary legal persons.
      The last open item — export document storage and re-export history — turned up two defects
      rather than only missing tests, so `DunningExportPolicy` now carries the decisions and is
      tested against them.
      A repeat export is a normal thing: a monition has to be answered with a corrected application.
      But it was allowed at any point, and on a procedure the court had already decided it silently
      reset the status to "beantragt" and overwrote the application date with today. The policy now
      refuses an export once the court has issued, served or otherwise decided — after that, another
      application is a new procedure, not a repeat of this one — and the day the application first
      went out is kept, since a corrected application does not start the procedure again and § 167
      ZPO ties the effect of service back to the day it was applied for.
      Second, every export produced a document of the same name, so two of them could not be told
      apart. The name now carries the EDA file name of that export, and the export step generates a
      fresh one for a repeat rather than reusing the last. That is not cosmetic: the receipt the
      court sends back (Satzart 90) names the file and carries no procedure reference at all, so the
      file name is the only thread from a receipt to what was sent. The journal says which export was
      a repeat, because two identical entries would leave the reader to work out which one the court
      answered

## 4. Phase 4 — Enforcement

- [x] 4.1 `EnforcementMeasure` entity, catalog of measure types and their configuration.
      `EnforcementMeasure` (V3_6_0_37) records what was done, to whom, when and what came of it —
      a workflow object, not a second place where money lives: what is recovered is booked into the
      ledger. It names its debtors explicitly rather than taking all of the ledger's, because
      enforcement runs against the debtor named in the title and can be pursued against one joint
      debtor and not another. The addressee is frozen in the wording used towards them, like a party
      designation, so a measure filed years ago stays reconstructable after a bailiff's district has
      been redrawn.
      `EnforcementMeasureOutcome` distinguishes the six the specification asks for, and the
      distinction that matters is `isClosed()`: a stayed measure — the debtor paying by instalments
      under § 802b Abs. 2 ZPO — has *not* run its course. If the instalments fail it goes on from
      where it stood rather than being started again.
      The kinds are a table (V3_6_0_38, fifteen seeded entries), not an enum. Firms differ in what
      they use and a practice that never files a compulsory mortgage should not have to look at one;
      and what a kind entails — which ZVFV annex, which addressee, which follow-up period, whether
      it needs a title at all — is configuration. `form_key` names the annex rather than a template,
      because templates carry validity periods and the one in force when the measure is created is
      the one to use.
      *Corrected in V3_6_0_39:* the annex numbers of the seed were given from memory and several
      were wrong. The ZVFV 2022 has eight annexes, and the two mistakes mattered: the attachment
      order is Anlage 4, not 2 — Anlage 2 is the application for a judicial search order, which I
      had recorded as having no form at all — and there is only **one** attachment application
      whether the claim is maintenance or not. What differs is the itemisation attached to it,
      Anlage 7 against Anlage 8, so the type gained a second key, `itemisation_form_key`, and the
      bailiff order takes Anlage 6. The correction updates only rows still carrying the wrong value,
      so a firm that fixed it first keeps its own.
      `EnforcementMeasurePlanner` answers which kinds can be taken today and, for the rest, what is
      missing — each of the three conditions of § 750 Abs. 1 ZPO named separately, because "the
      title is incomplete" does not tell a firm what to go and fetch. It also holds the 750-euro
      floor of § 866 Abs. 3 ZPO for the compulsory mortgage. Kinds that cannot be taken are returned
      with their reason rather than dropped: a dialog that silently omits the bailiff order leaves
      the user wondering.
      `MigrationConventionsTest` gained two further checks, both paid for by a failed deployment.
      Hibernate writes an `@Enumerated(STRING)` as the name of the constant, so a typo in a seed
      settles into the database without complaint and surfaces much later as an
      `IllegalArgumentException` far from its cause; every uppercase literal of these migrations now
      has to be an addressee type, an outcome or a form key.
      And V3_6_0_38 failed on deployment with "Duplicate column name '1'": only the first of the
      fifteen seed blocks aliased its columns, and a derived table names an unaliased column after
      the text of its expression — so three columns holding the literal 1 were three columns called
      "1". The test now derives the column names of every `FROM (SELECT ...)` the way MySQL does and
      requires them to be distinct. Removing the aliases again makes it fail with the offending
      name.
- [x] 4.2 Form template management (PDF + field mapping + validity). **Model, import of the default
      package and the administration UI are built; profiles exist for all eight annexes (5.5c).**
      *Two decisions, both the user's.* The PDFs live in the database — the number of forms is small
      and the versions few, and a backup of the database is then a backup of everything needed to
      reproduce a filing. And the forms of a measure are a list with roles, not a column each.
      The second deserves its reasoning. `form_key` and the hastily added `itemisation_form_key`
      were really two entries of one list, and the list is longer than two: an attachment order is
      the application (Anlage 4), the draft order the court adopts as its own (Anlage 5) and the
      itemisation (Anlage 7 or 8). Three is the most any kind needs today — but the number is not
      the point, the **role** is, because it decides what fills the form: the application from the
      measure, parties and title, the draft from the same in the language of a decision, the
      itemisation from the ledger through 4.4. Three unnamed columns would leave the code to work
      that out from their order. V3_6_0_41 moves the two columns into
      `enforcement_measure_type_forms` and adds the draft orders, which had been missing entirely —
      the court expects the draft with the application.
      V3_6_0_42 adds the templates with their validity and the mapping profile. The profile belongs
      to the **version**, not the form: a new version may rename its fields, and a profile written
      for the old one would address fields that no longer exist. It is rows rather than a document
      in a column, because a profile is edited a field at a time, compared between versions and
      checked against the form — and a mapping naming a field the form no longer has should be a
      query, not a parse.
      `EnforcementFormTemplateSelector` picks the version in force on the day the measure is
      created. Where none is in force it **warns rather than refuses**: a firm that has to file
      today cannot wait for us to ship a template, and filing on last month's form beats not
      filing. Two versions valid at once is a master-data defect; the newest is used and said to be
      a guess.
      Ten tests, three mutations killed. A fourth survived at first and was worth the catch: the
      boundary test checked *which* version came back on the day a new one takes effect, and under
      an exclusive start date the same version came back through the "none valid" branch — right
      answer, wrong reason. It now asserts the selection is current as well.
      *The default package is imported, on a button.* The eight forms moved from the test resources
      to `src/main/resources/zvfv/` so they exist once in the repository and travel in the
      deployment; the field index stays behind as working material. `EnforcementFormPackage` holds
      what cannot be read off a file — which file is which annex, since the publisher names them
      "Antrag_Pfaendungsbeschluss" and not "Anlage 4" — and `EnforcementService.importDefaultForm​Package()`
      creates a template per form. It runs without harm a second time: a form already held under the
      same version is left as it is, adjustments included. The import adds what is missing and
      changes nothing that is there.
      Deliberately **not** on startup. `ContainerLifecycleBean` wires reference data and writes
      nothing to the database today, and giving it silent write access for this would be the wrong
      trade; the forms are master data of an installation and appear because somebody decided they
      should. An empty template store is visible in the enforcement tab instead.
      Considered and rejected: the PDFs as hex literals in a Flyway migration. 3.1 MB become 6.2 MB
      of hex, a single statement of that size runs into `max_allowed_packet`, the file is frozen by
      its checksum forever — every new form version another one — and the bytes would sit in the
      repository twice.
      Seven tests on the package, three mutations killed: naming a file that is not shipped, listing
      a Hinweisblatt (which looks like a form and carries no fields) as an annex, and giving two
      entries the same annex number.
      *The vocabulary a profile is written against.* `EnforcementFormDataSource` answers the keys a
      mapping may point at — `glaeubiger.name`, `schuldner.ist_herr`, `forderung.gesamt` — built
      from the measure, the parties, the title and the itemisation of 4.4, so the form and the
      firm's own statement cannot disagree about a sum.
      Deliberately a closed vocabulary and not an expression language. A profile is written by an
      administrator, not a programmer; a language would let them write something almost right, and
      the place that shows is a form already at a court. A closed set can be offered in a list and
      got wrong only by choosing the wrong key, which is visible when the form is read back.
      The tick marks are keys of their own for the same reason. The forms do not ask for a
      salutation, they offer four boxes — Herr, Frau, Unternehmen, Sonstige — so the vocabulary
      answers in that shape and the profile stays a plain assignment of field to key. A key plus a
      condition would be a small language again.
      Two properties carry it: **every key answers** whether or not the case has the data, so a
      profile pointing at something absent clears the field instead of leaving what the template
      held; and the designation used towards the court goes before the contact's current one, so a
      filing stays reconstructable after somebody tidies an address.
      Thirteen tests, four mutations killed — among them writing "Deutschland" into the field
      labelled "Land (wenn nicht Deutschland)", and ignoring the frozen designation. A fifth
      survived and was worth it: the test called "a company is a company whatever its salutation"
      gave its company no salutation, so a company carrying a stale "Herr" would have been ticked as
      a company *and* as a man. The fixture now carries one.
      *The profile for Anlage 1* (V3_6_0_43, 40 fields) assigns the bailiff order's fields to those
      keys: addressee, who is filing, creditor, debtor, reference, place and date — what an order
      needs at minimum. The options of § 802a Abs. 2 ZPO belong to the individual measure, not to
      the form, and arrive with the measure UI.
      `field_label` carries the form's own tooltip alongside each assignment. It is the only evidence
      that a mapping means what it claims: `Textfeld 220` says nothing, "Name/Firma" says something,
      and if a later version gives that name a different meaning the comparison against the field
      index shows it.
      `Anlage1MappingTest` holds the profile against both ends — every field it names exists in the
      form, every key it uses is one the vocabulary answers, every recorded label still matches, and
      no tick key sits in a text field or the reverse. Plus the through-test: fill the form from the
      profile and accept not one rejection.
      *What none of that proves* is that a field **means** what its label says — that the block on
      page 3 carrying a Geburtsdatum really is the debtor and not a second creditor. The labels
      repeat across blocks ("Name/Firma" appears for creditor, debtor and representative alike), so
      the assignment was read off the form's order. Settled the only way it can be: a filled sample
      was produced from the profile and checked against the form. Creditor, debtor and the filing
      firm each land where they belong.
      *The administration UI* sits under Finanzen → Vollstreckungsformulare and needs the system
      administrator role. It imports the shipped package on a button and reports per form whether it
      was taken over or already held — a bare "done" would leave open whether an adjusted template
      had been overwritten, and it had not. A new version is added beside the old rather than
      replacing it, and the old one gets an end of validity: a measure generated under it was not
      wrong, it was current. Removing warns that the record of the version survives on the measures
      but the file does not, and points at ending the validity instead.
      The fields of the selected form are listed with the label the form carries for each, because
      the technical names say nothing and without the labels writing a mapping profile would mean
      counting fields on the printed form.
      *A destructive bug, found by a user opening that dialog.* `getFormTemplates` loaded the
      templates through the facade and set their PDF content to null before returning them, to keep
      a listing off the wire. What comes out of a facade is **managed**: the clearing was flushed to
      the database when the transaction committed. Opening the administration dialog therefore
      listed the templates correctly and deleted every stored PDF at the same moment. The symptom
      the user saw was the next one along — the field list stayed empty, because there was no longer
      a file to read fields from.
      The listing is now a `SELECT NEW` projection, which builds unmanaged instances and never holds
      the content at all. `NamedQueryProjectionTest` guards it: a projection whose argument count
      stops matching a constructor is not a compile error and not always a startup error either —
      it surfaces the first time a user opens the dialog. It also holds the no-argument constructor
      that JPA needs and which adding the projection constructor silently removes.
      Two consequences for recovery. The import now fills in a **missing file** on a template it
      already holds: a template without a PDF is not a firm's adjustment, it is a template nothing
      can be produced from, and "adds what is missing" covers it. And asking for the fields of a
      template without a file now says so instead of returning an empty list, which read as a
      statement about the form rather than about the template.
      *The mapping profile was a seed that never ran.* V3_6_0_43 inserted the assignments by
      selecting from `enforcement_form_templates` — and that table is empty at deployment, because
      the templates are created later, on a button. The SELECT matched nothing, the migration
      inserted nothing, and it reported no error: the kind of seed that looks like it worked. The
      profile for Anlage 1 was simply absent from every installation.
      It belongs to the shipped package, beside the PDF, and is written by the import — which is
      also where it is present at the right moment on a fresh installation. `zvfv/mapping/ANLAGE_1.txt`
      now holds it and `Anlage1MappingTest` reads it from there; the migration stays as a no-op
      because Flyway knows it by its checksum — unchanged, down to its comments: a header added
      afterwards changed the checksum and made every installation that had already run it refuse
      to validate. Why it does nothing is recorded in `design.md` instead.
      The import fills a missing profile the way it fills a missing file, and only a missing one: a
      profile a firm has adjusted is its own, and an import that replaced it would undo work nobody
      asked to have undone.
      The profile for the itemisation (`zvfv/mapping/ANLAGE_6.txt`, 115 fields) followed, and with
      it the per-slot vocabulary it needs. Anlage 6 is not a form with rows but one with places:
      two blocks for titled principal claims, three for titled costs — each headed by what it
      claims of them —, two interest lines per block that have ended and two that still run, and
      one free line per section. Which claim goes where is a legal statement rather than a layout
      decision, so `EnforcementItemisationSlots` makes it, apart from the filling and tested on its
      own: assessed costs only under "Festgesetzte Kosten", the costs of the dunning procedure only
      under a Vollstreckungsbescheid, and anything that finds no place is reported instead of
      dropped — the form would otherwise look complete while the bailiff collected less than the
      title allows.
      The assignment was not guessed from the order of the field names. The names say nothing
      ("Textfeld 4") and here the tooltips say almost as little ("Betrag", "Zahl", "Datum von");
      what a field means follows from where it sits. It was read from the geometry: the widget
      rectangles out of the PDF, the printed labels with their coordinates beside them, matched
      line by line. `ZvfvMappingProfileTest` now holds every shipped profile against its form —
      field names, keys, labels, field kinds, double assignments, and a fill of the real PDF
      without a single rejection — and covers the next annex the day its profile arrives.
      Two defects surfaced on the way, both of them silent. `EnforcementItemisation.totalDemanded()`
      subtracted payments a second time, although a statement position already comes net of them:
      a ledger with a 500 euro payment sent the bailiff out for 500 euro too little. The assertion
      that covered it described a statement that never occurs, because its fixture was built by
      hand instead of coming from the service. And `calculateClaimLedgerTotals` normalised its key
      date with `setHours`, which a `java.sql.Date` from a `@Temporal(DATE)` field refuses by
      contract — invisible while every caller passed a date it had built itself, and thrown the
      moment the enforcement forms passed the measure's ordered date. `SqlDateMutationTest` now
      bars mutating a date in place anywhere in this code.
      *Still open in 4.2:* editing a mapping profile in the UI, and the profiles for Anlagen 2 to 5,
      7 and 8 — the Gerichtsvollzieherauftrag is complete, the Pfändungs- und Überweisungsbeschluss
      is not.
      *Closed on 20.12.2026.* The profiles for Anlagen 2 to 5, 7 and 8 arrived with 5.5c, and
      "Zuordnung übernehmen" and "Von Fassung übernehmen" with 4.6 and 5.5a. What remains is editing
      a single field assignment in the UI; it is not part of this change. Until it exists, a field
      that "Von Fassung übernehmen" leaves behind stays empty and is filled in on the form itself,
      as `doc/` says.
- [x] 4.3 New name-based AcroForm filler beside `PdfFormsAccess`. **The filler is built and tested
      against the real forms; storage in the case and recording of the form version came with the
      service of 4.8.**
      Beside `PdfFormsAccess` rather than inside it because the two solve different problems. That
      one fills a firm's own templates, where a placeholder is written into a field's value or its
      tooltip and is found by searching for it. The ZVFV forms carry no placeholders: their fields
      have fixed names, meaningless in themselves, and a mapping profile says which holds what.
      Searching would find nothing.
      *Check boxes are where this earns its keep.* A box is not ticked by writing "true" into it;
      each carries an on-state of its own, and `AcroFormFiller` reads it from the field rather than
      assuming it. A value that means neither clearly ticked nor clearly empty is **refused**, not
      guessed at — ticking a box because the data said "vielleicht" would assert something nobody
      said, and nobody would notice before the court did. "nein" and "false" untick it.
      *Mandatory fields come from the profile, not the form.* None of the eight forms sets the
      Required flag on a single field, so there is nothing in the PDF to validate against; the
      profile names them and `AcroFormFillResult` reports which stayed empty. It separates three
      findings of different weight: a field the form does not have (a broken profile), a mandatory
      field left empty (missing data), and a value that could not be applied (the dangerous one).
      Twelve tests, every one against a real court form and every one **reading the saved file
      back**. Setting a value and believing it is how one produces a form that looks right in the
      code and is empty on the paper. Five mutations — hard-coding the on-state, accepting any
      non-empty value as ticked, swallowing unknown fields, letting whitespace pass as a mandatory
      entry, not flattening — all killed.
      *Noted for 4.9:* Anlage 4 is the application and Anlage 5 the draft order the court adopts, so
      a PfÜB measure produces **two** documents, not one. The measure type carries only `form_key`
      today; that needs a second one, or the draft has to be derived from the application.
- [x] 4.4 Claim itemisation for ZVFV Anlagen 6–8 from the ledger, sharing the statement calculation.
      *Five defects only the produced document showed.* Two forms were generated from a real ledger
      and read back: everything came out at 0,00, the debtor was ticked as "Sonstige", the firm's
      block stayed empty and the single claim stood under "Weitere Forderungen".
      The zeroes: `assembleClaimStatement` counted its key date from the *beginning* of the day.
      The key date is a measure's ordered date, a DATE column, so everything booked on that day lay
      behind it - and `calculateClaimLedgerTotals` counted to the end of the same day, so one
      statement contradicted itself, totals with the claim beside positions of nothing.
      `ClaimLedgerKeyDate` now holds the rule once, for all four paths.
      The tick: a contact carries two fields that read like a salutation. The "Anrede" list of the
      contact editor writes to `title`; `salutation` is the "Begrüßung", the opening line of a
      letter. Both the enforcement forms and `EdaPartyMapper` read the second, which never matches,
      so every natural person came out as neither man nor woman - on the form as a tick beside
      "Sonstige", on an EDA record as an unspecified salutation key. `ContactSalutation` is now the
      single reader, and both call sites are pinned by a test.
      The firm's block: `filedBy` and the place were passed as null throughout, so the block
      "Kontaktdaten des Auftraggebers" could not fill. They come from the filing user's master data
      now.
      The profile: `bevollmaechtigter.*` was mapped onto page 1's debtor summary. That block and
      the one below it carry the same labels - "Name/Firma", "Straße", "Postleitzahl", "Ort" - so
      the label test could not see it; the geometry could. The firm would have been printed as the
      debtor, and it stayed invisible only because the firm's data were never filled. The
      addressee block has no address fields at all, so four keys had no place on the form and were
      dropped.
      The single claim: a title records which claims it covers, and nothing fills that list yet.
      Read as "covers nothing" it made every claim a further claim and produced a bailiff order
      without one titled principal claim - absurd, since enforcement runs on a title in the first
      place (§ 750 Abs. 1 ZPO). A title with no recorded coverage now covers everything, and
      `coverageKnown` keeps the assumption visible. Recording a narrower coverage needs a user
      interface that does not exist yet.
      *A sixth, found in the ledger behind them.* A ledger stopped computing interest: its only
      booking, the principal claim of the component, was stored as an interest booking. The booking
      editor does not list "Hauptforderung" - a principal claim is made with the component and never
      by hand - so opening an existing one selected nothing, left the first entry of the list
      ("Zinsen") showing, and the save read the disabled box regardless. Opening the booking and
      confirming it turned the claim into interest; an interest booking does not raise the
      principal, and as interest runs on the principal, the interest disappeared with the claim.
      The dialog now shows an existing booking's kind even when the list does not offer it, and
      keeps kind and component on save. `updateClaimLedgerEntry` keeps both as well, for every
      caller including the REST API: what a booking is, is decided when it is made, and a booking
      of the wrong kind is reversed and entered again rather than reinterpreted.
      *And a seventh, from the same test run.* The value limit of § 866 Abs. 3 ZPO was measured
      against a figure nobody could see: the position was set to 500 euro, the compulsory mortgage
      stayed available, because the ledger still carried the booking of 5.000. The amount at a
      position is not what is owed - the bookings are, and the field merely repeats the booking
      made with the position. `ClaimComponentAmountChange` now decides what the ledger does when
      that field changes: the one booking made with the position follows it, and as soon as
      anything else has been booked on it - a payment, interest, a second claim - the change is
      refused with its reason, because interest has run on the old figure and a payment was
      allocated against it. A correction belongs in the bookings, where a ledger moves.
      The tab order of the ledger follows the work now: master data, positions, bookings, totals,
      statement, then the dunning tabs, then title and enforcement, base rates last. Reordering
      turned up a check on `getSelectedIndex() == 3` that was meant for the statement tab and had
      been pointing at the dunning procedure ever since those tabs were inserted - the statement
      was refreshed when the wrong tab was opened and never when its own was. It compares the
      component now, which no reordering can break.
      **Derived from the claim statement, not computed a second time.** The specification requires
      the two to agree; deriving makes them agree by construction rather than by a test that has to
      be re-run whenever either side changes. Two calculations meant to produce the same figure
      eventually stop doing so, and the day they diverge is the day a bailiff collects a different
      sum from the one the firm's own statement shows.
      *A gap in the model had to be closed first.* Anlagen 6 to 8 give a titled claim a different
      line from a further one, and the bailiff acts on the difference — he enforces what the title
      carries and nothing else. But a title did not know which positions it covered: there was no
      link between `EnforcementTitle` and `ClaimComponent` and no date on a component to infer one
      from. V3_6_0_40 adds `enforcement_title_components`. Without it the classification would have
      been a guess, and a guess here either asks the bailiff to enforce without a basis or leaves
      out what the title awards.
      Where a title says nothing — one recorded before this was tracked — everything goes on the
      further line and the itemisation is **marked as not knowing**. That asks for less than the
      title allows rather than more, and it is visible rather than silent.
      Costs the title does not carry are not a further *claim*: the costs of the enforcement itself
      are recoverable under § 788 ZPO without a title of their own, and the form gives them their
      own line.
      The rate goes on the form, not the money — the bailiff works out the interest on the day he
      collects. So the row carries the rate, which of the form's two boxes applies ("Prozentpunkte
      über dem Basiszinssatz" or "Prozent") and from when it runs, all taken from the continuing
      interest the statement already worked out rather than derived from the interest rules again.
      Fourteen tests, five mutations killed: deducting a reversed payment twice, treating any
      booking as a payment, filing untitled costs as a further claim, declaring everything titled
      when the coverage is unknown, and writing the computed rate where the margin belongs.
- [x] 4.5 Third-party debtors incl. § 840 ZPO declaration deadline and payment booking.
      An attachment does not reach into the debtor's pocket; it reaches whoever owes him something -
      the employer, the bank, the tenant. Those persons owe the creditor nothing, so they are no
      parties of the ledger: `enforcement_third_party_debtors` (`V3_6_0_47`) hangs each of them on
      the one measure that named him, with the kind of claim attached at him (`AttachedClaimType`:
      Arbeitseinkommen § 850c ZPO, Kontoguthaben § 833a ZPO, Miete, sonstige), what identifies it -
      an IBAN, a staff number - and the two dates that carry the work.
      Those dates are the point of the whole record. Service of the order starts the two weeks of
      § 840 Abs. 1 ZPO; `ThirdPartyDeclarationDeadline` computes them and `EnforcementService`
      creates a follow-up for them through the same `FollowUpCalendarSelector` the dunning side
      uses, replaces it when the service date is corrected, and closes it when the declaration
      arrives - however late. A period nobody watches is not a formality: a third-party debtor who
      stays silent is liable for the damage (§ 840 Abs. 2 S. 2 ZPO), and nobody claims what nobody
      noticed. The follow-up therefore names that liability in its text rather than saying "Frist".
      A payment from him is a payment on the same claim and must not become a second kind of
      booking: `bookThirdPartyPayment` hands it to the ledger's own `bookPaymentAutomatically`, so
      it is allocated by the account's mode - in the legal one by §§ 366, 367 BGB - and only the
      description records where the money came from, which on an attachment is the news.
      The vocabulary `drittschuldner.*` in `EnforcementFormDataSource` fills the block from the
      first of them, with `drittschuldner.weitere` naming the rest, so that nothing goes out that
      claims there is only one. What the official forms make of a second and third one was a
      question for the profiles of Anlagen 2-5, which waited for the 2026 forms (5.5a).
      *Beantwortet am 02.10.2026 mit den Profilen:* Anlage 5 fuehrt die weiteren Drittschuldner in
      Modulen, deren Zuordnung zur Forderungsart von Hand zu treffen ist. Gesetzt wird deshalb der
      erste samt dem Haken "weitere Drittschuldner"; die Module bleiben dem Einreichenden.
      *Erweitert am 09.12.2026:* Anlage 5 hat drei vollstaendige Drittschuldner-Bloecke (Seite 4,
      Felder 366.../948... fuer den ersten, 450.../1151... und 454.../1165... fuer die weiteren).
      Gesetzt werden jetzt alle drei mit Anrede, Name und Anschrift (`drittschuldner2.*`,
      `drittschuldner3.*`); "Modulbuchstaben" und die Ziffern bleiben leer, die Forderungsart steht
      nur beim ersten. Gibt es mehr als einen Drittschuldner, erzeugt `generateForms` neben dem
      Formular das Dokument "... - weitere Drittschuldner.pdf" (`ThirdPartyDebtorListPdfWriter`):
      alle ab dem zweiten mit Anschrift, gepfaendeter Forderung, Angaben dazu und dem Vermerk, ob
      das Formular einen Block fuer ihn hat ("kein Platz im Formular - als Anlage beifuegen" ab dem
      vierten). Die Liste wird vor dem ersten Formular geschrieben, damit ein Fehler kein halbes
      Paket in der Akte hinterlaesst. Die Reihenfolge ist die der Liste im Client (alphabetisch nach
      Bezeichnung, `findByMeasure`). Bestehende Installationen bekommen die neuen Zeilen der
      Feldzuordnung nur ueber "Zuordnung übernehmen" in der Formularverwaltung - der Import ergaenzt
      eine vorhandene Zuordnung bewusst nicht.
      The client keeps them in a window of their own (`ThirdPartyDebtorDialog`), reached from the
      enforcement tab: several of them belong to one order, each carries his own period, and the
      overdue ones say so beside the date. The contact is picked from the parties of the case where
      he is one - the debtor's bank rarely is - and taken over only into empty fields: what stands
      in the order is written and a later corrected contact must not rewrite it.
      *A defect the deployment found.* The new entity was not listed in either `persistence.xml`,
      and both units close themselves with `exclude-unlisted-classes`: the class existed, its facade
      compiled, its tests passed, and the server refused to start with "references an unknown
      entity" as soon as `ClaimLedgerEntry.thirdPartyDebtor` was resolved. Nothing before deployment
      said so, and the same list has to be kept in two files. `PersistenceUnitClassesTest` now
      compares both units against the entity sources in both directions - a missing class and one
      that is listed but gone - and was checked by planting each of them.
      *And the same lesson as the cost dialog, in its second form.* The window opened too narrow for
      its own contents, because `pack()` ran inside `initComponents` - at that moment the table had
      no columns, the combo boxes no entries and the hint no text, so it was measured against
      nothing. It is packed at the end of `setMeasure` now and keeps that as its minimum, which also
      leaves the width to the user's font rather than to a number in the layout: measured with
      FlatLaf it comes out at 922x582 where the layout alone promised 680.
      *Five findings from the manual round, three of them real defects.* The list of measures showed
      nothing about which of them names a third-party debtor, so one had to open each row to find
      out - it has a column now, filled from one query per ledger rather than one per row. The
      declaration the user typed was stored and never shown again, which makes the question pointless
      - the dialog has a field for it. And the follow-up closed by a declaration reached the case
      only after a reload: `recordDeclaration` cleared the `review_id` after closing the entry, so
      nothing could find it to announce it. The link is kept now; it also records which entry watched
      the period.
      *Still open:* a service-level test of the follow-up behaviour, which today rests on
      `ThirdPartyDeclarationDeadline` (7 tests) alone.
- [x] 4.6 Enforcement cost proposal and booking (§ 788 ZPO, Nr. 3309/3310 VV RVG, GvKostG, court
      fees), joint or single debtor, advanced-by-firm handling. **Proposal, booking, the dialog and
      section IV of Anlage 6 are built. The bailiff's costs stay a manual entry by decision (see
      0.3).**
      Built on what the dunning procedure already had: the value tables of `V3_6_0_21` and the fee
      items of `V3_6_0_22`. `V3_6_0_46` adds the three that enforcement needs - Nr. 3309 VV RVG
      (0.3 per measure), Nr. 3310 (0.3 where a hearing takes place) and Nr. 2111 KV GKG, a fixed 20
      euro without any relation to the value. The flat rate of Nr. 7002 and the VAT of Nr. 7008 were
      there already and are not kept twice.
      Three things are rules rather than figures and therefore live in `EnforcementCostCalculator`
      instead of a table: the flat rate is taken from the lawyer's fees alone, because a court fee
      is not a fee of his and he has no expenses on it; VAT is left out where the creditor deducts
      it, because he has then not borne it and cannot claim it from the debtor; and the bailiff's
      own costs get a position **without an amount**. They follow from the acts he performs and
      from how far he travels, not from the value, and their table is not kept yet - proposing a
      figure would mean inventing one. The position stands there so that nobody forgets to enter
      what he actually charged, and it is not booked until somebody does.
      The costs go into the ledger, not onto an invoice: § 788 Abs. 1 ZPO has them collected with
      the claim. They can be owed by one debtor alone, and where the firm advanced them, a matching
      expenditure is written to the case account - the money left the firm long before the debtor
      pays.
      *Und vier weitere aus der nächsten Runde.* Der Kopf des Kostendialogs schnitt seinen Text
      immer noch ab: ein HTML-Label bemisst sich an seinem Inhalt und einer Schriftgröße, die es
      nicht kennt. Jetzt ist es eine Textfläche im Rollbereich - was nicht hineinpasst, lässt sich
      wenigstens rollen.
      Die Kommentare der gebuchten Kosten mischten Dezimaltrenner: "Satz 19.00, Wert 281.60" neben
      deutschen Beträgen im selben Satz, weil ein BigDecimal an einen String gehängt wird, wie er
      gespeichert ist. `GermanNumbers` schreibt und liest jetzt beides an einer Stelle - beides,
      weil die Forderungsaufstellung den Wert aus genau diesem Kommentar zurückliest und ein
      Schreiber, der sein Format ändert, einen Leser mit dem alten still brechen würde. Alte
      Kommentare mit Punkt bleiben lesbar; ein Test hält beide Schreibweisen fest.
      Das Löschen einer Forderungsposition scheiterte mit einer NullPointerException. Zwei Fehler
      auf einmal: die Tabelle entfernte bei mehreren markierten Zeilen zweimal dieselbe - sie nahm
      `getSelectedRow()` statt der Zeile, die gerade an der Reihe war -, ließ die andere stehen,
      obwohl der Server sie gelöscht hatte, und der nächste Versuch traf eine Position, die es
      nicht mehr gab. Dort stand kein Satz, sondern eine `NullPointerException`: `find()` lieferte
      null, und der Code las darauf weiter. Beides behoben, und die Meldung sagt jetzt, was zu tun
      ist.

      *Vier Befunde aus dem Handtest.* Der Kostendialog zeigte seinen Kopftext auf 32 Pixeln, von
      denen man die Überschrift sah und den Satz nicht - jetzt 72. Nach dem Buchen blieb der Reiter
      *Buchungen* stehen, als wäre nichts geschehen: gebucht wird im Forderungskonto, und der
      Dialog davor erfuhr nichts davon; `ClaimLedgerDialog.reload()` ist der Anstoß, und der
      Kostendialog gibt ihn, wenn er gebucht hat. Eine Buchung, die nur ein Schuldner trägt, sah in
      der Tabelle aus wie jede andere - die Buchungen haben jetzt eine Spalte *Schuldner*, die
      sonst "alle" sagt. Und Abschnitt IV blieb leer, weil die Zuordnung der Anlage 6 in der
      Datenbank noch die alte war: der Import ergänzt nur eine fehlende und rührt eine vorhandene
      nicht an, was richtig ist, aber keinen Weg ließ, eine korrigierte zu übernehmen, außer die
      Vorlage zu löschen - mitsamt Datei, Fassung und Gültigkeiten. `replaceFormMapping` und der
      Knopf *Zuordnung übernehmen* sind dieser Weg, mit Rückfrage, weil eine angepasste Zuordnung
      Arbeit ist, die niemand ungefragt wegwirft. Das ist zugleich das erste der beiden Werkzeuge
      aus 5.5a.

      *The cost button broke the ledger dialog once.* It was added to the horizontal group of the
      layout and not to the vertical one, and GroupLayout answers that by refusing to measure the
      window at all - "is not attached to a vertical group", thrown when the dialog opens, taking
      the whole ledger with it. It compiles, and nothing says a word until somebody clicks.
      Editing generated layout code means editing two groups, and the second is easy to miss.
      `GroupLayoutCompletenessTest` reads every layout of the client - 634 of them - and insists
      that each component stands in both groups of its own layout, each layout compared by the
      variable it was made on, because a form nests them. All 634 pass; a mutation that removes the
      button from the vertical group again names the file, the layout and the component.

      Section IV of Anlage 6 is filled from them now, and one rule decides what it shows: **what
      has been booked wins over what would be proposed.** A proposal is a computation, a booking is
      a decision - the firm may have struck the VAT or entered the bailiff's invoice - and a form
      showing the computation while the ledger held something else would make two documents of one
      case disagree, with the debtor the one to notice. `EnforcementCostView` holds that rule and
      the two shapes it fills: the measure's own block, and a second one for a hearing fee, because
      a fee is not an outlay and writing it among them would say something else. The court fee is
      left out of the lawyer's sub-total; it stands elsewhere on the form, and counting it there
      would make the lawyer's costs an amount that is not lawyer's costs.
      The line "Bisherige Vollstreckungskosten gemäß Aufstellung in weiterer Anlage" stays empty on
      purpose: it points at an annex we do not attach. Earlier enforcement costs stand in the free
      line of the same section instead - once, not twice.
      *Closed on 26.12.2026: VAT rate and input-tax deduction.* No setting of its own for either.
      The rate is the standard rate of § 12 Abs. 1 UStG, 19 %, which changes only by statute. The
      deduction is taken from the address book, as the dunning procedure already does for its
      declaration in the EDA export: a creditor marked "vorsteuerabzugsberechtigt" deducts, and the
      VAT is not claimed from the debtor. The rule is `ClaimLedgerParty.creditorDeductsInputTax`,
      used by the cost dialog and by the filling of section IV alike, so that the form never shows
      a tax the dialog does not propose. Until now both took "not deductible" for every creditor,
      which claimed VAT from the debtor for a business creditor as well.
      Because the flag is not always maintained, the result is only a default: with deduction, the
      VAT line is no longer left out but proposed deselected, so a wrong default is corrected with
      one click and without computing the tax by hand. The notes of the dialog say which way the
      default went and why.
- [ ] 4.6a **Offene Frage: der Gegenstandswert der Vollstreckungsgebühr.** Zurzeit ist es die offene
      Forderung des Kontos - Hauptforderung, Kosten **und** aufgelaufene Zinsen. § 25 Abs. 1 Nr. 1
      RVG meint den Betrag der zu vollstreckenden Forderung, und § 4 Abs. 1 ZPO lässt Zinsen als
      Nebenforderung bei der Wertberechnung grundsätzlich außer Betracht; danach wäre nur der
      Hauptforderungsteil anzusetzen, und die Gebühr fiele niedriger aus.
      Die Frage ist gestellt und bewusst offen: sie entscheidet über eine Gebühr, die dem Schuldner
      in Rechnung geht, und die Antwort gehört der Kanzlei. Bis dahin rechnet der Vorschlag mit der
      offenen Forderung; der Betrag steht im Kostendialog oben und ist dort jederzeit änderbar.
- [x] 4.7 Measure follow-ups incl. outcome-driven closing and § 802d ZPO re-attempt scheduling.
      Enforcement is the one part of civil procedure in which nothing drives the matter but the
      firm. No authority owes an answer by a given day, and the silence after a measure looks
      exactly like a finished matter - which is how titles are lost: not to limitation (a title runs
      thirty years, § 197 Abs. 1 Nr. 3 BGB) but to being forgotten.
      `enforcement_measure_deadlines` (`V3_6_0_48`) is built like `dunning_case_deadlines` and for
      the same reason: a measure carries several deadlines at once, and a corrected date has to find
      its calendar entry again instead of adding a second one - hence the unique index over measure
      and type. `EnforcementDeadlineService` mirrors `DunningDeadlineService` down to the rule that
      an entry the user has already marked as done is reported rather than moved.
      Two kinds of date, and they rest on different things. The first is the firm's own: after the
      measure type's `follow_up_days` somebody asks what became of it. That column has been seeded
      since 4.1 (14 for a warning, 42 for a bailiff, 30 for an attachment order, 21 for an enquiry)
      and was read by nothing at all until now. Counting runs **from the dispatch date**, not from
      the ordered date: an order that lay on a desk for a week has been with nobody, and asking
      after it would be asking too early.
      The second is the law's, and it is the point of the whole task. § 802d Abs. 1 ZPO bars a
      further asset disclosure for two years; that day is not a warning but an opportunity, because
      by then there may be a new employer, a new account, an inheritance. It lies beyond any
      follow-up a human being sets by hand, and it is created **automatically** when the outcome of
      an asset-disclosure measure is recorded. Which type that is hangs on a new flag
      `asset_disclosure` and not on the name: a firm may rename its types, and a deadline two years
      out must not vanish because somebody changed a word.
      Recording the outcome closes the report deadline and its follow-up, with the outcome as the
      reason. Nobody should have to close a follow-up in addition to recording what happened - a
      deadline list with leftovers is overlooked within weeks, and it is then worth nothing at all.
      Closing keeps the row and the reason: two years on, the reason is the only thing that explains
      why a date that was being watched no longer is.
      Synchronisation never fails the operation that triggered it. A user without a calendar that
      takes follow-ups must still be able to record an enforcement step; what could not be done is
      reported by `synchronizeDeadlines`, which the new tab offers as "Fristen neu berechnen".
      The client gets the `Fristen & Dokumente` tab of design.md: the deadlines of all measures with
      their state (offen, überfällig, erledigt with its reason) and the documents the measures
      produced. For the documents `enforcement_measure_documents` records which paper came out of
      which measure - the document itself stays a document of the case, but a case holds hundreds of
      them and none says whether it is the application or the draft order, nor which of two bailiff
      orders a year apart produced it.
      Twelve tests, four mutations killed: counting from the ordered date instead of the dispatch
      date, one year instead of two, a withdrawn disclosure blocking anyway, and dropping the shift
      off Saturdays and Sundays.
      *A defect the first use found, and the worst kind.* Not one row appeared in the new tab, and
      no amount of clicking could have produced one: the report deadline counts from the dispatch
      date, and **no screen in the client could enter a dispatch date at all**. The column has
      existed since 4.1, `updateMeasure` copied it, and nothing ever filled it - four measures in
      the test database, all with `dispatched_date` NULL. I chose the date the deadline hangs on
      without checking that anybody can record it. `EnforcementMeasureDialog` now has the field, and
      beside it a line that says what it brings about - "ohne Absendedatum keine Wiedervorlage zum
      Sachstand" - because whoever leaves it empty has not decided against a follow-up, he has not
      been told that he was deciding.
      *The follow-ups now reach the open case.* They are created on the server, so the client never
      saw them come into being and the case's `Kalender` tab showed them only after it had been
      closed and opened again - which looks exactly like nothing having happened. The machinery
      existed: `EventBroker` with `ReviewAddedEvent`/`ReviewUpdatedEvent`, and `ArchiveFilePanel`
      already subscribed to the first of them. Two things were missing. `ArchiveFilePanel` did not
      subscribe to `TYPE_REVIEWUPDATED` at all, so a follow-up that was closed or moved never
      reached the case - a gap that hit `ArchivalDialog`, `EditOrDuplicateEventDialog` and
      `CalendarPanel` just as much, and that is fixed for all of them: both events now run into one
      insert-or-update by review id. And the enforcement had nothing to announce, because the
      created entries never came back from the server; `getFollowUps(ledgerId)` returns them, and
      `EnforcementFollowUpEvents` announces them after every operation that can touch one. Always as
      a change, never as an addition: whether a follow-up is new or merely moved is something the
      server knows and the caller does not, and announcing an addition twice would put the same date
      in the case twice. Where an operation removes follow-ups, they are read **before** it and
      announced afterwards, since afterwards there is no way to learn which they were.
      *Two findings from the manual round.* The hint beside the dispatch date never appeared: it
      asked the combo box for an `EnforcementMeasureOption`, and the box holds an `OptionItem`
      wrapper, so the check was never true and the label stayed empty. And the documents only showed
      after pressing "Neu laden", because generating forms refreshed the measures but not the tab
      that lists what came out of them.
      *Open:* the deadlines are not in `EnforcementEndpointV8` yet, and there is still no master
      data screen for measure types - `follow_up_days` and the new flag are editable only by SQL,
      which matters more now that they do something.
- [x] 4.8 `EnforcementServiceRemote` (English JavaDoc) and `EnforcementEndpointV8`. The measures of a
      ledger, what may be taken and what stands in the way of the rest, the itemisation the forms
      ask for, and the generation of those forms into the case — **which closes the open half of
      4.3**.
      *The availability check is asked twice, on purpose.* `getMeasureOptions` answers the dialog and
      `addMeasure` asks the same question again before it stores anything. What was greyed out with
      a reason must not come into being through another route; a client is not a place to enforce
      § 750 Abs. 1 ZPO.
      *Which debtors a measure runs against comes from the measure, not from the ledger.* Enforcement
      may be pursued against one joint debtor and not the other, and the bailiff order names whom it
      is directed against. Only where a measure names none are the ledger's debtors used.
      *The values are built once per measure, not once per form.* The three forms of an attachment
      order state the same facts; building them twice would be an invitation for them to differ.
      *Nothing incomplete is stored.* A form whose profile leaves a mandatory field empty is refused
      rather than produced — a form that is first noticed at the bailiff's costs weeks and the fee of
      the attempt. The version used is recorded on the measure, so a filing stays reproducible after
      the form is replaced.
      The refusal says what is missing in the words of the application, not in those of the PDF. The
      filler can only report "Textfeld 4" - the name the form carries internally, chosen by whoever
      drew it - and there is nothing of that name in the user interface. The profile knows two more
      things about every field, and both belong in the message: what the form calls it ("Postleitzahl
      und Ort") and which entry fills it ("Empfänger der Maßnahme, weitere Zeilen der Anschrift").
      `EnforcementFormFieldOrigin` holds the second as a table rather than a derivation, because the
      answer is a sentence for a person; `ZvfvMappingProfileTest` insists that every mandatory field
      of every shipped profile can say both, so a new profile cannot quietly reintroduce
      "Textfeld 4".
      *Removing a measure leaves its documents in the case.* They went to a bailiff or a court, and
      deleting the record does not undo that.
      `EnforcementFormPreparation` holds the two decisions that would otherwise be unreachable inside
      a session bean: what goes into a field — a fixed value beats a source key, and a key nobody
      answers **clears** the field rather than leaving whatever the template held — and what the
      document is called. The day leads so a case sorts into the order things happened, and the role
      is named for everything but the application itself, because three documents of one measure on
      one day are otherwise indistinguishable and the draft would go out as the application.
      Eleven tests, four mutations killed. `EnforcementEndpointV8` exposes six paths and reaches the
      generated swagger.
      *A verification failure worth recording.* The endpoint was reported as building when it did
      not: it called `RestErrorResponses.serverError(String)` and `badRequest(String)`, neither of
      which exists — the helper takes a `Throwable` and has no bad-request method at all. It reached
      the user as a compilation error.
      The cause was the check, not the code. Builds were being verified by piping Maven through
      `grep ERROR` and treating **no matching lines** as success. An empty grep says nothing about
      whether the build ran, let alone whether it passed. Verification now asserts `BUILD SUCCESS`
      instead of the absence of a pattern.
      For the 400 there is now a local `badRequest` helper: throwing merely to be able to report a
      caller's mistake would turn it into a server error, which is the distinction the status code
      exists for.
- [x] 4.9 Desktop UI: the `Zwangsvollstreckung` tab of the ledger, with the measures and the
      generation of their forms. **The third-party debtors of a measure arrived with 4.5 and open
      in a window of their own, and the `Fristen & Dokumente` tab arrived with 4.7.**
      `ClaimLedgerEnforcementPanel` lists the measures with their outcome and the form version used;
      `EnforcementMeasureDialog` starts one, and now also changes one. A measure could only be begun
      and removed before, and the addressee the official form insists on is exactly what nobody has
      at hand while deciding to enforce: the way back was to remove the measure and begin again,
      taking its outcome with it. Editing takes over the title, the kind, the addressee, the dates
      and the notes, and leaves the rest alone. `updateMeasure` copies those fields onto the stored
      measure instead of merging the detached one - a merge writes everything hanging off it,
      including the many-to-many list of debtors that a client never loaded, and would clear the
      join table without anyone asking. That path had no caller until now. The dialog shows the kinds that **cannot** be taken as
      well, greyed out with their reason — leaving them out would let a user wonder why the bailiff
      order is missing, while "the title has not been served yet" says what to fetch. Changing the
      title re-asks the server, because what is possible depends on the title and on nothing the
      client could work out for itself.
      Recording a fruitless attachment says what it opens rather than only what failed: it is the
      precondition for the asset disclosure of § 802c ZPO and, after that, for the register of
      debtors. A fruitless attempt is the beginning of the next step, not a dead end.
      Generating asks whether to flatten — ready to send, or still fillable for what the ledger does
      not hold — and publishes a `DocumentAddedEvent` per document so the Dokumente tab shows them
      without the case being reopened.
      Removing a measure warns that its documents stay: they went to a court or a bailiff, and
      deleting the record does not undo that.
      *Caught while writing it:* the new-measure handler both `invokeLater`-ed and directly called
      `setVisible`, which would have opened the dialog twice.
      *Found by a user trying to press the button:* "Formulare erzeugen" stayed grey for every
      measure. It is gated on whether the kind of measure has an official form at all — and that
      collection is lazy, so it crossed the remote boundary empty and every kind looked like a kind
      without forms. The same gap that `ClaimLedgerParty.representatives` was given a loader for; the
      measure types had not been. The service now fills them in before returning, which is safe
      because the association is the inverse side without cascade or orphan removal — the reasoning
      the court scopes already rest on.
      And the grey button now says why it is grey, in the hint below: for a Vollstreckungsandrohung
      or an inquiry the ZVFV prescribes no form, and a button that refuses without a reason is the
      same puzzle as an empty list.
- [x] 4.11 Process timeline in the head of the ledger (Mahnung - Mahnverfahren - Zwangsvollstreckung
      as one strip). Asked for because the question somebody has when opening a ledger is not what it
      contains but how far it has come, and answering it meant opening four tabs.
      Six stations, and the cut is not arbitrary - each marks a change in the legal position rather
      than another letter: **Offen** (recorded), **Gemahnt** (default, so interest and costs are
      recoverable), **Mahnbescheid** (at the court, limitation suspended, § 204 Abs. 1 Nr. 3 BGB),
      **Tituliert** (thirty years, § 197 Abs. 1 Nr. 3 BGB - the most valuable step of all),
      **Vollstreckung**, **Erledigt**.
      Nothing in it is a state somebody sets. `ClaimProcessStatusAssembler` derives every station
      from an event that left a trace of its own - a dunning letter that went out, an application
      the court has, a title, a measure - because a status field kept by hand says what somebody
      last remembered to say, which is exactly what nobody can rely on when opening a file they have
      not touched in a year. It closes backwards, too: a title proves the matter was dunned even if
      nobody recorded the letter, and a line that shows the fourth station reached and the second
      not would argue with itself.
      *The deviations are the point of it.* A strip of six stations would claim an order the matter
      does not have: an objection has taken it to the litigation court (§ 696 Abs. 1 ZPO - it
      continues only on application), an instalment agreement has stopped it, and § 802d ZPO can
      make it wait two years. Those are painted beside the stations, and the § 802d wait stops being
      a deviation the day it expires - from then on it is an opportunity and says so as the next
      deadline.
      *And a third line, which the stations never answer:* what is due next, out of both procedures,
      overdue first. A matter can stand at "Vollstreckung" for two years with nothing to do, and one
      at "Gemahnt" can be a week from limitation.
      `ClaimProcessTimelinePanel` paints it rather than assembling labels: what it has to show is
      the *relation* between the stations, and six pieces of text do not show a shape. Rendered
      against the dark head to check it - the first grey for what is still ahead was barely
      distinguishable from the background, which would have shown only half the distance.
      Fifteen tests, four mutations killed: a later station no longer implying the earlier ones, the
      first dunning procedure describing the ledger instead of the furthest, an expired § 802d wait
      still counting as a deviation, and closed deadlines being proposed as the next one.
- [x] 4.10 Tests: form field mapping per annex incl. check-box on-states, itemisation vs. statement
      equality, cost bookings, follow-up lifecycle
      *Closed on 26.12.2026.* The tests had grown with the tasks they belong to; this one only
      records where they are. Run on that day: 223 tests in 21 classes, all green.
      - Form field mapping: `ZvfvMappingProfileTest` over every profile of both form versions
        (2024-09-01, 2026-10-01; Anlage 1-8) - field exists, label unchanged, no text key in a check
        box, every form fills without a rejection; `AcroFormFillerTest` for the on-state the form
        names itself; `ZvfvFormFieldIndexTest`, `Anlage1MappingTest`.
      - Itemisation vs. statement: `EnforcementItemisationBuilderTest`
        (`theTotalsAgreeWithTheStatementTheyComeFrom`, payments and reversals not deducted twice,
        rate taken from the statement), `EnforcementItemisationSlotsTest`.
      - Cost bookings: `EnforcementCostCalculatorTest`, `EnforcementCostViewTest` (booked wins over
        proposed, section IV), `ProceduralCostBookingTest` (joint or single debtor, advanced,
        reversible).
      - Follow-up lifecycle: `EnforcementDeadlineCalculatorTest` (report deadline from dispatch,
        ended by an outcome, § 802d ZPO block of two years, weekends and holidays),
        `EnforcementMeasurePlannerTest`, `ThirdPartyDeclarationDeadlineTest`,
        `FollowUpCalendarSelectorTest`.
      Not covered automatically: what `EnforcementService` writes to the database - the booking
      itself and the calendar entries it opens and closes. That needs a container and a database,
      for which the project has no test infrastructure; it was tested by hand and belongs to the
      end-to-end test 5.6.

## 5. Phase 5 — Plans, portfolio, polish

- [x] 5.6 The EDA viewer renders the application as a readable page, modelled on the overview the
      courts' own Online-Mahnantrag prints.
      The viewer showed the file as what it is: records with their fields, which is what one needs
      to check a file against the specification and useless for checking an application against the
      intention behind it. The third tab now arranges the same data as the Online-Mahnantrag does -
      who files, for whom, against whom, what is claimed - and a button files that page in the case.
      `EdaApplicationSummarizer` reads the file, `EdaApplicationPdfWriter` lays it out, and both
      keep to one rule: nothing is computed and nothing is added. Where the web application shows a
      figure the file does not carry - the court fee, which it works out itself - the page leaves it
      out. A rendering that quietly adds something has stopped being a rendering.
      The layout was not guessed either. Beside each of the twelve reference files lies the overview
      the court printed from the same data, and `EdaApplicationSummaryTest` holds one against the
      other: for every label both sides use, the value has to match. That is the only independent
      statement of what these files mean - our reader and our generator were written from the same
      specification by the same hand, so testing one against the other would prove nothing. It found
      four things straight away: the catalogue number belongs on its own line, a company
      representing a party is named after the party's legal form ("Name der GmbH"), the
      representative is one section however many records the file spreads him over, and his office
      comes from a salutation key rather than from a legal form.
      And then it earned its keep on the firm's own data. Read back, the application we generate
      said "Mitteilungsform: PKW": `EdaClaimMapper` wrote the name of the claim position into ASPGR,
      the field for what the claim rests on. The dunning order prints that field - "aus Rechnung
      Nr. 4711 vom 15.09.2025" - so ours would have gone out naming the thing bought instead of the
      ground of the claim. `ClaimReason` now holds the closed list the courts' own wizard offers
      (Schreiben, Rechnung, Mahnung, Kontoauszug, Aufstellung, Vertrag, Stromrechnung, Gasrechnung,
      andere), the claim position records it (`V3_6_0_44`), and the component editor offers it where
      the wizard does. Nothing is invented: the editor shows "- nicht erfasst -" until somebody
      says, the validator points out a position that has not, and only the generator falls back -
      to "Rechnung" where an invoice number exists and "Schreiben" where none does, because the
      field cannot go out empty and what stood there was worse.
      Five assertions had held the old behaviour in place, one of them word for word ("die
      Anspruchsbegründung bleibt, wo sie ist"). They described what the code did, not what the
      courts print.
      Its number followed, for a reason the same reading exposed: it was a column in the dunning
      dialog and was stored nowhere. Every generation asked for it again, and the position never
      knew which invoice it rested on, although a reminder, a claim statement and every further
      application name the same one. It is recorded at the position now (`V3_6_0_45`), the dunning
      dialog is prefilled from it and still has the last word for that one filing - a correction
      there does not reach back into the master data. The additional entry of catalogue numbers 36,
      42 and 61 keeps taking the column, so the editor hides the field where it would be thrown
      away, and the check that refuses both now measures the number that would actually go out.
      Neither field stuck, and the reason was older and larger than the two of them:
      `updateClaimComponent` copied four fields onto the stored position while the position carried
      seventeen. The catalogue number, the further entries the catalogue demands, the start of
      interest and the recurrence had never been saved when a position was edited - the dialog
      closed, the position reopened, and the old values were back, with nothing said. Copying field
      by field is right, because merging a detached entity writes what nobody loaded; the price is a
      list, and a list falls behind in silence. `ClaimComponentUpdateTest` now reads the persistent
      fields out of the entity and the copied ones out of the service and insists they agree, with
      the three deliberate exceptions named and checked for existence, so the list cannot rot again.

- [x] 5.1 Installment plan computation (from amount / from count) incl. continuing interest, plan
      document, due-date follow-ups and missed-installment detection
      *Moved out of this change on 23.12.2026* to issue #3887 (milestone 3.6), together with 5.2:
      plan and agreement belong together and are not needed to complete this change. Not to be
      confused with #2163 (also 3.6), a wizard that creates recurring claims such as rents on
      the creditor's side.
- [x] 5.2 Payment agreement (§ 802b ZPO) with stay of measures and breach handling
      *Moved out of this change on 23.12.2026* to issue #3887, see 5.1.
- [x] 5.3 Cross-case frame next to `editors/finance/ManagePaymentsFrame` (+ `.form`) holding the
      balance list, the dunning worklist and the enforcement/title portfolio (limitation, last
      measure, open amount), plus a desktop widget for overdue recovery deadlines. The dunning
      worklist view moved here from 3.10 together with starting a VB application from a row, for
      which the server side of 3.8 is already in place
      *Built on 22.12.2026, without the desktop widget.* The widget was dropped by decision: the
      deadlines are created as follow-ups of the case and already appear in the existing desktop
      view of due follow-ups.
      - Client: `ClaimsOverviewFrame` (+ `.form`) under *Finanzen → Forderungen und Vollstreckung*,
        with one tab per list: `BalanceListPanel`, `DunningWorklistPanel`,
        `EnforcementMeasureListPanel`, `EnforcementTitleListPanel` (each + `.form`), plus the
        shared `ClaimsOverviewSupport`. Each list loads in the background the first time its tab
        is shown. Every list sorts, exports CSV and opens the case or the ledger, the ledger in
        the ledger's own dialog on the right tab (`ClaimLedgerDialog.showDunningCase`,
        `showEnforcementMeasure`, `showTitle`). *Vollstreckungsbescheid beantragen* runs the
        same action as the button on the Mahnverfahren tab, and *Maßnahme anlegen* opens the
        measure dialog with the title preselected.
      - Server, balance list: the ledgers now come from a targeted query
        (`ClaimLedgerFacade.findForOverview`) that leaves out archived cases unless asked for,
        instead of `findAll()`. There is a new filter and column for the stage of the process
        (`BalanceListFilter.processStage`, `ClaimLedgerSummary.processStage`, also in the CSV),
        taken from the same assembler as the ledger card. It is determined as of today, whatever
        the key date.
      - Server, dunning worklist: `DunningWorklistFilter.responsibleUser` was carried but never
        applied; it now matches the lawyer of the case.
      - Server, enforcement portfolio: new `EnforcementService.getMeasureList` / `getTitleList`
        and their CSV exports (remote interface with JavaDoc), filtering and CSV in
        `EnforcementPortfolioSelector` (tested in `EnforcementPortfolioSelectorTest`).
      - Limitation: the "open amount" of a measure or title row is the open total of its ledger as
        of today. A title covering only part of the positions may stand for less; the exact
        amount per title remains the itemisation of the measure (annexes 6–8).
      - The court filter of the worklist matches part of the court name in the client, rather
        than the `courtXJustizId` the server filter offers.
      - Runtime (22.12.2026): the first version took minutes for 277 ledgers, with the load in
        WildFly. Every row ran the full ledger-card calculation: interest computed twice per
        component, the bookings of a component read again and the base rate queried once for
        every interest period, plus component and debtor balances and continuing interest the
        list does not show. In total tens of thousands of queries in one transaction, and before
        each of them Hibernate dirty-checked every entity read so far. Now the lists (balance
        list, measure and title portfolio) sum up through `ClaimLedgerService.sumUp`, the same
        code the ledger card's totals start with, using `ClaimInterestCalculator.forReadOnlyBatch`,
        which reads the base rates once and the bookings of each component once. The lists run
        with `FlushModeType.COMMIT`. `ClaimInterestCalculatorTest` checks that both calculators
        give the same periods and count the queries. The process stage per row
        (`assembleProcessStatus`) is still computed in full.
- [x] 5.3a Decide how a sub-ledger is assigned, and act on it. `ClaimLedger.parentLedger`
      (`parent_ledger_id`) exists from 1.2 and carries a real purpose: a claim that is titled,
      calculated or enforced separately while belonging to the same matter — the titled principal
      running on while subsequently assessed costs form their own ledger with their own interest, or
      several debtors kept apart but reported together. The claim statement uses it: "Unterkonten
      einbeziehen" assembles a full statement per sub-ledger, recursively, keeping each ledger's
      positions, interest and payments apart rather than merging them. `updateClaimLedger` carries
      the field through.
      *What is missing:* no dialog in the client ever sets it. The relation can only be established
      directly in the database, so in practice a ledger has no sub-ledgers and the checkbox in the
      statement dialog changes nothing. It promises something the user interface cannot deliver.
      *Proposed:* add a field "übergeordnetes Konto" to the ledger master data offering the other
      ledgers of the same case, guarded against selecting itself and against cycles. The server side
      is complete; only the field is missing, and hiding the checkbox instead would leave working
      logic unreachable. Decide and then either build the field or take the checkbox out — an option
      without effect is worse than an absent one. The documentation in `doc/` says today that a
      ledger *can* be assigned to another without noting that this is not possible through the user
      interface; it is to be corrected either way.
      *Decided and built: the field.* "Unterkonto von:" in `ClaimLedgerPartiesPanel` (+ `.form`)
      offers the other ledgers of the case, leaving out the ledger itself and its own sub-ledgers
      at any depth; `resolveParentLedger` checks the same server-side (same case, no cycle), since
      the client's list is a convenience and not a guarantee. With that, the sentence in `doc/` is
      true as it stands (442630fc9, #3789).
      *Afterwards:* the statement found the sub-ledgers by loading every ledger of the installation
      and filtering in memory, once per level. It now asks for them directly
      (`ClaimLedger.findByParentLedgerId`, ordered by name so the pages of the statement come in a
      stable order); `parent_ledger_id` is indexed through its foreign key.
- [x] 5.3b Legal representatives: a chain, not a single person, and their function from the court's
      own directory. `ClaimLedgerParty.legalRepresentative` held **one** `AddressBean`, and
      `EdaPartyMapper.mapLegalRepresentative` wrote at most one pair of records from it. The format
      allows six: *"Zu jedem Antragsteller können maximal 6 gesetzliche Vertreter (ASGV_01/ASGV_02)
      eingetragen werden! Gesetzliche Vertreter werden immer dem unmittelbar vorausgegangenen
      Antragsteller zugeordnet!"*
      That is not an exotic case. A GmbH & Co. KG — one of the commonest German legal forms — is
      represented by its personally liable partner (§ 161 Abs. 2 i. V. m. § 125 HGB), which is the
      Komplementär-GmbH, and that GmbH acts through its Geschäftsführer. Two levels, and the
      Online-Mahnantrag asks for both. With one slot we could enter the GmbH or the Geschäftsführer,
      not the chain, and whichever was entered was wrong on its own.
      **Built.** `ClaimLedgerPartyRepresentative` (table `claimledger_party_representatives`,
      migration V3_6_0_36) holds one step of the chain: the party, the contact, the position and the
      function. `ClaimLedgerParty.representatives` replaces the single field — lazy, uncascaded,
      owned by `ClaimLedgerService`, which loads it for remote clients and rewrites it on save, the
      way `CourtService` handles court scopes. The migration copies existing single representatives
      in as the first step and drops the old column. `EdaPartyMapper.mapLegalRepresentatives` writes
      the chain in order; the party dialog edits it as a table with a chain preview ("X, vertreten
      durch Geschäftsführer Y").
      How an entry is written follows the courts' own files rather than our guess: a **company** as
      representative goes into the Stellung field by its name with the name field left empty, a
      **person** into both. The address record follows only where an address is recorded — the
      reference files omit it for a representative given by name alone. Both rules were read off
      `03-ag-gmbh-co-kg.eda` and `03b-ag-ag-co-kg.eda` and are now held by conformance tests.
      **Second half, also built.** The two directories are transcribed verbatim into
      `legal-representatives.txt` beside the other reference data (632 legal forms, 1130 functions,
      retrieved 2026-09-21) and read through `LegalRepresentativeDirectory` /
      `BundledLegalRepresentativeDirectory`, reachable as
      `ReferenceData.getLegalRepresentativeDirectory()`. The party dialog offers the admitted
      designations per chain step, and `DunningApplicationValidator` warns where one is outside the
      list. Which list applies depends on whom the step acts for: the first entry is measured against
      the party's legal form, every later one against its predecessor's.
      Deliberately a **warning, not a block**: the function list is Stand 06.10.2015 and the legal
      form it is keyed by is free text on the contact, so an unknown legal form yields no list and
      nothing can be said. Refusing an application over a gap in our reference data would be worse
      than the monition it is meant to prevent. The chain being longer than six *is* an error — the
      seventh entry would simply not be written.
      Three things the transcription turned up, recorded in the resource header so nobody reads them
      as our damage:
      - The list contains **no bare `GMBH`**. It has `GESELLSCHAFT MIT BESCHRÄNKTER HAFTU` and
        `GESELLSCHAFT MIT BESCHR. HAFTUNG` (key 10) and every combination like `GMBH & CO KG`, but
        not the abbreviation every contact record in practice carries. Resolved in 5.3e by an alias
        table of our own; the published data stays untouched.
      - `TREUHÄNDER ? 313 INSO` and `TREUHÄNDER GEM. ? 313 INSO` carry a literal question mark in the
        courts' PDF (0x3F in the text stream, where the neighbouring entries have 0xA7). Presumably
        old charset damage on their side. The list says which spellings are admitted, so ours says
        what theirs says.
      - Keys 52, 57 and 90 appear among the legal forms but have no function group, and that is
        correct: key 90 are the Parteien kraft Amtes — an Insolvenzverwalter *is* the representation
        and has none — and key 57 names the WEG's administrator in the legal form itself, so who acts
        for it follows from the next link of the chain. A test asserts it is exactly these three, so
        a botched re-import cannot pass as a property of the source.
- [x] 5.3d Migration V3_6_0_36 failed on deployment, and a test now stands where it failed.
      *Two defects in one script.* The table was written `CHARSET=utf8mb4` while the tables it points
      at are utf8, so MySQL refused both foreign keys with errno 150, "Foreign key constraint is
      incorrectly formed" — a message that names everything except the cause. And the copy of the
      existing single representatives built its key as `concat('rep-', p.id)`, which can exceed the
      50 characters of the column; the row id is now the party id itself, which is unique and cannot
      overrun.
      `MigrationConventionsTest` reads every migration, works out the character set of every table
      it creates and every foreign key it declares, and fails where one crosses a character set
      boundary. Deliberately not "every table must be utf8": several tables of this schema are
      utf8mb4 and are fine, because nothing points from them into the older part. utf8 and utf8mb3
      are treated as one, which they are. Planting the original defect again makes the test fail with
      the table names in the message.
      *To redeploy:* the failed attempt left a row in `flyway_schema_history`, and Flyway refuses to
      continue past it. It has to go before the next start:
      `delete from flyway_schema_history where version = '3.6.0.36' and success = 0;`
      The script itself is re-runnable — the CREATE TABLE never took effect, so nothing was left
      half-done.
- [x] 5.3e The function dropdown was empty, because our master data and the courts' list do not
      speak the same language. j-lawyer seeds nine legal forms — `AG, Einzelunternehmen, e.K, GbR,
      OHG, KG, GmbH, UG, eG` — and the courts' list spells every form out and carries no
      abbreviations at all: `AKTIENGESELLSCHAFT`, `GESELLSCHAFT MIT BESCHR. HAFTUNG`,
      `KOMMANDITGESELLSCHAFT`. Seven of the nine found nothing, so the field stayed empty for nearly
      every company a firm records, and the check that was supposed to prevent a monition never ran.
      Two things were missing, and they are of different kinds.
      *Punctuation is not part of the identity of a legal form.* `GmbH & Co. KG` — the case that
      started this whole task — did not reach the published `GMBH & CO KG` for want of a full stop,
      and `e.K` did not reach `EK`. Stops are now dropped before matching, not turned into a space,
      because the list writes both `E.KFM.` and `EK`.
      *Abbreviations need a table, and it is ours, not theirs.* It claims nothing about the practice
      of the courts — only that a GmbH is a Gesellschaft mit beschränkter Haftung, which is a fact
      about the legal form. It decides which list of designations is offered and checked against and
      never touches what goes into the application, where the legal form is written as the user
      recorded it.
      Lookup is exact, then relaxed, then resolved, stopping at the first that answers, so a
      published spelling is never overruled by a guess. Where a relaxed spelling would answer with
      two different keys it answers with none — a wrong list is worse than no list, because it warns
      the user off a designation that is in fact correct. The one such case is the courts' own:
      `WEG VERTRETEN DURCH VERWALTER-GMBH` stands in their PDF under both key 10 and key 57, and a
      test holds that it is still the only one.
      Where no list is found the dialog now says so instead of showing an empty field: the
      designation is then free text and is not checked.
      *Also learned:* key 03 (Aktiengesellschaft) admits `GESCHÄFTSFÜHRER`. Surprising, but it is
      what the list says — the test distinguishes AG from GmbH by `AUFSICHTSRAT` instead, which only
      the AG carries.
- [x] 5.3f Closed value sets where the format prescribes one, and the missing UI behind them.
      The question was whether every dropdown should be restricted to the values the EDA format
      admits, accepting that a firm might have to record dunning master data a second time. The
      answer differs per field, and the distinction is what the reference files show:
      *Closed, and nothing is duplicated.* The **function of a legal representative** and the
      **contract type for catalogue 28** exist nowhere else in j-lawyer — there is no second source
      to keep in step, only the choice between picking from the list and typing a word the court
      will monition. Both are now picked. The function field is a closed combo wherever a list
      exists and takes free text only where the legal form is one the directory does not know; a
      value recorded earlier survives even if it is off-list, so opening an old party does not
      silently drop what already went to a court.
      *Not closed: the legal form.* The courts' own Online-Mahnantrag writes values into `ASRF` that
      are not on its own list — `02` and `03` carry a literal `GmbH`, and `GMBH` does not appear in
      the *Liste der Rechtsformen*. Enforcing it would make us stricter than the court and would
      break conformance case 02. The list is the key index, not the admissible content of the field.
      Decided against an override per party; the contact's legal form stays the single source.
      *The UI that was missing.* `catalogueNumber` and `catalogueContractDesignation` were entity
      fields that the EDA mapper read and **nothing ever set** — the same shape of gap as the
      ancillary claim mapper. `ClaimComponentEditorDialog` now offers the catalogue as a closed
      list with "sonstiger Anspruch" as its first entry, and shows exactly the additional field the
      chosen number demands. `ContractTypeCatalogue`, implemented long ago and called from nowhere,
      is finally the source of that list.
      *A validator that was accepting the wrong answer.* It asked whether **any** of the four
      additional fields was filled, so a postcode satisfied catalogue 28, which wants the contract
      type. `CatalogueAddition` resolves a number to the one field that answers it — 19/20/90 the
      property location, 28 the contract type, 36/42/61/70 the reference detail — and the check now
      asks that field. A contract type outside the published list is refused rather than warned
      about: unlike the representative's designation, the monition is documented rather than
      suspected. Two tests hold the resolver against the catalogue in both directions, so a number
      that gains a requirement in a later Stand cannot pass unresolved.
      *Since answered by the courts' own wizard, without a file having to be produced:*
      `catalogueReferenceDetail` now reaches the record. Asked for catalogue 36 and again for 61, the
      Online-Mahnantrag refused the entry anywhere but one place — *"Bitte die Kontonummer im Feld
      Rechnungsnummer eintragen"*, *"Bitte die Art der Wahlleistung im Feld Rechnungsnummer
      eintragen"*. So **36, 42 and 61 all go into `ASPRNR` and displace the invoice number**: one
      column, not two.
      That corrected a guess. The catalogue points 36 at the "3. Spalte" and 61 at the "2. Spalte",
      and reading that prose I had put 61 into `ASPGR` and written a class, `EdaCatalogueDetailColumn`,
      to express the distinction. There is no distinction; whatever those columns count on the paper
      form, the file has one field. The class is gone and the decision lives in `CatalogueAddition`
      where the rest of it already was.
      Catalogue **70** turned out to demand no field at all: asked for a Kindertagesstättenbeitrag
      the wizard wants nothing further, because the *Zeitraum vom – bis* it names is the claim line's
      own from and to. It is a kind of its own, `CLAIM_PERIOD`, rather than `NONE` — the catalogue
      does state a requirement and a reader should find out where it is met, not conclude there is
      none. The validator no longer demands a field for it, which it had been doing.
      One consequence remains: giving both an invoice number and the further entry for 36, 42 or 61
      is refused at export rather than silently resolved. Which of the two is dropped is not ours to
      decide.
- [x] 5.3g The hint under the representative table was mostly invisible, and the dialog did not
      reflow when resized. Both had the same cause: the hints were `JLabel`s carrying HTML at a
      fixed height (60px and 34px) and a fixed width, and every other component in the dialog was
      laid out at `PREFERRED_SIZE`, so growing the window changed nothing and the surplus was
      swallowed by a trailing `addGap(0, 0, Short.MAX_VALUE)`.
      A label given HTML wraps at whatever width it is laid out with but keeps the height it was
      laid out with, so the rest is simply cut off — and the chain preview is as long as the chain
      is. The two hints are now non-editable, word-wrapping `JTextArea`s in borderless, transparent
      scroll panes: they report the height their content needs, they grow with the dialog, and a
      chain longer than the space can be scrolled instead of lost. The text became plain with line
      breaks; the HTML was only ever there for the `<br/>`.
      The dialog itself now resizes: the contact combo, the court's place, the representative table
      and both hints carry a range instead of one fixed size, and a minimum of 560x520 stops it
      being dragged below the point where the table shows no row.
      Measured rather than assumed, with a throwaway program that builds the dialog off-screen:
      packed 725x520 with 74px of hint for the 51px a two-step chain needs; enlarged to 1025x780 it
      gives the hint 204px. A six-step chain with a long designation needs 204px and scrolls at the
      packed size. `setSize(100, 100)` is clamped to the minimum.
      Not covered by a test: it would need a display, and a layout test that fails on a headless
      build would cost more than it catches.
- [x] 5.3h Two buttons saying "Speichern" in one tab, and a court that quietly went missing.
      Reported as a usability problem: after choosing a dunning court the tab says the assignment is
      taken over "mit Speichern", and there are two such buttons in view. Behind the ambiguity sat a
      data loss. The claim ledger dialog's own save stores the ledger and **closes the window**; the
      procedure in the "Mahnverfahren" tab is a separate record with its own button. Choosing a
      court wrote it into memory only, so the natural next click — the big Speichern at the bottom —
      saved the ledger, shut the dialog and dropped the court without a word.
      *The court is now written at once.* Choosing one is an answered question, not a draft, so it
      is stored there and then and the message says it is stored. That removes the sentence that
      caused the confusion instead of rewording it.
      *The buttons say what they save.* The tab's is "Mahnsache speichern" and carries a tooltip
      naming the other one. Same-named buttons doing different things is the defect; a clearer hint
      would only have described it.
      *And nothing leaves silently.* The tab reports unsaved entries, and the dialog asks before it
      closes — on Speichern and on Abbrechen alike — jumping back to the tab if the user wants to
      finish there. Switching to another procedure in the selector asks too, because it overwrites
      the same fields.
      Two things found while doing it. `loadCases()` reset the selector to the first procedure after
      every save, so anyone working on the third had to find it again each time; the shown procedure
      now survives a reload. And a newly created procedure was not the one shown afterwards — it is
      now.
- [x] 5.3c The salutation key for a GmbH & Co. KG / UG & Co. KG — the official sources disagree.
      `EdaPartyMapper.salutationKey` derives the key itself: 1/2/0 from the contact's form of
      address, key 4 when the legal form reads like `GmbH & Co…` or `UG & Co…` (`isGmbHCoKg`),
      otherwise no key and the legal form in its own field. For key 4 the legal form field is left
      empty (commit 112c3ecca, test `aGmbhCoKgIsEnteredWithKeyFourAndAnEmptyLegalForm`). This
      follows the worked examples of the Satzbeschreibung, and the *Liste der Rechtsformen*
      (column `Anrede-MM`) agrees: key 4 for `GMBH & CO KG`.
      The courts' own Online-Mahnantrag does it differently. Reference file `03` for
      `Muster Transport GmbH & Co. KG` has **no key** and the legal form as text
      (`01AG   01 GmbH & Co KG`). So **our output does not match reference file `03`.** It matches
      `03b` (AG & Co. KG: no key, legal form as text). Nobody noticed because
      `EdaConformanceTest.assertSameRecords` compares only the sequence of record ids
      (`areasOf`), not field contents.
      Open: (a) ask the dunning court in the EDA approval procedure, together with 3.12a, which of
      the two it expects for a GmbH & Co. KG, or whether it accepts both, and then align the code;
      (b) *done 22.12.2026:* `EdaConformanceTest.assertConforms` now also compares
      `ASANR`/`ASRF`/`AGANR`/`AGRF` of every party record by value. For file `03` that check sits in
      its own test, `aGmbHCoKgCarriesSalutationKeyAndLegalFormLikeTheCourtsWizard`, which would fail
      and is `@Ignore`d so it does not stop the build. Remove the annotation once (a) is settled. The
      record sequence of `03` is still checked by `aGmbHCoKgIsRepresentedByAChainOfTwo`. Until then the
      code stays as it is. It follows the format description literally, and whether the
      replacement would be safer is unknown. Only applications for or against a GmbH & Co. KG or
      UG & Co. KG are affected.
      *Closed on 26.12.2026, and settled the same day from the Satzbeschreibung itself* (EDA-SB
      Satzart 01, format 4.0.00, C02/C13 and worked example 01): `ASANR` "Außer bei «B» nur
      alternativ zum Feld ASRF", `ASRF` "nur alternativ zu Feld ASANR belegen", and the worked
      example for a GmbH & Co KG has `AGANR` 4 and `AGRF` "Feld bleibt leer". Both forms are
      admissible - exactly one of key and legal form - and ours is the one of the worked example;
      the courts' wizard uses the other. No question to the court is needed; issue #3892 is closed.
      The ignored test became `aGmbHCoKgTakesOneOfTheTwoFormsTheSatzbeschreibungAllows`: it checks
      reference file `03` and our file against the rule (one of the two, never both, key B
      excepted) and ours in addition against the worked example. The code is unchanged.
- [x] 3.21 Conformance against real files of the dunning courts. Twelve applications were produced
      through the Online-Mahnantrag under a real Kennziffer and are kept in
      `src/test/resources/eda/reference` with the instructions that made them
      (`reference/README.md`). They are correct by construction, so whatever our code objects to in
      them is our fault — the sharpest check available short of the court's own test run.
      `EdaReferenceFileTest` reads every one of them, has the verifier pass judgement, and asserts
      that we hold a Satzbeschreibung for every record in them. What that turned up:
      *A real file has no record separators at all.* It is an unbroken stream of 128-byte records.
      That is not one court's habit: the character repertoire of the EDA-Konditionen (4.3.2) begins
      at X'20' and lists only printable characters, so a CR or LF between records is a character the
      format does not admit. We were writing `\r\n` after every record — our files carried
      inadmissible characters, and our own verifier could not see it because it split on exactly
      those characters before checking the repertoire. Worse in the other direction: verifier,
      describer, message reader and `EdaFile.parse` all split on line ends only, so a genuine court
      file would have been read as one 1408-byte record and rejected, and the message import would
      have found nothing in anything the courts sent. `EdaRecords.split` now serves all four: line
      ends where they exist (which keeps the diagnostics of a hand-made file readable), otherwise
      every 128 characters.
      *The record C16 was missing entirely.* Every reference file carries it once per defendant, and
      § 690 Abs. 1 Nr. 5 ZPO requires the application to name the court competent for the contested
      proceedings. Added by `V3_6_0_35` per party, not per procedure, because that is how the format
      holds it — two defendants whose general venue lies apart have different courts, and the
      courts' own file for two joint debtors carries two such records. `LitigationCourtType` names
      the five kinds rather than carrying the raw digit and derives the Amtsgericht/Landgericht
      split from the value in dispute (§ 23 Nr. 1, § 71 Abs. 1 GVG). The validator refuses an
      application whose defendant does not name one.
      *We wrote empty records.* A natural person got an empty second name record, a company likewise
      where its designation fitted the first two fields. No reference file contains a single one.
      An empty record is not free: the trailer counts it.
      *Confirmed correct*, which is the larger half: the offsetting lands exactly in `VV2300MBET` of
      C10 as we write it, likewise `VORSTM`; the ancillary claims hit their own areas (C28 `VPBET`,
      C29 `MAHNK`, C33 `VV2300BET`); catalogued claim, running interest, party records and
      salutation keys agree field for field — including the pair that had caught us out before, a
      GmbH & Co. KG against an AG & Co. KG.
      *Left open:* `ZIRGBET` of C26 carries the amount interest is charged on where it differs from
      the claim ("nur wenn nicht identisch mit vorausgehendem Anspruch"), which we cannot express at
      all — interest on part of a claim. And `TKEZI` of the file header can be alphanumeric, as the
      Online-Mahnantrag's own `SAH00003` shows, while our layout declares it numeric; that matters
      only for reading other people's files
- [x] 3.21a Conformance of what we *produce*, not only of what we read. `EdaReferenceFileTest`
      checks that we can read the courts' files; `EdaConformanceTest` builds the same cases from the
      facts in `reference/README.md` and compares the sequence of record areas against the file the
      court produced. Not byte for byte — the file name, the day of creation, the software that
      wrote it and the Kennziffer in the header differ legitimately. The sequence is where the
      defects were: a record missing, one too many, one in the wrong place. Seven cases are covered:
      01 (natural person, catalogue claim), 02 (applicant GmbH with representative), 03 and 03b (the
      two-step chain against a GmbH & Co. KG and an AG & Co. KG), 04 (two joint debtors, which pins
      the order party → its litigation court → its chain → next party), 05 (a claim the catalogue
      does not cover, written over two records) and 10 (ancillary claims).
      *What case 10 found:* `EdaAncillaryClaimMapper` was complete and **never called**. The builder
      passed every claim to `EdaClaimMapper`, so C28, C29 and C33 were missing from every application
      that had a postage item, a reminder charge or a pre-court lawyer's fee — which is most of them.
      The builder now separates them out and writes them after the main claims, sorted by record
      area, because the order the firm entered them in the ledger is not the order the court reads.
      Our own tests could not have found this: they encoded our own assumption that the claims list
      held main claims only.
- [x] 5.4 Ledger REST endpoints (totals, payment booking, statement)
      *Built on 23.12.2026.* `ClaimLedgerEndpointV8` under `/v8/claimledgers`: the ledgers of a
      case, a ledger with positions and parties, its bookings, the totals to a key date, the
      process status, a payment preview and booking, and the claim statement as JSON. Scope by
      decision: nothing is created or changed except payments, and the statement is not stored as
      a document or exported as CSV.
      - A payment is allocated by the allocation mode of the ledger; the request has no mode (the
        spec scenario was rephrased accordingly). Preview and booking go through
        `calculatePaymentSplit` and `createPaymentSplit`, the path of the desktop client. A payment
        exceeding the claim is refused with 400 naming the surplus - the service refuses it too, but
        as a plain exception, which would have been a 500.
      - The entities are not serialised: 19 DTOs under `v8/pojo` (`RestfulClaim*V8` and others),
        filled by `ClaimLedgerRestMapper`, tested in `ClaimLedgerRestMapperTest` including the
        Jackson serialisation.
      - `ClaimLedgerServiceLocal` gained `getClaimLedger` and `calculatePaymentSplit` (it was only
        in the remote interface). An unknown ledger now raises `ResourceNotFoundException` in
        `requireLedger`, `calculateClaimLedgerTotals` and `createPaymentSplit`, which REST maps to
        404; the message is unchanged.
      - *Found while doing this:* `EndpointServiceLocator.getClasses()` listed neither
        `EnforcementEndpointV8` (4.8) nor `DunningEndpointV7` (3.9, 3.15). Without resource
        scanning in `web.xml`, only the listed classes are deployed, so both were documented in
        swagger but not reachable. Both are registered now, together with the new endpoint.
      - *Tested on the server on 23.12.2026.* The first call failed with a
        `LazyInitializationException`: the positions reach the endpoint detached, and the mapper
        read their lazy `interestRules`. The rules are now loaded through
        `getClaimComponentInterestRules`, as the desktop client does, and handed to the mapper
        (`dc4fcbeba`). After that the API was tested successfully.
- [x] 5.5 Documentation: user-facing description of the workflow, admin guide for court table, fee
      tables, reminder stages and form templates
      `doc/forderungskonto-und-mahnverfahren.html`. Updated on 20.12.2026: a chapter on enforcement
      (preconditions, measure types, forms, itemisation, outcomes, third-party debtors, costs,
      deadlines, the process strip) and the administration of `Finanzen → Vollstreckungsformulare`
      and `Finanzen → Maßnahmearten`, including what to do when the BMJ replaces a form. The list of
      what is not included no longer claims enforcement is missing; it names the gaps that remain.
      The PDF beside it was not regenerated and is still the state of 3 September 2026.
- [x] 5.5b **Zum 01.10.2026 ändern sich die amtlichen Formulare.** Die neue Fassung ist zu
      beschaffen, aufzunehmen und mit einer Feldzuordnung zu versehen — das ist der erste echte
      Anwendungsfall von 5.5a, und er kommt, bevor die Werkzeuge von dort existieren.
      Ausgeliefert ist heute der Stand 01.09.2024 (`EnforcementFormPackage.VERSION`), mit einem
      Zuordnungsprofil für Anlage 1 (`zvfv/mapping/ANLAGE_1.txt`, 40 Felder).
      *Zu tun:*
      1. Die neuen ausfüllbaren PDFs beim BMJ holen und unter `src/main/resources/zvfv/` ablegen —
         die alten **nicht** ersetzen, das Präfix im Dateinamen trägt den Stand ohnehin.
      2. Das Feldverzeichnis der neuen Dateien erzeugen und gegen `zvfv/felder/` diffen. Das
         entscheidet, ob die Zuordnung unverändert übernommen werden kann, ob einzelne Felder neu
         zuzuordnen sind oder ob sie neu geschrieben werden muss.
      3. `zvfv/mapping/ANLAGE_1.txt` für die neue Fassung fortschreiben — mit den Bezeichnungen aus
         dem *neuen* Formular, denn sie sind der Beleg, dass die Zuordnung meint, was sie behauptet.
      4. Ein Muster füllen und ansehen. Kein Test beweist, dass ein Feld bedeutet, was sein Tooltip
         sagt.
      5. Die alte Fassung bekommt ein Gültigkeitsende zum 30.09.2026, die neue beginnt am
         01.10.2026.
      *Eine Änderung am Code wird dabei unvermeidlich:* `EnforcementFormPackage` trägt heute **eine**
      Konstante `VERSION` für das ganze Paket und liest das Profil unter `mapping/<ANLAGE>.txt`. Mit
      zwei gleichzeitig ausgelieferten Fassungen muss die Fassung an den einzelnen Eintrag wandern
      und das Profil den Stand im Namen führen. Das ist kein Randfall, sondern die Bauform, die 5.5a
      ohnehin verlangt — dieser Termin erzwingt sie nur früher.
      *Bis dahin ist nichts kaputt:* `EnforcementFormTemplateSelector` warnt, wenn am Stichtag keine
      Fassung gilt, und liefert die jüngste. Eine Kanzlei kann also übergangsweise auf der alten
      Fassung einreichen, statt gar nicht einreichen zu können.
      *Erledigt am 02.10.2026, mit zwei Überraschungen.*
      **Erstens hat das BMJ die Dateinamen nicht geändert.** Die geänderten Formulare kamen unter
      genau denselben Namen heraus, weiterhin datiert auf `20240901`. Die Annahme dieses Punktes —
      "das Präfix im Dateinamen trägt den Stand ohnehin" — war damit falsch, und "daneben legen"
      ging nicht. Die Fassung ist deshalb ein **Verzeichnis**: `zvfv/<JJJJ-MM-TT>/` mit den PDFs und
      `mapping/`, ebenso `felder/<JJJJ-MM-TT>/`. Die Namen des Herausgebers bleiben unangetastet,
      weil sie der Beleg sind, woher eine Datei stammt. Dass es eine neue Fassung ist und nicht eine
      Korrektur, belegen die Dokumente selbst: unveränderter Titel, unverändertes Erstellungsdatum,
      Änderungsdatum 09.06.2026.
      **Zweitens blieben die Feldnamen und wanderten die Bedeutungen** — genau der Fall, für den
      `Anlage1MappingTest` die Bezeichnungen mitführt. Im Antrag auf PfÜB rotieren
      `Kontrollkästchen 44/45/46` ihre Bedeutung, der Anlagenblock `1070`–`1076` verschiebt sich um
      eine Position; im Vollstreckungsauftrag wird aus `474` Vermögensverzeichnis ein bedingter
      Pfändungsauftrag, aus `486` Rentenversicherung eine Anschrift. Dazu drei entfallene und fünf
      neue Felder (350 → 352) und korrigierte Zitate (§ 753a S. 1 → § 752a Abs. 1, § 754a Abs. 1
      S. 1 Nr. 4 → § 754a Abs. 3 Nr. 1 und 2). Die fünf neuen Felder tragen den On-State `Yes`
      statt `Ja` — hätte der Filler ihn festgeschrieben, blieben sie leer, während das gedruckte
      Formular angekreuzt aussieht.
      **Betroffen sind nur Anlage 1, 2 und 4**; 3, 5, 6, 7 und 8 sind bis aufs Byte unverändert.
      *Die Zuordnung trug unverändert:* beide Profile gegen die neuen Feldverzeichnisse gestellt —
      Anlage 1 (47 Felder) und Anlage 6 (131 Felder), kein verschwundenes Feld, keine geänderte
      Bezeichnung. Alle Verschiebungen liegen in Feldern, die wir nicht füllen. Schritt 3 entfiel
      damit; die Profile wurden in das neue Fassungsverzeichnis übernommen und dort gegen das neue
      Formular geprüft.
      *Code:* die Fassung sitzt am Eintrag (`Entry.getVersion()`), `getVersions()`,
      `getCurrentVersion()`, `getValidFrom(version)`/`getValidTo(version)`; `read(entry)` und
      `readMapping(version, formKey)` lesen aus dem Fassungsverzeichnis. Der Import legt beide
      Fassungen an und setzt der abgelösten ein Gültigkeitsende — aber nur, wo keines steht, denn
      ein von Hand gesetztes Datum ist eine Pflege und keine veraltete Tatsache.
      `V3_6_0_52__ZvfvFormVersion20261001.sql` tut dasselbe für Bestandsinstallationen, damit der
      Fassungswähler die abgelöste Fassung nicht weiterhin für die geltende hält.
      *Ein Muster wurde gefüllt und angesehen* (Anlage 1 der neuen Fassung, 47 von 47 Feldern): die
      Werte sitzen unter den gedruckten Überschriften, die ihre Zuordnung nennt.
      *Offen bleibt:* die neue Fassung erreicht eine Installation erst, wenn ein Administrator
      "Standardpaket importieren" auslöst — nichts ruft es von selbst. Bis dahin warnt der
      Fassungswähler bei jeder Formularerzeugung, dass das Formular möglicherweise nicht mehr das
      vorgeschriebene ist. Das ist sichtbar und damit besser als ein lautlos veraltetes Formular,
      aber ein automatischer Abgleich beim Start wäre das Richtige.
- [x] 5.5a Write down how a changed official form is taken over, and build the two tools that make
      it cheap. The forms of the ZVFV are replaced on their own schedule: the Verordnung is from
      2022, the forms shipped here carry Stand 01.09.2024, so the annexes are amended faster than
      the Verordnung — expect every one to two years.
      *The procedure, to be written up for whoever does it next:* fetch the new fillable PDF from
      the BMJ, add it as a version beside the old one and give the old one an end of validity (the
      administration UI does this today); produce the field index of the new file and **diff it
      against the old** — that says whether the mapping carries over unchanged, needs a few fields
      re-assigned, or has to be written again; copy the profile; and finally fill a sample and look
      at it, because no test proves that a field *means* what its tooltip says.
      One safety net exists already: `Anlage1MappingTest` compares the label recorded in the profile
      against the one the form carries, so a version that gives the same field name a different
      meaning — the dangerous case, since everything keeps working and writes into the wrong box —
      fails the build rather than a filing.
      *Two tools are missing and are the point of this task.* A "Zuordnung von Fassung übernehmen"
      in the administration UI, which copies a profile onto a new version and reports which fields
      no longer exist; and the field-index comparison as a proper tool rather than the throwaway
      program used to produce `zvfv/felder`. Together they turn a form change from an afternoon into
      a quarter of an hour — and they are what lets a firm bridge the gap itself when a new form
      takes effect before our next release.
      *Delivery stays with the release* (PDFs in the EAR, profiles as migrations): the mapping is
      expert work nobody should repeat per installation, profile and version travel together so they
      cannot drift apart, and the migrations are idempotent so a firm's own adjustment survives. The
      known weakness is the release cadence — the version selector warns rather than refuses, so a
      firm can file on last month's form meanwhile. A separately downloadable, signed package would
      remove that weakness and cost a distribution infrastructure; worth building only if the
      cadence turns out to be a real problem in practice.
      *Erledigt am 02.10.2026, zusammen mit 5.5b — der Anwendungsfall kam zuerst und hat die
      Werkzeuge entworfen.*
      **Das Verfahren** steht in `src/test/resources/zvfv/README.md` unter "Wenn eine Fassung
      abgelöst wird": sechs Schritte für die Entwicklung und ein eigener Abschnitt für die Kanzlei.
      **Werkzeug 1, der Feldvergleich.** `AcroFormFieldComparison` (Hauptquellen, weil die
      Übernahme-Aktion ihn braucht) stellt zwei Formulare gegenüber und trennt drei Fälle, die nicht
      gleich schwer wiegen: entfallen, neu, und — der gefährliche — gleicher Name bei anderer
      Bedeutung. Verglichen wird über die Bezeichnung aus dem Tooltip, denn die technischen Namen
      sagen nichts. `ZvfvFieldIndexTool` (Testquellen) erzeugt daraus die Feldverzeichnisse
      (`write <Fassung>`) und den Bericht (`diff <alt> <neu>`). Es ist kein Wegwerfprogramm mehr:
      `ZvfvFormFieldIndexTest` vergleicht die abgelegten Verzeichnisse **Zeichen für Zeichen** gegen
      das, was das Werkzeug heute erzeugen würde — eine Implementierung, nicht zwei, die auseinander
      laufen.
      **Werkzeug 2, "Von Fassung übernehmen"** im Verwaltungsdialog (`copyFormMapping`). Es kopiert
      die Zuordnung einer anderen Fassung desselben Formulars und kopiert sie ausdrücklich **nicht**
      blind: ein entfallenes Feld bleibt zurück und wird genannt, ein umbenanntes ebenfalls und
      getrennt, mit beiden Bezeichnungen, damit ein Mensch entscheidet. Nur Felder, die in beiden
      Fassungen dasselbe bedeuten, werden übernommen. Übernommen wird außerdem nur in eine Vorlage
      ohne eigene Zuordnung und nur zwischen Fassungen desselben Formulars — die Feldnamen der
      amtlichen Formulare ähneln sich genug, dass ein Querschuss sonst teilweise gelänge.
      *Am echten Fall gemessen:* `diff 2024-09-01 2026-10-01` liefert in einem Aufruf, wofür vorher
      von Hand zu vergleichen war — elf umbenannte Felder im PfÜB-Antrag, eines in der
      Durchsuchungsanordnung, fünf neue und drei entfallene im Vollstreckungsauftrag, und für die
      übrigen fünf Anlagen die Auskunft, dass sie unverändert sind.
- [x] 5.5c **Feldzuordnungen für die Anlagen 2, 3, 4, 5, 7 und 8.** Bis dahin trugen nur Anlage 1
      (47 Felder) und Anlage 6 (131) ein Profil, und das hiess: von sechs Massnahmearten liessen sich
      drei erzeugen. Gerichtsvollzieherauftrag, Vermoegensauskunft und Haftbefehlsantrag gingen,
      die richterliche Durchsuchungsanordnung und jede Form der Forderungspfaendung nicht - die
      Erzeugung brach ab, statt ein leeres Blatt in die Akte zu legen. Aufgefallen ist es einer
      Kanzlei, die eine Durchsuchungsanordnung erzeugen wollte.
      Zugeordnet ist jetzt zu allen acht Anlagen, in beiden Fassungen: Anlage 2 (24), Anlage 3 (34),
      Anlage 4 (23), Anlage 5 (50), Anlage 7 (113), Anlage 8 (70). `everyAnnexCarriesAmappingInEveryVersion`
      wacht darueber, dass keine Anlage ohne Profil bleibt.
      *Was dabei absichtlich leer bleibt, und warum.* Bei den Antraegen (2, 4) die Entscheidungen
      des Einreichenden - Ausfertigung statt Abschrift, Direktweiterleitung, Absehen von der
      Anhoerung, die beigefuegten Anlagen, die Versicherungen. Ein Kreuz, das die Software von sich
      aus setzt, ist eine Erklaerung, die niemand abgegeben hat; bei der Versicherung nach § 752a
      Abs. 1 ZPO sogar eine anwaltliche. Ebenso der Kostenblock des PfUEB-Antrags: wie eine Kanzlei
      die Gerichtskosten zahlt, steht nicht in der Akte, und ein Kreuz dort waere eine Zahlungszusage.
      Bei den Entwuerfen (3, 5) der Beschluss selbst - die Anordnung, ihre Reichweite, bei Anlage 5
      die gepfaendete Forderung nach Art und Umfang. Ein Entwurf, der das ausfuellt, pfaendet etwas.
      Bei Anlage 8 der Unterhaltsabschnitt: er fragt nach Verwandtschaftsgrad, Rhythmus und Zahltag,
      und das Konto fuehrt eine Forderung mit Betrag und Zinslauf, keinen Unterhaltstitel. Eine
      bevorrechtigte Pfaendung nach § 850d ZPO auf eine Vermutung zu stuetzen waere schlimmer als
      ein leeres Feld. Was das Konto dafuer fuehren muesste, ist eine eigene Frage.
      Bei den Begruendungen der Durchsuchungsanordnung (§ 758a Abs. 1 und 4 ZPO): die Massnahme
      fuehrt ein Notizfeld, aber eine interne Notiz vor einen Richter zu tragen waere schlimmer als
      ein leeres Feld - das leere faellt beim Durchsehen auf, die Notiz nicht.
      *Vokabular ergaenzt* um `bevollmaechtigter.ist_herr/ist_frau/ist_unternehmen`: der Entwurf der
      Durchsuchungsanordnung fragt nach der Anrede des Bevollmaechtigten, der Gerichtsvollzieher-
      auftrag nicht.
      *Methode:* jedes Formular mit einer Probe gelesen, in der jedes Feld seinen eigenen Namen
      trug. Noetig, weil die Bezeichnungen allein nicht unterscheiden - "Name/Firma" steht auf einer
      Seite bis zu dreimal, fuer Glaeubiger, Bevollmaechtigten und Schuldner. `Anlage1MappingTest`
      und `ZvfvMappingProfileTest` haben dabei einen Fehler von mir gefangen: "Aussteller" ist die
      gedruckte Ueberschrift, der Tooltip heisst "Gericht/Notar/Behoerde".

- [ ] 5.6 End-to-end test: claim → reminder → Mahnbescheid → Vollstreckungsbescheid → bailiff order
      → PfÜB → payments → statement, verifying bookings, deadlines and documents
- [x] 5.7 Revisit the reference data decision for the two catalogues. The main claim catalogue and
      the contract types for catalogue no. 28 ship as `Bundled*` implementations behind interfaces
      in `com.jdimension.jlawyer.referencedata`, selected in `ReferenceData`; the courts have
      already moved to the master data in 3.2. By this point the EDA approval procedure has run and
      it is known how often the courts actually change these catalogues and whether firms need to
      correct them themselves. Decide per catalogue whether it stays in code or moves to
      maintainable data, and record the reasoning — the seam exists so the answer can be "it
      stays", not only "it moves"
      *Decided on 22.12.2026: both catalogues stay in code* (`BundledMainClaimCatalogue`,
      `BundledContractTypeCatalogue`). Reasons:
      - The courts change these catalogues rarely and announce changes ahead of time. A j-lawyer
        release is fast enough to follow them.
      - A catalogue number goes into a filed application, and a wrong or invented one makes the
        application inadmissible. Firms are not meant to edit these values. A maintainable table
        would mostly add a way to break applications, plus migrations and an import path to look
        after.
      - The court directory (3.2) moved to data because it is large and its addresses and
        responsibilities change. These two catalogues are short and stable.
      - The seam (`MainClaimCatalogue`, `ContractTypeCatalogue`, `ReferenceDataSource`) stays. If
        changes turn out to be more frequent after all, a data-backed implementation can replace
        the bundled one without touching the callers.
- [x] 5.8 *Dropped: 5.7 decided that both catalogues stay in code.* Was: if 5.7 so decides, replace the bundled catalogues with a maintainable implementation and
      give it an update path. Since a catalogue number goes into a filed application, record which
      version of the catalogue an application was built against — `ReferenceDataSource` already
      carries origin and date for that purpose. Where the providers become injected services,
      `ReferenceData` and the `Bundled*` classes go away with them
