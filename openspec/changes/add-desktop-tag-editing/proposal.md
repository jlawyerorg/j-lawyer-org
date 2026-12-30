# Change: Edit case and document tags directly on the desktop

## Why
Tags are shown on the desktop but can only be changed after opening the case (#3215). Working through
a list of tagged cases or documents therefore takes several steps per entry.

## What Changes
- Clicking the tag line of a desktop entry opens a menu with all available tags, the active ones checked.
  A click on an item sets or removes the tag immediately, without confirmation. The menu stays open until
  the user clicks elsewhere.
- Case tags and document tags are kept apart by the entry: a case entry edits the tags of the case, a
  document entry edits the tags of the document. The first line of the menu names what is being edited.
- Available in "Nach Etikett" (cases and documents), "Zuletzt geändert" and the case headers of the due
  entries (cases). The compact view of the due entries, which is the default, shows no tags and stays that way.
- Entries without tags show an outlined tag icon, so that a first tag can be added.
- After the menu is closed, "Nach Etikett" is reloaded if something was changed. Until then the entry stays
  in place, so that an accidental click can be undone.
- Users without write permission for cases, and archived cases, keep the display without a menu.

## Impact
- Affected specs: `desktop-panel`
- Affected code (all in `j-lawyer-client`):
  - `client/desktop/TaggedEntryPanelTransparent`, `LastChangedEntryPanelTransparent`, `CaseGroupHeaderPanel`
    (`.java` and `.form`): click on the tag line
  - `client/desktop/TaggedTimerTask`, `DesktopPanel`: reload after a change, keeping tab and scroll position
  - `ui/tagging`: new shared tag menu
  - `ui/folders/DocumentEntryPanel`: uses the shared menu instead of its own copy
- No change to the database, EJB remote interfaces, REST API or permissions. `setTag` and `setDocumentTag`
  already exist and check the role and the case groups on the server.
