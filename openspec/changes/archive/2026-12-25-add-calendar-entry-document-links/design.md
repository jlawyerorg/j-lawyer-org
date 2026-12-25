# Design: Calendar entry ↔ document links

## Context

Calendar entries (`ArchiveFileReviewsBean`, table `case_events`) and case documents
(`ArchiveFileDocumentsBean`, table `case_documents`) both reference their case via
`archiveFileKey`. Documents support a recycle bin (`deleted`, `deleted_by`), and
`moveDocumentsToCase` copies documents and puts the sources into the bin of the source case.
The case calendar tab in `ArchiveFilePanel` is a single table (`tblReviewReasons`) with a
context menu. Multi-line descriptions are hard to read there.

## Goals / Non-Goals

- Goals: optional n:m links within one case, quick access to linked documents from the case calendar
  tab (acting on them via the regular document list), an indicator wherever entries appear,
  parity in REST, AI tools and CalDAV, and no payload growth for existing calls.
- Non-Goals: links across cases, links to contact documents, automatic status changes,
  automatic links from mail, beA or scanner flows.

## Decisions

### D1 Data model: join table with cascading foreign keys
New table `case_event_documents`:

| column        | type                   | notes                                        |
|---------------|------------------------|----------------------------------------------|
| `id`          | VARCHAR(50)            | surrogate primary key (UUID)                 |
| `event_id`    | same type as `case_events.id`    | FK → `case_events.id` ON DELETE CASCADE      |
| `document_id` | same type as `case_documents.id` | FK → `case_documents.id` ON DELETE CASCADE   |
| `linked_by`   | VARCHAR(50)            | principal that created the link              |
| `linked_date` | DATETIME               |                                              |

The primary key is a surrogate `id` (VARCHAR(50), UUID, like the other j-lawyer tables), so the
entity needs no composite key class. A unique index on (`event_id`, `document_id`) keeps links
idempotent, and an index on `document_id` serves the lookups by document. Migration:
`V4_0_0_2__CaseEventDocuments.sql`.

The foreign-key cascades enforce the user's rule at database level. A permanently deleted
document (bin purge, `removeDocumentFromBin`, case deletion) or a deleted entry removes only
the link rows, and never the other side. A small entity `CaseEventDocumentBean` with a
facade is used, not a `@ManyToMany` on either bean. A many-to-many association would make
`ArchiveFileReviewsBean` carry a document collection into every existing query and every
remote serialisation, which the projection work in `calendar-overview` explicitly avoids.

Alternative considered: a `@ManyToMany` on `ArchiveFileReviewsBean`. It was rejected because
of lazy-loading pitfalls across EJB remoting and payload growth in all calendar queries.

### D2 Same-case invariant enforced on the server
`CalendarService` validates on every link write that the event and every document belong to
the same case and that the document is not in the bin. Two operations break the invariant
and therefore delete the affected links explicitly in the same transaction:
- `ArchiveFileService.moveDocumentsToCase`: the source document goes to the source case's bin,
  where the bin rule would otherwise keep the link. The link is removed instead, because the
  user moved the document away on purpose.
