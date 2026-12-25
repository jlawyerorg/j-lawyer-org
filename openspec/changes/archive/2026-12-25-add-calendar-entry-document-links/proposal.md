# Change: Link calendar entries of a case to documents of that case

## Why

A follow-up, deadline or appointment usually concerns one or more specific documents, for
example the statement of claim to be filed with the court or the letter whose reply is
expected. Today a calendar entry only carries a summary and a free-text description. When it
falls due, the user has to search the case's document list for the relevant files before
acting on them, for example sending them via beA. This costs time and invites mistakes, such
as sending the wrong draft.

This is the long-standing feature request
[#453 "Fristen / Wiedervorlagen an Dokumente koppeln"](https://github.com/jlawyerorg/j-lawyer-org/issues/453)
(duplicate: #2944).

## What Changes

### New capability `calendar-document-links`
- **n:m links between calendar entries and documents of the same case.** An entry can carry
  any number of documents, and a document can be linked to several entries (e.g. deadline and
  pre-deadline). Links are optional and never cross case boundaries.
- **Creating links**
  - in the dialogs for creating and editing entries (`NewEventPanel`,
    `EditOrDuplicateEventDialog`), via a document picker restricted to the case,
  - from the document context menu of the case: "Neuer Kalendereintrag…" (a new
    entry prefilled with the selected documents) and "Mit
    Kalendereintrag verknüpfen…" (add the documents to an existing entry of the case),
  - automatically, when a document is created from a template and a follow-up or deadline is
    created in the same dialog (`AddDocumentFromTemplateDialog`).
- **Lifecycle**
  - Moving a document to the trash keeps its links, which are hidden while it is in the trash
    and visible again once it is restored. Deleting the document permanently removes only the
    link and never the entry.
  - Deleting an entry deletes the entry and its links and never the documents.
  - Moving a document to another case removes its links. A copy of a document does not
    inherit links.
  - Duplicating an entry copies its links, and the user can deselect them in the dialog.
    Changing the date keeps the links. Moving an entry to another case removes its links
    after a warning.
- **Case calendar tab becomes a master-detail view.** The entry table stays on top. Below it a
  detail panel shows the selected entry in full, including its multi-line description, which
  the table cannot display, lets the user edit all attributes of the entry inline, and lists
  the linked documents. It offers no actions on the
  documents themselves. "In Akte zeigen" switches to the document tab with the calendar entry
  filter set and the linked documents preselected. All document actions, such as beA or
  e-mail in original format or as PDF, fax and print, then run unchanged from the regular
  document list. The detail panel only adds and removes links.
- **The document details tab lists the linked calendar entries** below the tags; a click
  opens the entry in the case calendar tab.
- **A paperclip indicator everywhere entries appear:** case calendar table, desktop panels for
  due entries, cross-case calendar overview and reminder notification dialog. Its tooltip
  names the documents. Outside the case, clicking it opens the case on the calendar tab with
  the entry selected.
- **No automatic status change.** Sending linked documents does not mark the entry as done.
- **No payload growth for existing calls.** Existing services that return document lists or
  calendar entries return exactly what they return today. Link data is loaded separately
  and only where it is displayed.

### Modified capability `case-document-views`
- New **calendar entry filter** in the case document tab. It lists the case's open entries that
  have links, and the user selects one or more of them. It combines with the existing text and
  tag filters. "In Akte zeigen" from the calendar detail switches to the document tab with
  this filter preset to the entry and the linked documents preselected, so every regular
  document action is available on exactly those documents.

### Modified capability `calendar-overview`
- The projected cross-case calendar entry carries the names of its linked (non-trashed)
  documents, so the overview can show the indicator without loading documents.

### Modified capability `calendar-api`
- REST v8 calendar events return the linked documents (id and name). New endpoints read and
  replace the link set of an event, and return the links of all entries of a case in one
  call. Older API versions are unchanged.

### Modified capability `web-client` (pending change `add-web-client`)
- The web client shows linked documents read-only: a paperclip indicator in the calendar
  view, desktop widgets and case due dates, plus a document list in the event editor. It
  offers no creating or removing of links.

### Modified capability `ai-server-tools`
- `create_event` and `update_event` accept optional document ids. `get_events_for_case` and
  `get_open_events` return the linked documents. This applies to the server-side tool
  registry, which is shared by Ingo's server-side loop and the MCP server, and to the
  client-side `ToolRegistry`.

### Cloud calendar sync
- The CalDAV event description written by `CalendarSyncService` lists the names of the linked
  documents in a marked block.

## Out of Scope
- Links to documents of other cases, to contact documents (`address-documents`) or to e-mails
  and beA messages that are not stored as case documents.
- Automatic links when e-mails or beA messages are sent with a follow-up entry, and when the
  mailbox scanner, Dropscan or REST create documents.
- Showing at the document which entries it is linked to by an icon in the document list
  (possible follow-up). The document details tab does list them, see below.
- Creator notifications for link-only changes. These are recorded in the case history only.
- Creating or removing links in the web client (possible follow-up).
- Changing an entry's status on send.
- Direct document actions (send, print, ...) in the calendar tab. These run from the document
  list instead.

## Impact
- Affected specs: `calendar-document-links` (new), `case-document-views`, `calendar-overview`,
  `calendar-api`, `ai-server-tools`, `web-client` (from pending change `add-web-client`)
- Affected code:
  - Entities and migration: new table `case_event_documents`, new entity
    `CaseEventDocumentBean`, Flyway script in
    `j-lawyer-server-entities/src/main/resources/db/migration/`
  - Server: `CalendarService` (add/update/remove/duplicate, link methods),
    `ArchiveFileService` (`moveDocumentsToCase`, `copyDocumentsToCase`,
    `removeDocumentFromBin`, `purgeDocumentBin`, `removeArchiveFile`),
    `CalendarSyncService.getEventDescription`, `CalendarEntryDTO` projection query,
    `ai/tools/CalendarTools`, `ServerToolDefinitions`
  - API: `CalendarServiceRemote` (+ JavaDoc), new DTO `CalendarDocumentLinkDTO`
  - REST: `CalendarEndpointV8` and its pojo, `CasesEndpointV8`
  - Web client: `j-lawyer-web/frontend/src/app/calendar/` (`calendar.service.ts`,
    `calendar.models.ts`, `kalender.component.ts`, `event-editor.component.ts`),
    `desktop/dashboard.service.ts`, `akten/cases.service.ts` and the case due-date display
  - Client: `ArchiveFilePanel` (+ `.form`: calendar tab master-detail, document context menu,
    document filter; existing document action handlers unchanged), new
    `CalendarEntryDetailPanel` (+ `.form`), `NewEventPanel` (+ `.form`),
    `EditOrDuplicateEventDialog` (+ `.form`), `AddDocumentFromTemplateDialog`,
    `ReviewDueEntryPanelTransparent`, `ReminderNotificationDialog`, calendar overview
    (`CalendarPanel`/renderer), `CaseFolderPanel` (`toggleSearchFilter`, `selectDocumentsById`), client `ToolRegistry`
- Related pending changes: `add-bidirectional-nextcloud-calendar-sync`, because inbound
  synchronisation must not treat the document block in the description as user text, and
  `add-mcp-server`, which exposes the same server tools.
