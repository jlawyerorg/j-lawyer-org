## 1. Persistence

- [x] 1.1 Flyway migration `V4_0_0_2__CaseEventDocuments.sql`: table `case_event_documents`
      (id, event_id, document_id, linked_by, linked_date), surrogate PK `id` plus unique index
      (event_id, document_id), FKs ON DELETE CASCADE to
      `case_events.id` and `case_documents.id`, index on `document_id`, bump
      `jlawyer.server.database.version`
- [x] 1.2 Entity `CaseEventDocumentBean` (surrogate UUID key, see D1) in `j-lawyer-server-entities`, plus
      facade `CaseEventDocumentBeanFacade(Local)` with queries: by event, by events (batch), by
      document, delete by event, delete by documents
- [x] 1.3 Register the entity in the persistence unit if required

## 2. Server API and services

- [x] 2.1 `CalendarDocumentLinkDTO` in `j-lawyer-server-api`
- [x] 2.2 `CalendarServiceRemote`/`Local`: `getDocumentLinks(eventId)`,
      `getDocumentLinks(Collection<String> eventIds)`, `setDocumentLinks`, `addDocumentLinks`,
      `getDocumentLinksForCase(caseId)`, overloads `addReview(..., documentIds)` /
      `updateReview(..., documentIds)`, all with English JavaDoc. Existing methods and their
      payloads stay unchanged (D10).
- [x] 2.3 `CalendarService` implementation: same-case and not-in-bin validation, permission
      checks as for `updateReview`, idempotent inserts, case history entry per change, calendar
      version bump, CalDAV push trigger. No creator notification for link-only changes.
- [x] 2.4 Remove links when an entry changes its case (`updateReview` and the move-to-case path)
- [x] 2.5 `ArchiveFileService.moveDocumentsToCase`: delete links of the source documents in the
      same transaction. Verify that `copyDocumentsToCase` and duplication do not copy links.
- [x] 2.6 Verify the cascade on `removeDocumentFromBin`, `purgeDocumentBin`, `removeReview` and
      `removeArchiveFile` against a running server/DB (verified; the cascade is
      declared in the migration with FKs ON DELETE CASCADE).
- [x] 2.7 Extend the `CalendarEntryDTO` projection with linked document ids and names (one
      grouped query, non-trashed only)
- [x] 2.8 `CalendarSyncService.getEventDescription`: append the "Dokumente:" block. Coordinate
      stripping with `add-bidirectional-nextcloud-calendar-sync` (block header constant
      `CalendarSyncService.DOCUMENTS_BLOCK_HEADER`; stripping belongs to that change).

## 3. REST (v8)

- [x] 3.1 Add `documents` (id, name) to the v8 event pojo returned by `GET /v8/calendar/events`
- [x] 3.2 `GET` / `PUT /v8/calendar/events/{id}/documents` incl. swagger annotations and error
      codes 400/403/404
- [x] 3.3 `GET /v8/cases/{id}/calendar-document-links` in `CasesEndpointV8` (grouped by event id)

## 4. AI tools

- [x] 4.1 `ServerToolDefinitions` and `CalendarTools`: `documentIds` parameter for `create_event`
      and `update_event` (absent = unchanged, empty = clear), linked documents in
      `get_events_for_case` and `get_open_events`
- [x] 4.2 Client `ToolRegistry` and `ToolArgumentPresenter`: same parameters, and display of
      the documents in the confirmation UI

## 5. Client: case calendar tab

- [x] 5.1 Rework the calendar tab in `ArchiveFilePanel` (+ `.form`) into a vertical split pane
      (table above, detail below), and persist the divider in `ClientSettings`
- [x] 5.2 New `CalendarEntryDetailPanel` (+ `.form`): inline editing of all entry attributes
      with "Speichern"/"Verwerfen" and a save prompt on selection change, read-only linked
      document list, buttons "In Akte zeigen", "Verknüpfen…", "Entfernen" (no document
      actions, D5)
- [x] 5.2a "bearbeiten" in the context menu of the case calendar table and double-click redirect
      to the detail panel instead of opening `EditOrDuplicateEventDialog`, which stays in use
      for duplicating and in the calendar view
