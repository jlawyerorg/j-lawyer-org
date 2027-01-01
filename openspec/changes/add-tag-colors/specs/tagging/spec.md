## ADDED Requirements
### Requirement: Tag Color Configuration
The desktop client SHALL allow assigning an optional color to each boolean tag and to each value of a multi-value tag, for cases, documents and contacts, in the respective configuration dialog. The color SHALL be chosen from a fixed palette that does not contain white, and the dialog SHALL show the assigned colors. Setting or removing a color SHALL require the role `writeOptionGroupRole`. Dialogs for other option groups SHALL NOT offer a color.

#### Scenario: Assign a color to a boolean tag
- **WHEN** an administrator chooses red for the case tag "Dringend"
- **THEN** the color SHALL be stored with the tag definition
- **AND** the dialog SHALL show the color next to "Dringend"

#### Scenario: Assign colors to the values of a multi-value tag
- **WHEN** an administrator chooses red for the value "Hoch" and green for the value "Niedrig" of the tag "Priorität"
- **THEN** each value SHALL keep its own color

#### Scenario: Remove a color
- **WHEN** an administrator resets the color of a tag or value
- **THEN** it SHALL be displayed as if it never had a color

#### Scenario: Close the color selection without a choice
- **WHEN** an administrator closes the color selection without choosing a color or resetting it
- **THEN** the assigned color SHALL remain unchanged

#### Scenario: Missing permission
- **WHEN** a user without the role `writeOptionGroupRole` tries to set a color
- **THEN** the server SHALL reject the change
- **AND** the client SHALL show an error message

#### Scenario: Other option groups
- **WHEN** an administrator opens the configuration dialog for salutations
- **THEN** no color selection SHALL be offered

### Requirement: Tag Color Display
The desktop client SHALL display enabled tags that can be set or removed on cases, documents and contacts in their assigned color. An active boolean tag SHALL use the color opaque, an inactive one the same color at 20 % opacity. A multi-value tag SHALL use the color of its selected value. The text SHALL have a contrast ratio of at least 4.5:1 to its background whenever an assigned color is used. Tags and values without a color, and disabled tags, SHALL keep their previous appearance.

#### Scenario: Active and inactive boolean tag
- **GIVEN** the document tag "Frist notieren" has the color orange
- **WHEN** a document carries the tag
- **THEN** the tag SHALL be shown in opaque orange
- **AND** for a document without the tag it SHALL be shown in orange at 20 % opacity

#### Scenario: Multi-value tag follows its value
- **GIVEN** the values "Hoch" and "Niedrig" of the tag "Priorität" are red and green
- **WHEN** a user changes the value from "Hoch" to "Niedrig"
- **THEN** the tag SHALL change from red to green

#### Scenario: Multi-value tag without a value
- **WHEN** the empty entry of a multi-value tag is selected
- **THEN** the tag SHALL be shown in the neutral appearance, regardless of the colors of its values

#### Scenario: Readable text
- **WHEN** a tag is shown in any color of the palette, active or inactive
- **THEN** the contrast ratio between text and background SHALL be at least 4.5:1

#### Scenario: Partially assigned tag in a multiple selection
- **WHEN** several documents are selected and only some of them carry a colored boolean tag
- **THEN** the tag SHALL be shown in its color at 20 % opacity with bold italic text

#### Scenario: No color assigned
- **WHEN** a tag or value has no color
- **THEN** it SHALL look as it did before colors were introduced

### Requirement: Tag Color Preservation on Rename
Renaming a boolean tag, a multi-value tag or a value of a multi-value tag SHALL keep the assigned colors, in the desktop client and through the REST API v7. The requests and responses of the REST API v7 SHALL remain unchanged.

#### Scenario: Rename in the desktop client
- **WHEN** an administrator renames the red tag "Dringend" to "Eilig"
- **THEN** "Eilig" SHALL be red

#### Scenario: Rename a multi-value tag via REST
- **WHEN** a client renames a multi-value tag with `POST /rest/v7/configuration/tags/multivalue/{entityType}/rename`
- **THEN** all values SHALL keep their colors

#### Scenario: Rename a single option or value via REST
- **WHEN** a client renames a boolean tag with `PUT /rest/v7/configuration/options/update` or a value with `POST /rest/v7/configuration/tags/multivalue/{entityType}/values/rename`
- **THEN** the renamed entry SHALL keep its color

## MODIFIED Requirements
### Requirement: Multi-Value Tag Configuration UI
A new `MultiValueTagConfigurationDialog` SHALL provide a master-detail layout for managing multi-value tags. Boolean tags SHALL be managed in the existing `OptionGroupConfigurationDialog`, not in this dialog. The left side (master) shows all multi-value tag names for the current entity type with add/rename/delete controls. The right side (detail) shows the values for the selected tag with add/rename/delete controls. Multi-value tag names MUST NOT collide with boolean tag names within the same entity type. The dialog SHALL be accessible via new menu items in the administration menu for case tags, document tags, and address tags.

#### Scenario: Create new multi-value tag and immediately add values
- **WHEN** an administrator clicks "add" on the left side and enters tag name "Priorität"
- **THEN** the system SHALL create an empty option group `archiveFile.tags.mv.Priorität`
- **AND** the tag SHALL appear in the left list and be auto-selected
- **AND** the right side SHALL be enabled so the user can immediately add values

#### Scenario: Add value to selected multi-value tag
- **WHEN** an administrator selects "Priorität" on the left and adds the value "Hoch" on the right
- **THEN** the system SHALL add a row to option group `archiveFile.tags.mv.Priorität` with value "Hoch"

#### Scenario: Rename multi-value tag name with user confirmation
- **WHEN** an administrator renames a multi-value tag from "Status" to "Verfahrensstand" on the left side
- **THEN** the system SHALL prompt "Sollen vorhandene Werte an Akten/Adressen/Dokumenten ebenfalls umbenannt werden?"
- **AND** if the user confirms, the system SHALL update `tagName` in all existing tag rows that reference the old name
- **AND** the option group SHALL be renamed from `*.tags.mv.Status` to `*.tags.mv.Verfahrensstand`

#### Scenario: Delete multi-value tag with user confirmation
- **WHEN** an administrator deletes the multi-value tag "Priorität" on the left side
- **THEN** the system SHALL prompt whether to remove existing tag rows with `tagName="Priorität"`
- **AND** if confirmed, the system SHALL delete those tag rows
- **AND** the option group `*.tags.mv.Priorität` SHALL be removed

#### Scenario: Rename value with user confirmation
- **WHEN** an administrator renames the value "Klage" to "Klage eingereicht" on the right side
- **THEN** the system SHALL prompt whether to update existing assignments
- **AND** if confirmed, the system SHALL update `tag_value` from "Klage" to "Klage eingereicht" in all matching tag rows

#### Scenario: Remove value with user confirmation
- **WHEN** an administrator removes the value "Niedrig" on the right side
- **THEN** the system SHALL prompt whether to remove existing tag rows with `tag_value="Niedrig"`
- **AND** if confirmed, the system SHALL delete those tag rows
- **AND** if declined, the tag rows SHALL remain with the orphaned value

#### Scenario: Add value preserves existing assignments
- **WHEN** an administrator adds a new value "Eilig" to the existing multi-value tag "Priorität"
- **THEN** the system SHALL add a row to option group `archiveFile.tags.mv.Priorität`
- **AND** existing assignments SHALL remain unchanged

#### Scenario: Right side disabled when no tag selected
- **WHEN** no multi-value tag is selected on the left side
- **THEN** the value list and controls on the right side SHALL be disabled
