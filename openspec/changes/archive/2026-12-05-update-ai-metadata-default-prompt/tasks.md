## 1. Data model
- [x] 1.1 Flyway migration: flag columns `default_doc_title` / `default_doc_keywords`, seed two default prompts
- [x] 1.2 Entity `AssistantPrompt`: new fields

## 2. Server
- [x] 2.1 `IntegrationService.addAssistantPrompt` / `updateAssistantPrompt`: keep each flag unique
- [x] 2.2 REST v8 `RestfulAssistantPromptV8`: expose flags

## 3. Client
- [x] 3.1 `AssistantPromptV2SetupDialog`: flag checkboxes, JSON export/import, reload after save
- [x] 3.2 `MetadataSuggester`: resolve flagged prompts, replace menu population
- [x] 3.3 `TitleEditor`, `KeywordsEditor`, `BulkSaveMetadataAllPanel`, `DocumentPropertiesDialog`: run directly on click
- [x] 3.4 Unit test for prompt resolution
