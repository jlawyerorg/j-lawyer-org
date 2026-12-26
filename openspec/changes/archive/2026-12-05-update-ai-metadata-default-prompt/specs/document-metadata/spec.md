## ADDED Requirements
### Requirement: AI Suggestions for Title and Keywords
The system SHALL suggest a document title or keywords with exactly one configurable assistant prompt per purpose. A custom assistant prompt of request type `chat` or `extract` MAY be flagged as the default for document titles and/or as the default for keywords. At most one prompt SHALL carry each flag. Clicking a suggestion button SHALL run the flagged prompt immediately, without asking the user to choose a prompt.

#### Scenario: Suggest title with one click
- **WHEN** a prompt is flagged as default for document titles
- **AND** the user clicks the AI button next to the document title
- **THEN** that prompt runs on the document text without showing a menu
- **AND** the suggested title is entered

#### Scenario: Flag moved to another prompt
- **WHEN** the administrator saves a prompt with the keywords flag
- **AND** another prompt carried that flag before
- **THEN** the flag is removed from the other prompt

#### Scenario: No default prompt
- **WHEN** no prompt is flagged for a purpose
- **THEN** the corresponding AI button is disabled
- **AND** its tooltip explains that no default prompt is configured

#### Scenario: Default prompts after update
- **WHEN** the database is migrated to the version introducing the flags
- **THEN** one default prompt for titles and one for keywords exist and carry the flags
