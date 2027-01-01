## ADDED Requirements
### Requirement: Tag Definition Storage
Definitions of boolean and multi-value tags for cases, documents and contacts SHALL be stored in their own entity with name, kind, sort value and, for boolean tags, an optional color. The values of a multi-value tag SHALL be stored with an optional color each. Tag definitions SHALL NOT be stored in `server_options`. Assigned tags SHALL continue to refer to definitions by name.

#### Scenario: Update of an existing installation
- **WHEN** the server starts for the first time with the new version
- **THEN** all existing definitions and values SHALL be available with unchanged names
- **AND** they SHALL have no color and sort values that result in the previous order
- **AND** the migrated entries SHALL no longer exist in `server_options`

#### Scenario: Tag subscriptions survive the update
- **GIVEN** a user has subscribed to the case tag "Dringend" and to "Priorität: Hoch" on the desktop
- **WHEN** the installation is updated
- **THEN** both subscriptions SHALL still be active without any action by the user

#### Scenario: Conflicting definitions in existing data
- **WHEN** existing data contains the same boolean tag twice, or a boolean tag with the name of a multi-value tag
- **THEN** the migration SHALL complete with one definition per name, preferring the multi-value tag

#### Scenario: Rename together with the assigned tags
- **WHEN** an administrator renames a tag and confirms that assigned tags are renamed as well
- **THEN** definition and assigned tags SHALL be changed together or not at all
- **AND** color and position SHALL be kept

#### Scenario: History when renaming an assigned boolean tag
- **WHEN** an administrator renames a boolean case or document tag together with the assigned tags
- **THEN** every affected case SHALL get a history entry with the old and the new name

#### Scenario: Import of an existing tag
- **WHEN** a configuration import contains the tag "dringend" and "Dringend" exists, as a boolean or multi-value tag
- **THEN** the import SHALL report it as existing and continue

#### Scenario: No new tags in server options
- **WHEN** a caller tries to create an option in the option group `document.tags` through `SystemManagement`
- **THEN** the server SHALL reject it

### Requirement: Tag Color
Boolean tags and the values of multi-value tags MAY have a color, chosen from a fixed palette without white. In the desktop client, in the tag areas of cases, documents, contacts and the new case wizard, an active boolean tag SHALL use its color opaque and an inactive one the same color at 20 % opacity. A multi-value tag SHALL use the color of its selected value. Text, check mark and arrow SHALL have a contrast ratio of at least 4.5:1 to an assigned color. Without a color, and when disabled, tags SHALL keep their previous appearance.

#### Scenario: Active and inactive boolean tag
- **GIVEN** the document tag "Frist notieren" is orange
- **WHEN** a document carries the tag
- **THEN** it SHALL be shown in opaque orange
- **AND** for a document without the tag it SHALL be shown in orange at 20 % opacity

#### Scenario: Multi-value tag follows its value
- **GIVEN** the values "Hoch" and "Niedrig" of the tag "Priorität" are red and green
- **WHEN** a user changes the value from "Hoch" to "Niedrig"
- **THEN** the tag SHALL change from red to green

#### Scenario: Multi-value tag without a selected value
- **WHEN** no value of a multi-value tag is selected
- **THEN** the tag SHALL be shown with the neutral white background, regardless of the colors of its values

### Requirement: REST API v7 Compatibility of Tag Definitions
The operations of the REST API v7 that read or change tag definitions, both the generic option group operations for `archiveFile.tags`, `document.tags`, `address.tags` and `{prefix}.tags.mv.{name}` and the multi-value tag operations, SHALL keep their paths, requests, responses and required roles.

#### Scenario: Read boolean tags as option group
- **WHEN** a client requests `GET /rest/v7/configuration/optiongroups/archiveFile.tags`
- **THEN** the response SHALL contain all boolean case tags with `id`, `optionGroup` and `value`, and the IDs SHALL be the ones from before the update

#### Scenario: List option groups
- **WHEN** a client requests `GET /rest/v7/configuration/optiongroups/list`
- **THEN** the option groups of tags SHALL be contained as before

#### Scenario: Rename through REST
- **WHEN** a client renames a tag or value through the REST API v7
- **THEN** color and position SHALL be kept

### Requirement: REST API v8 for Tag Definitions
The REST API v8 SHALL provide operations below `/rest/v8/configuration/tags/{entityType}` (`case`, `document`, `address`) to read, create, change, move and delete tag definitions and to create, change and delete the values of multi-value tags, including colors. Sort values SHALL NOT be exposed. Reading SHALL be open to every authenticated user; creating, changing and moving SHALL require `createOptionGroupRole`, deleting `deleteOptionGroupRole`. Assigned tags SHALL only be changed on request, which SHALL require `adminRole`.

#### Scenario: Read definitions in display order
- **WHEN** a client requests `GET /rest/v8/configuration/tags/case`
- **THEN** the response SHALL contain all case tags, multi-value tags first, each kind in its configured order
- **AND** each entry SHALL contain its ID, name, kind, color and values

#### Scenario: Change a tag without touching assigned tags
- **WHEN** a client renames a tag without requesting that assigned tags are changed
- **THEN** only the definition SHALL be renamed

