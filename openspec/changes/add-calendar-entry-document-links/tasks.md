## 1. Persistence

- [ ] 1.1 Flyway migration `V<next>__CaseEventDocuments.sql` (next free number after
      `V4_0_0_1` at implementation time): table `case_event_documents` (event_id, document_id,
      linked_by, linked_date), PK (event_id, document_id), FKs ON DELETE CASCADE to
      `case_events.id` and `case_documents.id`, index on `document_id`, bump
      `jlawyer.server.database.version`
- [ ] 1.2 Entity `CaseEventDocumentBean` (composite key) in `j-lawyer-server-entities`, plus
      facade `CaseEventDocumentBeanFacade(Local)` with queries: by event, by events (batch), by
      document, delete by event, delete by documents
- [ ] 1.3 Register the entity in the persistence unit if required

## 2. Server API and services

- [ ] 2.1 `CalendarDocumentLinkDTO` in `j-lawyer-server-api`
- [ ] 2.2 `CalendarServiceRemote`/`Local`: `getDocumentLinks(eventId)`,
      `getDocumentLinks(Collection<String> eventIds)`, `setDocumentLinks`, `addDocumentLinks`,
      `getDocumentLinksForCase(caseId)`, overloads `addReview(..., documentIds)` /
      `updateReview(..., documentIds)`, all with English JavaDoc. Existing methods and their
      payloads stay unchanged (D10).
- [ ] 2.3 `CalendarService` implementation: same-case and not-in-bin validation, permission
      checks as for `updateReview`, idempotent inserts, case history entry per change, calendar
      version bump, CalDAV push trigger. No creator notification for link-only changes.
- [ ] 2.4 Remove links when an entry changes its case (`updateReview` and the move-to-case path)
- [ ] 2.5 `ArchiveFileService.moveDocumentsToCase`: delete links of the source documents in the
      same transaction. Verify that `copyDocumentsToCase` and duplication do not copy links.
- [ ] 2.6 Verify the cascade on `removeDocumentFromBin`, `purgeDocumentBin`, `removeReview` and
      `removeArchiveFile` (integration test)
- [ ] 2.7 Extend the `CalendarEntryDTO` projection with linked document ids and names (one
      grouped query, non-trashed only)
- [ ] 2.8 `CalendarSyncService.getEventDescription`: append the "Dokumente:" block. Coordinate
      stripping with `add-bidirectional-nextcloud-calendar-sync`.

## 3. REST (v8)

- [ ] 3.1 Add `documents` (id, name) to the v8 event pojo returned by `GET /v8/calendar/events`
- [ ] 3.2 `GET` / `PUT /v8/calendar/events/{id}/documents` incl. swagger annotations and error
      codes 400/403/404
- [ ] 3.3 `GET /v8/cases/{id}/calendar-document-links` in `CasesEndpointV8` (grouped by event id)

## 4. AI tools

- [ ] 4.1 `ServerToolDefinitions` and `CalendarTools`: `documentIds` parameter for `create_event`
      and `update_event` (absent = unchanged, empty = clear), linked documents in
      `get_events_for_case` and `get_open_events`
- [ ] 4.2 Client `ToolRegistry` and `ToolArgumentPresenter`: same parameters, and display of
      the documents in the confirmation UI

## 5. Client: case calendar tab

- [ ] 5.1 Rework the calendar tab in `ArchiveFilePanel` (+ `.form`) into a vertical split pane
      (table above, detail below), and persist the divider in `ClientSettings`
- [ ] 5.2 New `CalendarEntryDetailPanel` (+ `.form`): entry fields, wrapping read-only
      description, read-only linked document list, buttons "In Akte zeigen", "Verknüpfen…",
      "Entfernen" (no document actions, D5)
- [ ] 5.3 Load links once per case via `getDocumentLinksForCase` in
      `ArchiveFileDetailLoadAction`, and show a paperclip column or icon in the case calendar
      table
- [ ] 5.4 Warn before moving an entry with links to another case
- [ ] 5.5 Refresh the detail panel and indicators on `ReviewUpdatedEvent`/`ReviewAddedEvent`
      and on document changes (rename, trash, restore)

## 6. Client: creating links

- [ ] 6.1 Document picker component restricted to case documents not in the bin
- [ ] 6.2 `NewEventPanel` (+ `.form`) and `EditOrDuplicateEventDialog` (+ `.form`): document
      selection. Duplicating preselects the existing links.
- [ ] 6.3 Document context menu in `ArchiveFilePanel` (+ `.form`): "Neuer Kalendereintrag…"
      and "Mit Kalendereintrag verknüpfen…"
- [ ] 6.4 `AddDocumentFromTemplateDialog`: link the created follow-up or deadline to the new
      document

## 7. Client: document filter

- [ ] 7.1 Extend `CaseFolderPanel.toggleSearchFilter` with an optional allowed-document-id set
      (list and table view). Child documents of allowed documents also pass.
- [ ] 7.2 Filter button and popup in the document tab toolbar (+ `.form`), active-state icon,
      reset together with the other filters
- [ ] 7.3 `CaseFolderPanel.selectDocumentsById(Collection<String>)` (list and table view)
- [ ] 7.4 "In Akte zeigen" and double-click in the detail panel: switch the tab, preset the
      filter (also for done entries), and preselect all linked documents or only those
      selected in the detail panel

## 8. Client: indicators outside the case

- [ ] 8.1 `ReviewDueEntryPanelTransparent`: paperclip, tooltip (max. 10 names), and a click
      that opens the case calendar tab with the entry selected. Use the batch link lookup per
      panel refresh.
- [ ] 8.2 `ReminderNotificationDialog`: same
- [ ] 8.3 Calendar overview: indicator and tooltip from `CalendarEntryDTO`, and a click to open
      the case
- [ ] 8.4 API in `ArchiveFilePanel` to select the calendar tab and an entry by id after opening

## 9. Web client (read-only)

- [ ] 9.1 Models and services: `documents` in `CalendarEventDto` and the desktop `EventDto`,
      `calendar-document-links` call in `cases.service.ts`
- [ ] 9.2 Paperclip indicator with document names in the calendar view, the desktop widgets
      and the case due dates
- [ ] 9.3 Read-only document list in `event-editor.component.ts`. Verify that saving an entry
      keeps its links.
- [ ] 9.4 i18n strings for all supported languages

## 10. Tests and validation

- [ ] 10.1 Server unit and integration tests: validation (other case, trashed), idempotency,
      cascades, move and copy rules, case move of an entry, version bump
- [ ] 10.2 REST tests for the new endpoints and error codes
- [ ] 10.3 AI tool tests (parameter absent / empty / invalid)
- [ ] 10.4 Web client unit tests for the mapping and indicator
- [ ] 10.5 Client tests for the filter logic in `CaseFolderPanel` (incl. child documents) and the
      tooltip formatting
- [ ] 10.6 Payload check: responses of existing document and calendar calls are unchanged
      (compare serialised size before and after)
- [ ] 10.7 Manual test: "In Akte zeigen" with and without a selection in the detail panel, then
      send via beA and e-mail in both formats, fax and print from the document list
- [ ] 10.8 `openspec validate add-calendar-entry-document-links --strict`