- moving an entry to another case (the change of `archiveFileKey` in `updateReview`, and the
  client's "in andere Akte verschieben" flow) removes all links of the entry.

`copyDocumentsToCase` and in-case document duplication do not copy links.

### D3 Bin semantics
Links of trashed documents remain stored. Every read path (detail panel, indicator, tooltip,
DTO, REST, AI tools, CalDAV block) filters on `case_documents.deleted = false`. Restoring a
document from the bin makes its links visible again without any extra step. An entry whose
only linked documents are in the bin shows no indicator.

Because trashing or restoring a linked document changes what the projection returns,
`ArchiveFileService.removeDocument` and `restoreDocumentFromBin` call the local method
`CalendarServiceLocal.documentVisibilityChanged`. For linked documents only, it bumps the
calendar version and syncs the CalDAV description of the affected entries again.

### D4 Remote API shape
`CalendarServiceRemote` (JavaDoc in English) gains:
- `List<CalendarDocumentLinkDTO> getDocumentLinks(String eventId)`
- `Map<String, List<CalendarDocumentLinkDTO>> getDocumentLinks(Collection<String> eventIds)`,
  a batch call for desktop panels and the reminder dialog (one query, no N+1)
- `Map<String, List<CalendarDocumentLinkDTO>> getDocumentLinksForCase(String caseId)`, called
  once when a case is opened (`ArchiveFileDetailLoadAction`), next to the existing
  `getReviews` and `getDocuments` calls
- `void setDocumentLinks(String eventId, Collection<String> documentIds)`, which replaces
  the link set
- `void addDocumentLinks(String eventId, Collection<String> documentIds)`, used by the
  document context menu
- overloads `addReview(caseId, review, documentIds)` and `updateReview(caseId, review,
  documentIds)`, so creating or editing an entry and setting its links is one transaction
  and causes one calendar version bump and one CalDAV push

`CalendarDocumentLinkDTO`: `documentId`, `name`, `folderId`, `folderName`, `size`,
`changeDate`, `linkedBy`, `linkedDate`. It is a projection and does not carry the document
content or the `ArchiveFileDocumentsBean`.

Writes require the same role and case access as `updateReview`. Reads follow case visibility.
Every link change bumps the calendar change version (see `calendar-overview`), so clients
using conditional fetch refresh their indicators. Every link change writes one case history
entry, e.g. "Dokumente mit Kalendereintrag 'Frist Klageerwiderung' verknüpft: a.pdf, b.docx".
Link changes alone do not count as a modification of the entry for the creator
notification (`calendar-notifications`). If entry fields change in the same save, the
existing notification is sent as today.

### D5 Client: master-detail in the case calendar tab, no own document actions
The calendar tab becomes a vertical `JSplitPane`: the existing table is the master on top,
and a new `CalendarEntryDetailPanel` (own `.form`) is the detail below. The divider
position is persisted in `ClientSettings` like other split panes. The detail panel is an
inline editor for the entry: summary, begin and end (date and time), location, assignee,
calendar, reminder, description and status can be changed and are stored with
"Speichern" (same validation and conflict check as `EditOrDuplicateEventDialog`, then
`updateReview` without link changes); "Verwerfen" restores the stored values. Type and
creator are shown read-only. Selecting another entry with unsaved changes asks whether to
save them. Because the detail panel is the editor of the case calendar tab, "bearbeiten"
in the table's context menu and a double-click on an entry no longer open
`EditOrDuplicateEventDialog`; they move the focus into the detail panel instead. Two
editors for the same entry would let a later save in the detail panel silently overwrite
what was saved in the dialog. The dialog remains for duplicating and for the calendar
view, which has no detail panel. Visually the panel consists of rounded cards: a header
tinted in the color of the entry's calendar with a type badge, the summary, a status badge
("in N Tagen fällig", "heute fällig", "seit N Tagen überfällig", "erledigt") and an
"ungespeicherte Änderungen" marker; a card with the fields; and a card with the linked
documents (two lines each: name, then folder, size and change date). Without a selection
the panel shows a centered "Kein Kalendereintrag ausgewählt" hint. Below the fields it shows a read-only list of the linked documents with icons,
names and folders.

The detail panel deliberately offers **no actions on the documents themselves**. Its only
document-related controls are:

- **In Akte zeigen** (also on double-click of a document in the list): switches to the
  document tab, presets the calendar entry filter to this entry (D6) and preselects all
  documents it shows. If the user had selected individual documents in the detail list,
  only those are preselected.
- **Verknüpfen…** / **Entfernen**: these manage the link set and do not act on the documents.

Every action on the documents (open, send via beA or e-mail in original format or as PDF,
fax, print, PDF tools, etc.) is then run from the regular document list and its context menu.
The code that performs these actions stays unchanged and does not need to be refactored, and
the full set of document actions is available, not a duplicated subset. The trade-off is one
extra click.

### D6 Client: document filter by calendar entry
`CaseFolderPanel.toggleSearchFilter` gets an additional optional `Set<String>`
of allowed document ids. A new toolbar button next to `cmdDocumentTagFilter` opens a popup
listing the case's open entries that have at least one visible link (date, type, summary),
with multi-selection. The allowed set is the union of the selected entries' documents. It is
combined with the text, tag and full-text filters using AND. The button icon changes while
the filter is active, as the tag filter's does. "In Akte zeigen" presets exactly the current
entry and then selects the filtered documents through a new
`CaseFolderPanel.selectDocumentsById(Collection<String>)`. If that entry is already done, the
popup still lists it as long as it stays selected.
Like the other document filters, the selection is not persisted.

Child documents (`parentId`, e.g. attachments of a stored e-mail) of a linked document pass
the filter together with their parent, so the hierarchical display stays intact. Only the
directly linked documents are preselected. Links are still always made per document.

### D7 Indicator outside the case
`ReviewDueEntryPanelTransparent`, `ReminderNotificationDialog` and the calendar overview
render a paperclip icon when an entry has visible links. The tooltip lists up to 10 document
names, followed by "… und n weitere". Desktop panels and the reminder dialog obtain the links
through the batch call in D4. The overview uses the names embedded in `CalendarEntryDTO`. A
click opens the case (`EditorsRegistry`), selects the calendar tab and selects the entry in
the master table.

### D8 CalDAV description block
`CalendarSyncService.getEventDescription` appends:

```
Dokumente:
- Klageerwiderung.pdf
- Anlage K1.pdf
```

This block only lists visible documents and is omitted when the entry has none. The pending
change `add-bidirectional-nextcloud-calendar-sync` must strip this block, like the other
generated header lines, when it imports descriptions back. Otherwise it would be duplicated
into the j-lawyer description.

### D9 Template flow
In `AddDocumentFromTemplateDialog`, when the follow-up or deadline option is not "none", the
created entry is linked to the newly created document in the same server call
(`addReview(caseId, review, [newDocId])`). There is no checkbox: the user decided the link
is always wanted in this flow, and it can be removed in the detail panel.

### D10 Performance and payloads
Existing remote methods and their payloads remain unchanged in both directions. Document
lists (`getDocuments`, document DTOs, search results) carry no calendar entries, and calendar
entry lists (`getReviews`, `getAllOpenReviews`, `searchReviews`, `ArchiveFileReviewsBean`)
carry no documents. This is the reason for the separate entity in D1 instead of a JPA
association. Link data is only transferred where it is displayed:

| Where | Call | Cost |
|---|---|---|
| Opening a case | `getDocumentLinksForCase` | one indexed query on `case_event_documents` joined with `case_documents` (name, folder, not deleted) |
| Desktop panels, reminder dialog | `getDocumentLinks(eventIds)` | one query per refresh for all shown entries |
| Calendar overview | inside the `CalendarEntryDTO` projection | one grouped query, only for entries with links, and skipped with the existing conditional fetch |
| Calendar detail panel | none | uses the data loaded with the case |
| REST v8, AI tools | in the event response | ids and names, only in the new fields |
| Web client, case view | `GET /v8/cases/{id}/calendar-document-links` | one request per case |

`CalendarDocumentLinkDTO` carries only small metadata fields and never document content.
Clients built before this change see no difference on the wire.

### D11 Web client (read-only)
The Angular web client (`j-lawyer-web`, pending change `add-web-client`) only displays
links. The calendar view and the desktop widgets read the `documents` array of
`GET /v8/calendar/events`. The case view loads its due dates through
`GET /v4/cases/{id}/duedates`, which must not change, so it additionally calls the new
`GET /v8/cases/{id}/calendar-document-links` once per case. The web event editor
saves through the existing due-date update endpoint, which does not touch links, so editing
an entry in the browser keeps them. Creating and removing links in the web client is a
possible follow-up, using `PUT /v8/calendar/events/{id}/documents`.

## Risks / Trade-offs

- **Navigation instead of direct actions** (D5): acting on linked documents takes one click
  more than direct buttons would. In return the existing action code is not touched and
  there is no second implementation to keep in sync.
- **Calendar overview payload**: document names add bytes per entry, see D10.
- **Older clients** against a newer server keep working, because existing remote methods keep
  their signatures. A newer client against an older server is not supported, as usual for
  j-lawyer releases.

## Migration Plan

Flyway script `V<next>__CaseEventDocuments.sql`, currently the next number after `V4_0_0_1`,
to be coordinated with other pending changes at implementation time. It creates the table,
the FKs and the index, and bumps `jlawyer.server.database.version`. No data migration is
needed. Rollback means dropping the table.

## Open Questions

None. All user-facing decisions were settled with the product owner on 2026-12-24.
