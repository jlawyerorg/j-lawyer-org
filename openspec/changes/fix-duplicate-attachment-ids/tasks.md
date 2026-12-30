## 1. Server: Unique IMAP attachmentId (`EmailService`)
- [x] 1.1 `extractAttachments()`: set `attachmentId` to `String.valueOf(result.size())` (calendar part and regular part)
- [x] 1.2 `extractAttachmentsMetadata()`: same change
- [x] 1.3 Add code comment noting that both methods must use identical traversal order
- [x] 1.4 `imapGetSingleAttachment()`: look up by positional ID first, then by attachment name (existing REST v7 callers)
- [x] 1.5 Describe the accepted IDs in the JavaDoc of `EmailServiceRemote.getAttachmentContent` and `EmailEndpointV7.getAttachment`

## 2. Client: AttachmentListEntry wrapper
- [x] 2.1 Create `AttachmentListEntry` with `displayName`, `attachmentId`, `index`, and `toString()` returning `displayName`; support it in `AttachmentListCellRenderer`
- [x] 2.2 Fill the list with `AttachmentListEntry` objects in `setMessageServerBased`, `setMessageImpl` and `setOutlookMessageImpl`
- [x] 2.3 Load server-based content from the message and `attachmentId` stored in the entry, replacing the lookup by name in `loadSingleAttachmentContent`

## 3. Client: Update consumer sites in `MailContentUI`
- [x] 3.1 Double-click open handler `lstAttachmentsMouseClicked`, including a distinct document identifier per attachment
- [x] 3.2 Save-as-file handler `mnuSaveAsFileActionPerformed`
- [x] 3.3 Save-to-case handler `mnuSearchSaveActionPerformed`
- [x] 3.4 ICS calendar handling `detectAndShowIcsAttachment`
- [x] 3.5 Remove-attachment handler `mnuRemoveItemActionPerformed` and `EmailUtils.removeAttachmentsFromMessage`

## 4. Client: Local EML index-based retrieval
- [x] 4.1 `CommonMailUtils.getAttachmentInfo`: record the MIME part in `AttachmentInfo`
- [x] 4.2 Add `EmailUtils.getAttachmentBytes(int index, MessageContainer)`

## 5. Client: Outlook MSG index-based retrieval
- [x] 5.1 Add `EmailUtils.getOutlookAttachmentList`, keeping attachments with identical names, and use it in `MailContentUI`

## 6. Verification
- [x] 6.1 Automated: IMAP extraction with identical and unique filenames, inline CID image, ICS; lookup by index and by filename
- [x] 6.2 Automated: local EML retrieval and removal by index, Outlook MSG with identical filenames
- [ ] 6.3 Manual: open, save as file and save to case with identical filenames from an IMAP mailbox, from an .eml and from a .msg in a case
- [ ] 6.4 Manual: inline CID images are not listed, calendar invitations are still recognised