#### Scenario: Move a tag
- **WHEN** a client requests `POST /rest/v8/configuration/tags/case/{id}/move?direction=up`
- **THEN** the tag SHALL change places with the preceding tag of its kind
- **AND** the response SHALL contain all case tags in the new order

#### Scenario: Unknown tag
- **WHEN** a client changes or deletes a tag with an unknown ID
- **THEN** the response SHALL have the status 404

#### Scenario: Name already in use
- **WHEN** a client creates a tag with a name that exists for the entity type
- **THEN** the server SHALL reject it with an error naming the tag

### Requirement: Tags in the Web Client
The web client SHALL show the labels of cases, documents and contacts in the order defined by kind and sort value, and in their assigned colors with a contrast ratio of at least 4.5:1 for the text, in the light and the dark theme. Multi-value labels SHALL use the color of the selected value and stay neutral without one. Boolean labels SHALL be shown only when set. The settings of the web client SHALL allow changing the color of boolean labels and of values, and the order of boolean and of multi-value labels with up and down buttons.

#### Scenario: Labels of a case
- **GIVEN** the boolean tags "Dringend" (red) and after it "Archiviert" (no color) are set on a case, and the multi-value tag "Verfahrensstand" is defined
- **WHEN** the case is opened in the web client
- **THEN** "Verfahrensstand" SHALL appear first, then "Dringend" in red, then "Archiviert" in the default look

#### Scenario: Add a label
- **WHEN** a user opens the selection for adding a label
- **THEN** the labels not yet set SHALL be offered in the configured order

#### Scenario: Change the order in the settings
- **WHEN** an administrator moves a tag up or down in the web client
- **THEN** the desktop client SHALL use the new order after its next start

## MODIFIED Requirements
### Requirement: Multi-Value Tag Definition
The system SHALL support defining multi-value (dropdown) tags for cases, documents and contacts. A multi-value tag is a tag definition with a name, a sort value and a list of selectable values, each stored as its own entry. Multi-value tag names MUST NOT collide with boolean tag names within the same entity type.

#### Scenario: Define a case multi-value tag
- **WHEN** an administrator creates the case tag "Verfahrensstand" with the values `Beratung`, `Klage eingereicht`, `Verhandlung`, `Abgeschlossen`
- **THEN** the multi-value tag "Verfahrensstand" SHALL be available for cases with four selectable values

#### Scenario: Define a document multi-value tag
- **WHEN** an administrator creates the document tag "Dokumentstatus" with the values `Entwurf`, `Geprüft`, `Final`
- **THEN** the multi-value tag "Dokumentstatus" SHALL be available for documents with three selectable values

#### Scenario: Define a contact multi-value tag
- **WHEN** an administrator creates the contact tag "Mandantenstatus" with the values `Interessent`, `Aktiv`, `Ehemalig`
- **THEN** the multi-value tag "Mandantenstatus" SHALL be available for contacts with three selectable values

#### Scenario: Existing value containing special characters
- **WHEN** existing data contains a value `Klage, Berufung` (containing a comma)
- **THEN** it SHALL be kept and appear as one selectable entry in the dropdown

#### Scenario: Reject duplicate tag name across boolean and multi-value
- **WHEN** an administrator attempts to create a multi-value tag with a name that already exists as a boolean tag in the same entity type
- **THEN** the system SHALL reject the definition with a validation error

### Requirement: Multi-Value Tag Configuration UI
The `MultiValueTagConfigurationDialog` SHALL provide a master-detail layout for managing multi-value tags. Boolean tags SHALL be managed in a separate dialog with name, color and up/down buttons. The left side (master) shows all multi-value tag names for the current entity type in display order with add/rename/delete controls and up/down buttons. Neither dialog SHALL show sort values. The right side (detail) shows the values for the selected tag with add/rename/delete controls and an optional color per value. Multi-value tag names MUST NOT collide with boolean tag names within the same entity type. The dialog SHALL be accessible via new menu items in the administration menu for case tags, document tags, and address tags.

#### Scenario: Create new multi-value tag and immediately add values
- **WHEN** an administrator clicks "add" on the left side and enters tag name "Priorität"
- **THEN** the system SHALL create the multi-value tag "Priorität" for cases without values
- **AND** the tag SHALL appear in the left list and be auto-selected
- **AND** the right side SHALL be enabled so the user can immediately add values

#### Scenario: Add value to selected multi-value tag
- **WHEN** an administrator selects "Priorität" on the left and adds the value "Hoch" on the right
- **THEN** the system SHALL add the value "Hoch" to the tag "Priorität"

#### Scenario: Rename multi-value tag name with user confirmation
- **WHEN** an administrator renames a multi-value tag from "Status" to "Verfahrensstand" on the left side
- **THEN** the system SHALL prompt "Sollen vorhandene Werte an Akten/Adressen/Dokumenten ebenfalls umbenannt werden?"
- **AND** if the user confirms, the system SHALL update `tagName` in all existing tag rows that reference the old name
- **AND** the definition SHALL be renamed and keep its values, colors and position

