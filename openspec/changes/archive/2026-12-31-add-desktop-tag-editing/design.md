## Context
The document list of a case already has a tag menu that stays open (`DocumentEntryPanel.showTagsPopup`,
`StayOpenCheckBoxMenuItem`). The issue asks for the same on the desktop and for a proposal on how to edit
case tags and document tags separately.

## Goals / Non-Goals
- Goals: set and remove tags on the desktop with one click each; no doubt whether a case or a document is changed
- Non-Goals: tags of the case on a document entry, contact tags, editing several entries at once, the web client,
  the global search dialog

## Decisions
- **The entry decides what is edited.** The tag line already shows case tags on case entries and document tags on
  document entries. The menu edits exactly the tags shown there and starts with a disabled title line, "Etiketten
  der Akte <Aktenzeichen>" or "Etiketten des Dokuments <Name>".
  - Alternative: one menu with two sections. Rejected: long menus, and a wrong click changes the wrong object.
  - Alternative: a second icon for the case tags on document entries. Possible later; it needs an additional
    query for the case tags and more space per entry.
- **Current tags are loaded when the menu opens**, in the background. The desktop does not refresh while it is
  active, so the displayed tags can be outdated.
- **List tags** ("Name: Wert") have at most one value. Choosing another value replaces the current one, choosing
  the active one removes the tag.
- **Tags that are set but no longer configured** are listed as well, so that they can be removed.
- **Reload after closing the menu, not per click.** A reload replaces the entry the menu belongs to. It runs only
  if a tag was changed, and keeps the selected tab and the scroll position. The tag line itself is updated after
  every click, also on other desktop entries of the same case or document.
- **Archived cases are read-only**, as in the case view.
- **The compact due view stays without tags.** It hides them to save space; a tag icon there would undo that.
- **One shared menu** for desktop and document list, so that the rules for list tags exist only once.

## Risks / Trade-offs
- Every click writes a case history entry and fires the tag-changed event, which can start scheduled Ingo prompts.
  This is the same as in the case view; undoing an accidental click does not take the event back.
- `TaggedTimerTask` drops a reload while another one is running → the reload after closing the menu must be
  repeated in that case.

## Open Questions
- Should the compact due view also get a tag icon? Proposed: no.
