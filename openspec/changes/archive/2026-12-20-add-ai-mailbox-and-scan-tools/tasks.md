## 1. Server
- [x] 1.1 `IntegrationServiceLocal`: getObservedDirectoryContent, removeObservedFile, assignObservedFile
- [x] 1.2 Tool definitions in `ServerToolDefinitions`, identical to the client
- [x] 1.3 `MailTools`: list_email_folders, move_email_to_folder
- [x] 1.4 `BeaTools`, `ScanTools`, shared `CaseFiling`; registered in `ServerToolExecutor`
- [x] 1.5 Event trigger context names the tools for the given ids

## 2. Client
- [x] 2.1 `ToolRegistry`: definitions, groups `mail` (extended), `bea`, `scans`, dispatch, summaries, created documents
- [x] 2.2 `BeaToolSupport`, `ScanToolSupport`, e-mail folder tools
- [x] 2.3 `AiScheduleEditorDialog`: suggested tools per event trigger

## 3. Shared and tests
- [x] 3.1 `FolderMatch` in j-lawyer-server-common
- [x] 3.2 Unit tests `FolderMatchTest`, `BeaScanToolsTest`; `ServerToolDefinitionsTest` checks client/server parity

## 4. Verification
- [x] 4.1 Run the unit tests
- [x] 4.2 Chat: load the groups, move an e-mail into a new subfolder, search/read/file/move a beA message, list/file/delete a scan
- [x] 4.3 Scheduled: "new e-mail" prompt files the mail and moves it to "Erledigt"; same for beA and scans
