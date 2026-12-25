# calendar-document-links Specification

## Purpose
Optional n:m links between the calendar entries (follow-ups, deadlines, appointments) of a case and the documents of the same case, so that the relevant documents are at hand when an entry falls due. Covers creating and removing links, their lifecycle with trash, deletion and moves, the master-detail calendar tab of a case and the indicators wherever entries appear (issue #453).
## Requirements
### Requirement: Calendar Entry Document Links
The system SHALL allow a calendar entry of a case to be linked to any number of documents of the same case, and a document to be linked to any number of calendar entries of its case. Links SHALL be optional.

#### Scenario: Entry with several documents
- **WHEN** a user links two documents of the case to a deadline entry
- **THEN** the entry carries both links
- **AND** each document can be linked to further entries of the case, e.g. the pre-deadline

#### Scenario: Entry without documents
- **WHEN** an entry is created without selecting documents
- **THEN** the entry is stored without links and behaves exactly as before

#### Scenario: Document of another case is rejected
- **WHEN** a client asks to link an entry to a document that belongs to a different case
- **THEN** the server rejects the request with an error and stores no link

#### Scenario: Trashed document cannot be newly linked
- **WHEN** a client asks to link an entry to a document that is in the recycle bin
- **THEN** the server rejects the request with an error

#### Scenario: Link is created only once
- **WHEN** a document that is already linked to an entry is linked to it again
- **THEN** exactly one link exists afterwards and no error occurs

### Requirement: Link Authorization and Audit
Creating or removing links SHALL require the same permissions as editing the calendar entry, and reading links SHALL follow the case visibility rules. Each change to the links of an entry SHALL be recorded once in the case history.

#### Scenario: User without write access
- **WHEN** a user who may view but not edit the case attempts to change the links of an entry
- **THEN** the server rejects the request

#### Scenario: History entry
- **WHEN** a user links two documents to an entry
- **THEN** one case history entry is written that names the entry and both documents

#### Scenario: No creator notification for link changes
- **WHEN** a user other than the creator only adds or removes links of an entry
- **THEN** no creator notification is sent

#### Scenario: Entry change together with link change
- **WHEN** a user other than the creator changes the entry's date and its links in one save
- **THEN** the creator is notified about the entry change, as today

### Requirement: Linking While Creating or Editing an Entry
The dialogs for creating, editing and duplicating a calendar entry of a case SHALL let the user select linked documents from the documents of that case, and SHALL store the entry and its links in one operation.

#### Scenario: Select documents when creating an entry
- **WHEN** a user creates a follow-up entry in a case and selects three documents of the case in the document picker
- **THEN** the entry is created with links to these three documents

#### Scenario: Picker offers only case documents
- **WHEN** the document picker is opened in the entry dialog
- **THEN** it lists only documents of the entry's case that are not in the recycle bin

#### Scenario: Remove a link while editing
- **WHEN** a user removes one document from the selection in the edit dialog and saves
- **THEN** only that link is removed and the document itself is unchanged

### Requirement: Linking From the Document Context Menu
The context menu of the case document list SHALL offer "Neuer Kalendereintrag…" and "Mit Kalendereintrag verknüpfen…" for one or more selected documents.

#### Scenario: New entry with selected documents
- **WHEN** a user selects two documents and chooses "Neuer Kalendereintrag…"
- **THEN** the dialog for a new calendar entry opens with both documents preselected
- **AND** saving creates the entry with both links

#### Scenario: Add documents to an existing entry
- **WHEN** a user selects documents and chooses "Mit Kalendereintrag verknüpfen…"
- **THEN** a selection of the case's open entries is shown, loaded from the server and sorted by due date, latest first
- **AND** confirming adds the documents to the chosen entry and keeps its existing links

#### Scenario: Case without open entries
- **WHEN** the case has no open calendar entries
- **THEN** "Mit Kalendereintrag verknüpfen…" is disabled

### Requirement: Linked Calendar Entries in the Document Details
The "Details" tab of a single selected case document SHALL list, below the tags, the calendar entries of the case the document is linked with, sorted by due date with the latest first. Done entries SHALL be shown as done. Clicking an entry SHALL switch to the calendar tab of the case and select the entry. The list SHALL use the links loaded with the case and SHALL NOT need an additional server call.

#### Scenario: Document with linked entries
- **WHEN** a user selects a document that is linked with two calendar entries
- **THEN** the details tab lists both entries below the tags

#### Scenario: Open an entry from the document details
- **WHEN** the user clicks one of the listed entries
- **THEN** the calendar tab of the case opens with that entry selected

#### Scenario: Document without links
- **WHEN** a user selects a document that is not linked with any calendar entry
- **THEN** the section shows that there are no linked entries

### Requirement: Automatic Link When Creating a Document From a Template
When a document is created from a template and a follow-up or deadline is created in the same dialog, the created entry SHALL be linked to the new document.

#### Scenario: Template with follow-up
- **WHEN** a user creates a document from a template and chooses a follow-up in the same dialog
- **THEN** the follow-up entry is linked to the newly created document

#### Scenario: Template without follow-up
- **WHEN** a user creates a document from a template with the follow-up option set to none
- **THEN** no entry and no link is created

### Requirement: Link Lifecycle on Document Changes
Links SHALL survive moving a document to the recycle bin and SHALL be hidden while it is there. Permanently deleting a document SHALL remove its links but never the calendar entries. Moving a document to another case SHALL remove its links. Copies of documents SHALL NOT inherit links.

#### Scenario: Document moved to the recycle bin
- **WHEN** a linked document is moved to the recycle bin
- **THEN** the link remains stored
- **AND** the document is no longer shown as linked anywhere

#### Scenario: Document restored from the recycle bin
- **WHEN** that document is restored from the recycle bin
- **THEN** it is shown as linked to the entry again

#### Scenario: Document deleted permanently
- **WHEN** a linked document is deleted permanently, by emptying the recycle bin or deleting it from there
- **THEN** its links are removed
- **AND** the calendar entries remain unchanged

#### Scenario: Document moved to another case
- **WHEN** a linked document is moved to another case
- **THEN** its links are removed, including the link of the source document left in the source case's recycle bin
- **AND** the calendar entries remain unchanged

#### Scenario: Document copied
- **WHEN** a linked document is copied within the case or to another case
- **THEN** the copy has no links

### Requirement: Link Lifecycle on Calendar Entry Changes
Deleting a calendar entry SHALL delete the entry and its links but never the documents. Duplicating an entry SHALL copy its links, and the user can deselect them. Changing an entry's date SHALL keep its links. Moving an entry to another case SHALL remove its links after warning the user.

#### Scenario: Entry deleted
- **WHEN** a calendar entry with linked documents is deleted
- **THEN** the entry and its links are removed
- **AND** all documents remain in the case

#### Scenario: Entry duplicated
- **WHEN** a user duplicates an entry with two linked documents
- **THEN** the duplicate dialog preselects both documents
- **AND** saving creates the duplicate with the links that remain selected

#### Scenario: Entry postponed
- **WHEN** an entry with links is postponed to a later date
- **THEN** its links are unchanged

#### Scenario: Entry moved to another case
- **WHEN** a user moves an entry with links to another case
- **THEN** the client warns that the document links will be removed
- **AND** after confirmation the entry is moved without links

#### Scenario: Entry marked as done
- **WHEN** an entry with links is marked as done
- **THEN** its links are kept and still shown

### Requirement: Case Calendar Master-Detail View
The calendar tab of a case SHALL present the entry table as the master and a detail panel for the selected entry below it. The detail panel SHALL show all fields of the entry, including the complete multi-line description, and the list of linked documents. It SHALL allow editing all attributes that the edit dialog allows editing, and SHALL store them only on explicit save. The divider position SHALL be persisted per user.

#### Scenario: Selecting an entry
- **WHEN** a user selects an entry in the calendar table of a case
- **THEN** the detail panel shows its type, summary, dates, location, calendar, assignee, creator, status and the full description with line breaks
- **AND** it lists the linked documents that are not in the recycle bin

#### Scenario: Editing an entry in the detail panel
- **WHEN** a user changes summary, dates, times, location, assignee, calendar, reminder, description or status in the detail panel and clicks "Speichern"
- **THEN** the entry is stored with the same validation and conflict check as in the edit dialog
- **AND** the calendar table and all other views show the changed entry

#### Scenario: "bearbeiten" in the case calendar tab
- **WHEN** a user chooses "bearbeiten" in the context menu of the calendar table of a case, or double-clicks an entry
- **THEN** no edit dialog is opened; the entry is shown in the detail panel and the keyboard focus moves to its summary field
- **AND** if several entries are selected, only the first one stays selected
- **AND** if the detail panel is collapsed, the divider is moved so that it becomes visible

#### Scenario: Unsaved changes when selecting another entry
- **WHEN** a user has unsaved changes in the detail panel and selects another entry
- **THEN** the client asks whether to save the changes, and saves or discards them according to the answer

#### Scenario: Read-only case
- **WHEN** the case is read-only or archived
- **THEN** the fields of the detail panel cannot be edited and links cannot be changed

#### Scenario: No selection
- **WHEN** no entry is selected
- **THEN** the detail panel is empty and its actions are disabled

#### Scenario: Divider position restored
- **WHEN** a user moves the divider and later opens another case
- **THEN** the calendar tab uses the stored divider position

### Requirement: Acting on Linked Documents via the Document List
The calendar detail panel SHALL NOT offer actions on the linked documents themselves. It SHALL offer "In Akte zeigen", which switches to the case document tab, sets the calendar entry filter to the entry and preselects the linked documents, so that all regular document actions are available there unchanged. The detail panel SHALL additionally allow adding and removing links. Acting on linked documents SHALL NOT change the status of the entry.

#### Scenario: Send linked documents via beA as PDF
- **WHEN** a user selects a deadline entry with two linked documents and chooses "In Akte zeigen"
- **THEN** the document tab shows only these two documents, with both selected
- **AND** the user can send them with the existing context-menu action "beA" → "als PDF senden"

#### Scenario: Partial selection in the detail panel
- **WHEN** a user selects one of three linked documents in the detail panel and chooses "In Akte zeigen"
- **THEN** the document tab shows all three linked documents, with only the selected one preselected

#### Scenario: Double-click on a linked document
- **WHEN** a user double-clicks a linked document in the detail panel
- **THEN** the client behaves as for "In Akte zeigen" with that document preselected

#### Scenario: No document actions in the detail panel
- **WHEN** the detail panel shows an entry with linked documents
- **THEN** it offers no send, print or open action of its own
- **AND** the existing document action code is used unchanged from the document list

#### Scenario: Entry stays open after sending
- **WHEN** linked documents were sent successfully from the document list
- **THEN** the calendar entry keeps its status

### Requirement: Unchanged Payloads of Existing Calls
Existing server calls that return documents SHALL NOT include calendar entries, and existing calls that return calendar entries SHALL NOT include documents. Link data SHALL be transferred only by the new link calls and the new response fields, and SHALL never include document content.

#### Scenario: Loading the documents of a case
- **WHEN** a client loads the documents of a case with the existing document calls
- **THEN** the response is identical to the response before this change

#### Scenario: Loading the calendar entries of a case
- **WHEN** a client loads the calendar entries of a case with the existing calendar calls
- **THEN** the response contains no document data

#### Scenario: Opening a case
- **WHEN** a case is opened in the desktop client
- **THEN** the links of all its entries are loaded with one additional server call

### Requirement: Linked Document Indicator
Wherever calendar entries are listed, namely the case calendar table, the desktop panels for due entries, the cross-case calendar overview and the reminder notification dialog, an entry with at least one linked document that is not in the recycle bin SHALL show a paperclip indicator. Its tooltip SHALL name the linked documents. Outside the case, activating the indicator SHALL open the case on its calendar tab with the entry selected.

#### Scenario: Indicator in the desktop panel
- **WHEN** a due follow-up with two linked documents is shown in the desktop panel
- **THEN** a paperclip icon is shown, and its tooltip lists both document names

#### Scenario: Many linked documents
- **WHEN** an entry has more than 10 linked documents
- **THEN** the tooltip lists 10 names followed by the number of remaining documents

#### Scenario: Click in the reminder dialog
- **WHEN** a user clicks the paperclip of an entry in the reminder notification dialog
- **THEN** the case opens on the calendar tab with that entry selected and its linked documents listed in the detail panel

#### Scenario: Only trashed documents
- **WHEN** all linked documents of an entry are in the recycle bin
- **THEN** no indicator is shown

#### Scenario: No per-entry server round trips
- **WHEN** a desktop panel shows 50 due entries
- **THEN** the client determines the links of all entries with one server call

### Requirement: Linked Documents in Cloud Calendar Descriptions
When a calendar entry is synchronised to a cloud calendar, the event description SHALL contain a block "Dokumente:" listing the names of the linked documents that are not in the recycle bin. If there are none, the block SHALL be omitted.

#### Scenario: Entry with links is synchronised
- **WHEN** an entry with two linked documents is pushed to a Nextcloud calendar
- **THEN** the event description ends with "Dokumente:" followed by one line per document name

#### Scenario: Link change triggers synchronisation
- **WHEN** the links of a synchronised entry change
- **THEN** the cloud event is updated with the new document block