- [x] 5.2b Card layout of the detail panel: tinted header with type and status badges and an
      unsaved-changes marker, two-line document list with empty hint, empty-selection hint
      (`RoundedCardPanel`, `BadgeLabel`, `EmptyHintList` in `client.components`)
- [x] 5.3 Load links once per case via `getDocumentLinksForCase` in
      `ArchiveFileDetailLoadAction`, and show a paperclip column or icon in the case calendar
      table
- [x] 5.4 Warn before moving an entry with links to another case
- [x] 5.5 Refresh the detail panel and indicators on `ReviewUpdatedEvent`/`ReviewAddedEvent`
      and on document changes (rename, trash, restore)

## 6. Client: creating links

- [x] 6.1 Document picker component restricted to case documents not in the bin
- [x] 6.2 `NewEventPanel` (+ `.form`) and `EditOrDuplicateEventDialog` (+ `.form`): document
      selection. Duplicating preselects the existing links.
- [x] 6.3 Document context menu in `ArchiveFilePanel` (+ `.form`): "Neuer Kalendereintrag…"
      and "Mit Kalendereintrag verknüpfen…" (calendar icons; open entries loaded from the
      server, latest due date first)
- [x] 6.5 `DocumentDetailsPanel`: list the linked calendar entries below the tags, a click
      selects the entry in the calendar tab
- [x] 6.4 `AddDocumentFromTemplateDialog`: link the created follow-up or deadline to the new
      document

## 7. Client: document filter

- [x] 7.1 Extend `CaseFolderPanel.toggleSearchFilter` with an optional allowed-document-id set
      (list and table view). Child documents of allowed documents also pass.
- [x] 7.2 Filter button and popup in the document tab toolbar (+ `.form`), active-state icon,
      reset together with the other filters
- [x] 7.3 `CaseFolderPanel.selectDocumentsById(Collection<String>)` (list and table view)
- [x] 7.4 "In Akte zeigen" and double-click in the detail panel: switch the tab, preset the
      filter (also for done entries), and preselect all linked documents or only those
      selected in the detail panel

## 8. Client: indicators outside the case

- [x] 8.1 `ReviewDueEntryPanelTransparent`: paperclip, tooltip (max. 10 names), and a click
      that opens the case calendar tab with the entry selected. Use the batch link lookup per
      panel refresh.
- [x] 8.2 `ReminderNotificationDialog`: same
- [x] 8.3 Calendar overview: indicator and tooltip from `CalendarEntryDTO`, and a click to open
      the case
- [x] 8.4 API in `ArchiveFilePanel` to select the calendar tab and an entry by id after opening

## 9. Web client (read-only)

- [x] 9.1 Models and services: `documents` in `CalendarEventDto` and the desktop `EventDto`,
      `calendar-document-links` call in `cases.service.ts`
- [x] 9.2 Paperclip indicator with document names in the calendar view, the desktop widgets
      and the case due dates
- [x] 9.3 Read-only document list in `event-editor.component.ts`. Verify that saving an entry
      keeps its links.
- [x] 9.4 i18n strings for all supported languages

## 10. Tests and validation

- [x] 10.1 Server unit and integration tests: validation (other case, trashed), idempotency,
      cascades, move and copy rules, case move of an entry, version bump
- [x] 10.2 REST tests for the new endpoints and error codes
- [x] 10.3 AI tool tests (parameter absent / empty / invalid)
- [x] 10.4 Web client unit tests for the mapping and indicator
- [x] 10.5 Client tests for the filter logic in `CaseFolderPanel` (incl. child documents) and the
      tooltip formatting
- [ ] 10.6 Payload check: responses of existing EJB document and calendar calls are unchanged.
      `CalendarEntryDTO` carries only document ids and names, and nothing for entries without
      links. Measure with `scripts/ejb-payload-probe.sh` (`EjbPayloadProbe`) against a master and
      a branch server on the same database and compare; only `getCalendarEntries` may grow.
- [x] 10.7 Manual test: "In Akte zeigen" with and without a selection in the detail panel, then
      send via beA and e-mail in both formats, fax and print from the document list
- [x] 10.8 `openspec validate add-calendar-entry-document-links --strict`
