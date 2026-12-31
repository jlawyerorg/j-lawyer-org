# desktop-panel Specification

## Purpose
TBD - created by archiving change add-desktop-panel-customization. Update Purpose after archive.
## Requirements
### Requirement: Configurable Grid Layout
Users SHALL be able to configure the DesktopPanel layout as a grid with 1-2 rows and 1-3 columns (maximum 2x3).

#### Scenario: User selects grid dimensions
- **WHEN** user opens the layout configuration dialog
- **THEN** user can select the number of rows (1-2) and columns (1-3)
- **AND** the grid preview updates to show the selected dimensions

#### Scenario: Grid layout is applied
- **WHEN** user confirms the grid configuration
- **THEN** the DesktopPanel rebuilds with the new grid structure
- **AND** panels are arranged according to their assigned positions

### Requirement: Panel-to-Cell Assignment
Users SHALL be able to assign each of the three panels (Last Changed, Due, Tagged) to specific grid cells.

#### Scenario: User assigns panel to cell
- **WHEN** user selects a panel in the configuration dialog
- **AND** user selects a target cell in the grid
- **THEN** the panel is assigned to that cell
- **AND** the preview updates to show the new assignment

#### Scenario: Cell already occupied
- **WHEN** user assigns a panel to a cell that already contains another panel
- **THEN** the existing panel is displaced (unassigned or moved)
- **AND** user is informed of the change

### Requirement: Panel Spanning
Users SHALL be able to configure panels to span multiple contiguous cells (row span and/or column span).

#### Scenario: User configures row span
- **WHEN** user sets a panel's row span to 2 in a 2-row grid
- **THEN** the panel occupies both rows in its column
- **AND** other panels cannot be assigned to the spanned cells

#### Scenario: User configures column span
- **WHEN** user sets a panel's column span to 2 in a multi-column grid
- **THEN** the panel occupies multiple columns in its row
- **AND** the layout adjusts to accommodate the spanning

#### Scenario: Invalid spanning prevented
- **WHEN** user attempts to set spanning that exceeds grid bounds
- **THEN** the spanning is limited to available cells
- **AND** user is informed of the constraint

### Requirement: Mouse-Resizable Cells
Grid cells SHALL be resizable by dragging the borders between cells with the mouse.

#### Scenario: User resizes cells horizontally
- **WHEN** user drags the vertical divider between two columns
- **THEN** the columns resize proportionally
- **AND** the new proportions are persisted locally

#### Scenario: User resizes cells vertically
- **WHEN** user drags the horizontal divider between two rows
- **THEN** the rows resize proportionally
- **AND** the new proportions are persisted locally

#### Scenario: Resize proportions persist across sessions
- **WHEN** user closes and reopens the application
- **THEN** the cell proportions are restored to their last saved state

### Requirement: Section Visibility Toggle
Users SHALL be able to show or hide each of the three panels independently.

#### Scenario: User hides a section via context menu
- **WHEN** user right-clicks on the DesktopPanel
- **THEN** a context menu appears with visibility toggles for each section
- **AND** user can toggle visibility without opening the configuration dialog

#### Scenario: User hides a section via dialog
- **WHEN** user unchecks a panel's visibility in the configuration dialog
- **THEN** the panel is excluded from the grid layout
- **AND** remaining panels fill the available space

#### Scenario: Prevent hiding all sections
- **WHEN** user attempts to hide the last visible section
- **THEN** the action is prevented
- **AND** an informative message is displayed

#### Scenario: Hidden sections excluded from grid
- **WHEN** one or more sections are hidden
- **THEN** only visible sections are included in the grid
- **AND** the grid adjusts to show only the visible panels

### Requirement: Layout Presets
The system SHALL provide predefined layout presets for common configurations, accessible both from the configuration dialog and directly from the context menu.

#### Scenario: User selects a preset from dialog
- **WHEN** user selects a preset from the dropdown in the configuration dialog
- **THEN** the grid dimensions and panel positions are set according to the preset
- **AND** the preview updates immediately

#### Scenario: User selects a preset from context menu
- **WHEN** user right-clicks on the DesktopPanel
- **AND** user opens the "Layout-Vorlage" submenu
- **AND** user clicks on a preset
- **THEN** the preset is applied immediately without opening the dialog

#### Scenario: Available presets
- **WHEN** user opens the preset dropdown or context menu submenu
- **THEN** the following presets are available:
  - Classic (2x2, Last Changed spanning left column)
  - Horizontal (1x3, three columns side by side)
  - Vertical (3x1, three rows stacked)
  - Focus Due (2x2, Due spanning right column)
  - Focus Last Changed (2x2, Last Changed spanning top row)
  - Compact (1x1, tabbed view)

### Requirement: Configuration Dialog with Live Preview
The configuration dialog SHALL provide an "Apply" button for live preview of changes without closing the dialog.

#### Scenario: User previews changes with Apply
- **WHEN** user modifies settings in the configuration dialog
- **AND** user clicks the "Apply" button
- **THEN** the changes are applied to the DesktopPanel immediately
- **AND** the dialog remains open for further adjustments

