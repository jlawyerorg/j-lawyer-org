# Change: One configurable default prompt for AI title and keyword suggestions

## Why
The AI buttons that suggest a document title or keywords (document details, bulk save dialog, document properties) open a context menu listing every chat and extract prompt. Users have to pick a prompt each time, often without knowing which one fits. One click should run exactly one prompt, and the administrator should still be able to adjust that prompt.

## What Changes
- Two new flags on custom assistant prompts: "default for document title" and "default for keywords". At most one prompt can carry each flag. The server enforces this by clearing the flag on all other prompts when one is saved with it.
- A database migration adds the flag columns and seeds two default prompts (type `chat`, default model) that carry the flags.
- The prompt editor (`AssistantPromptV2SetupDialog`) shows both flags for the request types `chat` and `extract`. The flags are part of the JSON export and import.
- REST v8 `RestfulAssistantPromptV8` exposes the flags.
- The suggestion buttons run the flagged prompt directly, without a menu. Without a flagged prompt, the button is disabled and its tooltip says why.

## Impact
- Affected specs: `document-metadata`
- Affected code: `AssistantPrompt` (entity + Flyway migration), `IntegrationService`, `RestfulAssistantPromptV8`, `AssistantPromptV2SetupDialog`, `MetadataSuggester`, `TitleEditor`, `KeywordsEditor`, `BulkSaveMetadataAllPanel`, `DocumentPropertiesDialog`
