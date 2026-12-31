## ADDED Requirements
### Requirement: Tag Editing on Desktop Entries
The desktop SHALL let users with write permission for cases set and remove tags directly on the entries of
"Nach Etikett" and "Zuletzt geändert" and on the case headers of the due entries. Clicking the tag line of an entry
SHALL open a menu that lists the available tags in alphabetical order, list tags as "name: value", with the active
tags checked according to the current state on the server. Active tags that are no longer configured SHALL be listed
as well. Clicking an item SHALL set or remove the tag immediately and without confirmation. The menu SHALL stay open
until the user clicks elsewhere. Entries without tags SHALL show an outlined tag icon that opens the menu. For
archived cases and for users without write permission the tags SHALL be displayed without a menu. The compact view of
the due entries SHALL continue to show no tags and SHALL offer no menu.

#### Scenario: Remove a tag
- **WHEN** a user clicks the tag line of a case entry and clicks the checked item "Dringend"
- **THEN** the tag is removed from the case without confirmation
- **AND** the menu stays open and the tag line no longer shows "Dringend"

#### Scenario: Add the first tag
- **WHEN** a user clicks the outlined tag icon of an entry without tags and clicks "Dringend"
- **THEN** the tag is set and shown in the tag line

#### Scenario: Change a list tag
- **WHEN** "Verfahrensstand: Beratung" is active and the user clicks "Verfahrensstand: Verhandlung"
- **THEN** the value is replaced and only "Verfahrensstand: Verhandlung" is checked

#### Scenario: Server rejects the change
- **WHEN** setting or removing a tag fails
- **THEN** an error message is shown and the item returns to its previous state

#### Scenario: Archived case or missing permission
- **WHEN** the case is archived or the user has no write permission for cases
- **THEN** clicking the tag line does not open a menu

#### Scenario: Compact view of the due entries
- **WHEN** the compact view of the due entries is active
- **THEN** the case headers show neither tags nor a tag icon

### Requirement: Separate Editing of Case and Document Tags
The tag menu of a desktop entry SHALL edit only the kind of tags shown on that entry: tags of the case on case
entries, tags of the document on document entries. The first line of the menu SHALL name the case or document being
edited.

#### Scenario: Document entry
- **WHEN** a user opens the tag menu of a document entry in "Nach Etikett"
- **THEN** the title line names the document and only document tags are listed
- **AND** changes do not affect the tags of the case

#### Scenario: Case entry
- **WHEN** a user opens the tag menu of a case entry
- **THEN** the title line names the case and only case tags are listed

### Requirement: Tagged Entries Reload After Tag Changes
The desktop SHALL reload "Nach Etikett" once after a desktop tag menu in which tags were changed has been closed,
keeping the selected tab and the scroll position. While the menu is open the entries SHALL stay in place.

#### Scenario: Entry no longer matches the filter
- **WHEN** "Nach Etikett" is filtered by "Dringend" and the user removes this tag from an entry
- **THEN** the entry stays visible while the menu is open
- **AND** it disappears after the menu has been closed

#### Scenario: Menu closed without changes
- **WHEN** a user closes the tag menu without having changed a tag
- **THEN** no reload takes place
