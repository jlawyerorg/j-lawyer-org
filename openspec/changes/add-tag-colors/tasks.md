## 1. Server
- [ ] 1.1 Tests: setting and removing a color; renaming through REST v7 (option, list tag, list tag value) keeps it
- [ ] 1.2 Migration `V4_0_0_3__TagColors.sql` and field in `AppOptionGroupBean`
- [ ] 1.3 `setOptionGroupColor` in `SystemManagementRemote` (with JavaDoc), `SystemManagementLocal` and `SystemManagement`
- [ ] 1.4 Keep the color in the rename operations of `ConfigurationEndpointV7`

## 2. Display in the desktop client
- [ ] 2.1 Tests: text color and contrast for every palette color, opaque and tinted; unchanged appearance without a color
- [ ] 2.2 `TagToggleButton` and `MultiValueTag` with optional colors
- [ ] 2.3 Pass the colors on for cases, documents (single and multiple selection), contacts and the new case wizard

## 3. Configuration in the desktop client
- [ ] 3.1 Tests: palette without white; closing the picker without a choice changes nothing; color entry only for tag groups
- [ ] 3.2 Choose, show and remove the color in `OptionGroupConfigurationDialog` (`.java` and `.form`)
- [ ] 3.3 Choose, show and remove the color per value in `MultiValueTagConfigurationDialog` (`.java` and `.form`)
- [ ] 3.4 Keep the color when renaming in both dialogs

## 4. Verification
- [ ] 4.1 Automated: build and tests of the affected modules
- [ ] 4.2 Manual (maintainer): server starts on an existing database, existing tags look as before
- [ ] 4.3 Manual (maintainer): color a simple tag for cases, documents and contacts; check active and inactive
- [ ] 4.4 Manual (maintainer): color the values of a list tag; switch between values and to the empty entry
- [ ] 4.5 Manual (maintainer): select several documents with a partially assigned colored tag
- [ ] 4.6 Manual (maintainer): rename a colored tag, a list tag and a value in the desktop client and in the web client
- [ ] 4.7 Manual (maintainer): remove a color; close the picker without a choice
- [ ] 4.8 Manual (maintainer): setting a color without the role "Wertelisten bearbeiten" is rejected with a message
- [ ] 4.9 Manual (maintainer): the changed `.form` files open in the NetBeans GUI builder
