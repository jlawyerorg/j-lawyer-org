## 1. Shared tag menu (`ui/tagging`)
- [x] 1.1 Tests: menu entries from configured, list and no longer configured tags; sorting; mapping of a click to tag name, value and active state
- [x] 1.2 Tag menu with title line that stays open, sets or removes the tag per click and resets the item if the server call fails
- [x] 1.3 Use it in `DocumentEntryPanel`, behaviour unchanged

## 2. Desktop entries
- [x] 2.1 `TaggedEntryPanelTransparent`: menu for case or document tags (`.java` and `.form`)
- [x] 2.2 `LastChangedEntryPanelTransparent` and `CaseGroupHeaderPanel`: menu for case tags (`.java` and `.form`)
- [x] 2.3 Outlined tag icon without tags; no menu for archived cases and without write permission
- [x] 2.4 Load the current tags in the background when the menu opens
- [x] 2.5 Update the tag line of all desktop entries of the same case or document after a change

## 3. Reload
- [x] 3.1 Reload "Nach Etikett" once after the menu was closed with changes, also if a reload is already running
- [x] 3.2 Keep the selected tab and the scroll position

## 4. Verification
- [x] 4.1 Automated: build and tests of `j-lawyer-client`
- [ ] 4.2 Manual (maintainer): set and remove a tag on a case and on a document in "Nach Etikett"; the menu stays open and the entry disappears after closing when it no longer matches the filter
- [ ] 4.3 Manual (maintainer): change and remove a list tag
- [ ] 4.4 Manual (maintainer): first tag for an entry without tags in "Zuletzt geändert" and in the due entries (compact view off); no tag icon in the compact view
- [ ] 4.5 Manual (maintainer): no menu for an archived case and for a user without write permission
- [ ] 4.6 Manual (maintainer): tag menu in the document list of a case works as before
- [ ] 4.7 Manual (maintainer): the changed `.form` files open in the NetBeans GUI builder
- [ ] 4.8 Manual (maintainer): in a scrolled tag tab of "Nach Etikett", change a tag and close the menu: same tab and same position
- [ ] 4.9 Manual (maintainer): press refresh in "Nach Etikett" and immediately change a tag: the list is up to date afterwards
- [ ] 4.10 Manual (maintainer): change a tag of a case shown in several panels: all of them show the new tags, the compact due view shows none
- [ ] 4.11 Manual (maintainer): change a tag in "Nach Etikett", close the menu and switch to another tab at once: the chosen tab stays selected
