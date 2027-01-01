# Change: Configurable colors for tags

## Why
All active tags look the same: simple tags are green, list tags are blue. With many tags on a case, document or
contact, the important ones cannot be told apart at a glance (#69).

## What Changes
- **Simple tags:** each tag can be given a color in its configuration dialog (cases, documents, contacts). An active
  tag uses the color opaque, an inactive tag uses the same color at 20 % opacity.
- **List tags:** each *value* can be given a color. The tag shows the color of its selected value. Without a selected
  value it stays neutral, because there is no value whose color could be shown.
- The color is chosen from a fixed palette, the one used for document highlights without white. The text color (black or
  white) is derived from the background, so that the contrast is always at least 4.5:1.
- Tags and values without a color look exactly as they do today. No color is assigned automatically.
- Renaming a tag or value keeps its color, in the desktop client and through the existing REST v7 operations, which
  the web client uses.

## Impact
- Affected specs: `tagging`
- **Database migration:** one nullable column `color` on `server_options`
- **EJB remote interface:** one new method on `SystemManagementRemote`; existing methods unchanged
- **REST API v7:** paths, requests and responses unchanged; renaming now carries the color over
- Affected code:
  - `j-lawyer-server-entities`: `AppOptionGroupBean`, migration
  - `j-lawyer-server-api`, `j-lawyer-server-ejb`: `SystemManagement` (`Remote`, `Local`)
  - `j-lawyer-io`: `ConfigurationEndpointV7`
  - `j-lawyer-client`: `OptionGroupConfigurationDialog`, `MultiValueTagConfigurationDialog`, `HighlightPicker`,
    `TagToggleButton`, `MultiValueTag` and the places creating them (`ArchiveFileDetailLoadAction`,
    `ArchiveFilePanel`, `AddressPanel`, `NewCaseStep`)