#### Scenario: Delete multi-value tag with user confirmation
- **WHEN** an administrator deletes the multi-value tag "Priorität" on the left side
- **THEN** the system SHALL prompt whether to remove existing tag rows with `tagName="Priorität"`
- **AND** if confirmed, the system SHALL delete those tag rows
- **AND** the definition of "Priorität" and its values SHALL be removed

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
- **THEN** the system SHALL add the value to the tag "Priorität"
- **AND** existing assignments SHALL remain unchanged

#### Scenario: Right side disabled when no tag selected
- **WHEN** no multi-value tag is selected on the left side
- **THEN** the value list and controls on the right side SHALL be disabled

#### Scenario: Change the order
- **GIVEN** the list shows "Verfahrensstand", "Aktentyp", "Priorität"
- **WHEN** an administrator selects "Priorität" and clicks "up" twice
- **THEN** the list SHALL show "Priorität", "Verfahrensstand", "Aktentyp"
- **AND** "Priorität" SHALL stay selected and "up" SHALL be disabled

#### Scenario: Assign and remove a color
- **WHEN** an administrator chooses red for the value "Hoch" and later removes the color
- **THEN** the value SHALL first be marked red in the dialog and afterwards have no color

#### Scenario: Cancel the color selection
- **WHEN** an administrator cancels the color selection
- **THEN** the assigned color SHALL remain unchanged

### Requirement: Tag Sort Order
Every boolean tag and every multi-value tag SHALL have a sort value, which is maintained by the server and not visible to users; the values of a multi-value tag SHALL NOT have one and are sorted alphabetically. The tag areas of cases, documents, contacts and the new case wizard, and the tag menus, SHALL show multi-value tags first, by sort value, then boolean tags, by sort value. Equal sort values SHALL be ordered by name. Assigned tags without a definition SHALL come last, by name. Tag filter popup menus and text-only tag lists SHALL be sorted alphabetically by display text.

#### Scenario: Multi-value tags before boolean tags
- **GIVEN** the boolean tags "Dringend" (10) and "Archiviert" (20) and the multi-value tags "Verfahrensstand" (10) and "Aktentyp" (20)
- **WHEN** the tags of a case are shown
- **THEN** they SHALL appear in the order "Verfahrensstand", "Aktentyp", "Dringend", "Archiviert"

#### Scenario: Equal sort values
- **GIVEN** the boolean tags "Dringend" and "Archiviert" both have the sort value 10
- **WHEN** the tags of a case are shown
- **THEN** "Archiviert" SHALL appear before "Dringend"

#### Scenario: Moving a tag
- **GIVEN** the boolean tags "Dringend", "Archiviert" and "Wiedervorlage" in this order, two of them with equal sort values
- **WHEN** an administrator moves "Wiedervorlage" up
- **THEN** the order SHALL be "Dringend", "Wiedervorlage", "Archiviert"
- **AND** multi-value tags SHALL keep their order and stay before the boolean tags

#### Scenario: Moving beyond the end
- **WHEN** the first tag of a kind is moved up or the last one down
- **THEN** the order SHALL remain unchanged

#### Scenario: New tag
- **WHEN** an administrator creates a boolean tag and the highest sort value of the boolean tags is 40
- **THEN** it SHALL get the sort value 50

#### Scenario: Assigned tag without a definition
- **WHEN** a case carries a tag whose definition was deleted
- **THEN** the tag SHALL be shown after all defined tags

#### Scenario: Filter popup sorts entries alphabetically by display text
- **GIVEN** boolean tags "Dringend", "Archiviert" and a multi-value tag "Verfahrensstand" with values "Beratung", "Klage eingereicht"
- **WHEN** the tag filter popup is opened
- **THEN** the entries SHALL appear in order: "Archiviert", "Dringend", "Verfahrensstand: Beratung", "Verfahrensstand: Klage eingereicht"

#### Scenario: Multi-value tag values group naturally by shared prefix
- **GIVEN** a multi-value tag "Priorität" with values "Hoch", "Mittel", "Niedrig"
- **WHEN** the tag filter popup is opened
- **THEN** the three entries "Priorität: Hoch", "Priorität: Mittel", "Priorität: Niedrig" SHALL appear consecutively in the sorted list

### Requirement: Client Startup Caching of Multi-Value Tag Definitions
During client startup, the `SplashThread` SHALL load all tag definitions, boolean and multi-value, for cases, documents and contacts and cache them for use by tag areas, tag menus and filter popup menus. After a change in a configuration dialog the cache of this client SHALL be updated.

#### Scenario: Client loads tag definitions at startup
- **WHEN** the client starts and `SplashThread` runs
- **THEN** the tag definitions of all three entity types SHALL be loaded with names, values, colors and sort values
- **AND** the results SHALL be cached for use throughout the client session

#### Scenario: Tag panel uses cached definitions
- **WHEN** a user opens a case and the tag panel is rendered
- **THEN** tag definitions SHALL be read from the startup cache
- **AND** no additional server call SHALL be needed to discover tag names or values

#### Scenario: Change in a configuration dialog
- **WHEN** an administrator changes the color or position of a tag and then opens a case
- **THEN** the tag SHALL be shown with the new color and in the new position