#### Scenario: User cancels changes
- **WHEN** user clicks "Cancel" in the configuration dialog
- **THEN** all changes (including those applied via "Apply") are reverted
- **AND** the layout returns to its state before the dialog was opened

#### Scenario: User confirms changes
- **WHEN** user clicks "OK" in the configuration dialog
- **THEN** the current settings are saved to UserSettings
- **AND** the dialog closes

### Requirement: Empty Grid Cells
Empty grid cells (cells without assigned panels) SHALL be displayed as blank space without visual placeholders.

#### Scenario: Grid has unassigned cells
- **WHEN** the grid configuration has fewer panels than cells
- **THEN** unassigned cells appear as empty space
- **AND** adjacent SplitPane dividers remain draggable

### Requirement: Compact/Tabbed Mode
When grid is configured as 1x1, visible panels SHALL be displayed as tabs in a JTabbedPane.

#### Scenario: User selects 1x1 grid
- **WHEN** user configures grid as 1 row and 1 column
- **THEN** all visible panels are displayed as tabs
- **AND** user can switch between panels by clicking tabs

#### Scenario: Tab order matches panel order
- **WHEN** panels are displayed as tabs
- **THEN** tabs appear in order: Last Changed, Due, Tagged (if visible)

### Requirement: Configuration Persistence in UserSettings
Grid configuration (dimensions, panel positions, visibility) SHALL be stored in UserSettings (server-side) and synchronized across devices.

#### Scenario: Settings sync across devices
- **WHEN** user configures layout on device A
- **AND** user logs in on device B
- **THEN** the same grid configuration is applied on device B

#### Scenario: Settings persist across sessions
- **WHEN** user logs out and logs back in
- **THEN** the grid configuration is restored

### Requirement: Resize Proportions in ClientSettings
Cell resize proportions SHALL be stored as percentages (0.0-1.0) in ClientSettings (local, device-specific).

#### Scenario: Proportions adapt to screen size
- **WHEN** user sets a divider at 50% on a large screen
- **AND** user moves to a smaller screen
- **THEN** the divider remains at 50% (adapts to new screen size)

#### Scenario: Different devices can have different proportions
- **WHEN** user adjusts proportions on device A
- **AND** user logs in on device B
- **THEN** device B uses its own stored proportions (or defaults if none)

### Requirement: UserSettings Keys
The system SHALL provide the following UserSettings keys for DesktopPanel configuration:

- `client.desktop.grid.rows` (int, 1-2, default: 2)
- `client.desktop.grid.cols` (int, 1-3, default: 2)
- `client.desktop.panel.layout` (JSON string with panel positions)
- `client.desktop.section.lastchanged.visible` (boolean, default: true)
- `client.desktop.section.due.visible` (boolean, default: true)
- `client.desktop.section.tagged.visible` (boolean, default: true)

#### Scenario: Default configuration
- **WHEN** a user has no configuration stored
- **THEN** the CLASSIC preset is applied (2x2 grid, all panels visible)

### Requirement: Outstanding Invoice Amounts Panel
The desktop SHALL offer a panel "Ausstehende Rechnungsbeträge" in addition to "Offene Rechnungen".
It SHALL show, for invoices with an open status and a turnover-relevant invoice type of cases
visible to the user, one card for invoices not yet due and one for due or overdue invoices, each
with the number of invoices and the sum of the amounts still outstanding. The outstanding amount
of an invoice SHALL be its gross total minus the payments booked against it in the case account.
Invoices with no outstanding amount SHALL be neither counted nor summed. The panel SHALL be
hidden by default and SHALL be available in the context menu visibility toggles and in the
layout configuration dialog.

#### Scenario: Partially paid invoice
- **WHEN** an open invoice of 1,000.00 EUR gross has payments of 600.00 EUR booked against it
- **THEN** the panel counts the invoice and adds 400.00 EUR to the matching card
- **AND** the panel "Offene Rechnungen" still shows the gross total of 1,000.00 EUR

#### Scenario: Fully paid invoice with open status
- **WHEN** the payments booked against an open invoice reach or exceed its gross total
- **THEN** the invoice is neither counted nor summed in the panel

#### Scenario: Panel hidden by default
- **WHEN** a user starts the client for the first time after the panel was introduced
- **THEN** the panel is hidden and the existing layout is unchanged

### Requirement: Invoice Panels Load Only While Visible
The invoice panels "Offene Rechnungen" and "Ausstehende Rechnungsbeträge" SHALL query the server
in their periodic refresh only while they are visible. When the user makes such a panel visible
and it has not loaded data yet, it SHALL load its data immediately. The refresh button SHALL
always load.

#### Scenario: Hidden panel
- **WHEN** an invoice panel is hidden and its periodic refresh is due
- **THEN** no server query is made

#### Scenario: Panel switched on
- **WHEN** the user makes an invoice panel visible that has not loaded data yet
- **THEN** its data is loaded immediately instead of at the next periodic refresh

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

