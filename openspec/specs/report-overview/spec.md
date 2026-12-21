# report-overview Specification

## Purpose
The desktop report overview ("Auswertungen"): category tile grid, search, recently used reports and the presentation of reports the user may not run.
## Requirements
### Requirement: Report overview as category tile grid
The desktop report overview ("Auswertungen") SHALL present the reports grouped by category, each category as a section with its own symbol and accent colour, and the reports of a category as tiles in a grid whose column count follows the available width (one to four columns). The categories SHALL appear in a fixed order with "Meine Auswertungen" first; within a category, reports SHALL be ordered by sequence and name. A click anywhere on a tile SHALL open the report in a new tab and select that tab.

#### Scenario: Categories in fixed order
- **WHEN** the user opens the report overview
- **THEN** the category "Meine Auswertungen" is shown first, followed by the other known categories in their defined order
- **AND** each report is shown as a tile with name, description and chips for its kinds of result (table, chart, special view)

#### Scenario: Width changes
- **WHEN** the window gets narrower or wider
- **THEN** the grid uses fewer or more columns and no description is cut off

### Requirement: Report search
The report overview SHALL provide a search field that filters the tiles while typing, matching name, description and category case-insensitively. Categories without matching reports SHALL be hidden; if no report matches, a hint SHALL be shown. The header SHALL show the number of reports and categories, and the number of matches while a search is active.

#### Scenario: Search narrows the overview
- **WHEN** the user types "Rechnung"
- **THEN** only reports whose name, description or category contains "rechnung" are shown, and the header reads "<matches> von <total> Auswertungen"

#### Scenario: No match
- **WHEN** the search text matches no report
- **THEN** the overview shows "Keine Auswertung gefunden"

### Requirement: Recently used reports
The report overview SHALL show up to five recently opened reports of the current user in a section "Zuletzt genutzt" above the categories, most recent first. The list SHALL be stored in the user settings (key `client.reports.recent`), so that it follows the user across workstations. Reports that no longer exist or that the user may not run SHALL be omitted. The section SHALL be hidden while a search is active.

#### Scenario: Report becomes recent
- **WHEN** the user opens "Meine offenen Rechnungen"
- **THEN** it is shown first in "Zuletzt genutzt", also after restarting the client on another workstation

### Requirement: Locked reports
Reports whose effective privilege is confidential SHALL be shown pale with a chip "vertraulich" to users without the confidential report role. A click on such a tile SHALL show a hint about the required privilege instead of invoking the report.

#### Scenario: User without confidential role
- **WHEN** a user without the confidential report role clicks the tile "Ergebnis pro Akte"
- **THEN** a hint explains that the report requires the privilege "vertrauliche Auswertungen" and no report tab is opened

