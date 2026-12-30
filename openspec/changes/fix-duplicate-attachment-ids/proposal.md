# Change: Fix duplicate attachment filename handling

## Why
When an IMAP message contains multiple attachments with the same filename, opening or saving any of them always returns the content of the first attachment. This is because the IMAP `attachmentId` is set to the filename (not a unique identifier), and the client looks up attachments by name only.

## What Changes
- Server: Generate unique positional `attachmentId` values for IMAP attachments (index-based instead of filename-based)
- Server: Keep accepting the filename as `attachmentId` when downloading an IMAP attachment, so existing callers of REST v7 continue to work
- Client: Track attachments in the UI by `attachmentId`/index instead of by display name, so duplicate filenames resolve to the correct attachment content

## Impact
- Affected specs: `email-client`, `email-rest-api`
- Affected code:
  - `j-lawyer-server/j-lawyer-server-ejb/src/main/java/com/jdimension/jlawyer/services/EmailService.java` (IMAP attachment ID generation and lookup)
  - `j-lawyer-server-api/src/main/java/com/jdimension/jlawyer/services/EmailServiceRemote.java` (JavaDoc only)
  - `j-lawyer-server/j-lawyer-io/src/main/java/org/jlawyer/io/rest/v7/EmailEndpointV7.java` (JavaDoc only)
  - `j-lawyer-server-common/src/main/java/com/jdimension/jlawyer/email/AttachmentInfo.java`, `CommonMailUtils.java` (attachment enumeration also provides the MIME part)
  - `j-lawyer-client/src/main/java/com/jdimension/jlawyer/client/mail/MailContentUI.java` (attachment list model and all consumer actions)
  - `j-lawyer-client/src/main/java/com/jdimension/jlawyer/client/mail/EmailUtils.java` (index-based attachment retrieval for local EML and Outlook MSG)
  - `j-lawyer-client/src/main/java/com/jdimension/jlawyer/client/utils/AttachmentListCellRenderer.java` (renders the new list entries)
  - `j-lawyer-client/src/main/java/com/jdimension/jlawyer/client/utils/EmailToPDFConverter.java` (attachments with identical names are all included in the PDF)
- Compatibility: the type and the field `attachmentId` in REST v7 are unchanged, only its value differs for IMAP mailboxes. No database change.
