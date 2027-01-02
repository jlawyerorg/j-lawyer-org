/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileGroupsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileHistoryBean;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBean;
import com.jdimension.jlawyer.persistence.CaseAccountEntry;
import com.jdimension.jlawyer.persistence.CaseFolder;
import com.jdimension.jlawyer.persistence.CaseSyncSettings;
import com.jdimension.jlawyer.persistence.DocumentFolder;
import com.jdimension.jlawyer.persistence.DocumentFolderTemplate;
import com.jdimension.jlawyer.persistence.DocumentNameTemplate;
import com.jdimension.jlawyer.persistence.DocumentTagsBean;
import com.jdimension.jlawyer.persistence.Group;
import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.InvoicePool;
import com.jdimension.jlawyer.persistence.InvoicePosition;
import com.jdimension.jlawyer.persistence.InvoiceType;
import com.jdimension.jlawyer.persistence.Payment;
import com.jdimension.jlawyer.persistence.Timesheet;
import com.jdimension.jlawyer.persistence.TimesheetPosition;
import com.jdimension.jlawyer.pojo.ClaimLedgerTotals;
import com.jdimension.jlawyer.pojo.DataBucket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface ArchiveFileServiceLocal {

    public ArchiveFileDocumentsBean addDocument(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId) throws Exception;
    public ArchiveFileDocumentsBean addDocumentUnrestricted(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId) throws Exception;
    public ArchiveFileDocumentsBean addDocument(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId, DocumentMetadata metadata) throws Exception;
    public ArchiveFileDocumentsBean addDocumentUnrestricted(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId, DocumentMetadata metadata) throws Exception;
    public DocumentMetadata resolveCorrespondent(String caseId, int keyType, String key, String displayName, int direction) throws Exception;
    public DocumentMetadata resolveCorrespondentUnrestricted(String caseId, int keyType, String key, String displayName, int direction) throws Exception;
    public void markDocumentsSent(List<String> documentIds, int keyType, String key, String displayName, int additionalRecipients) throws Exception;
    public void markDocumentsSentUnrestricted(List<String> documentIds, int keyType, String key, String displayName, int additionalRecipients) throws Exception;
    public ArchiveFileDocumentsBean updateDocumentMetadata(String documentId, DocumentMetadata metadata) throws Exception;
    public List<ArchiveFileDocumentsBean> updateDocumentsMetadata(List<String> documentIds, DocumentMetadataPatch patch) throws Exception;
    public ArchiveFileDocumentsBean setDocumentParent(String documentId, String parentId) throws Exception;
    public List<String> getDocumentKeywordsForCase(String caseId) throws Exception;
    public HashMap<String, ArchiveFileDocumentsBean> copyDocumentsToCase(List<String> documentIds, String targetCaseId, String targetFolderId, HashMap<String, String> newFileNames) throws Exception;
    public HashMap<String, ArchiveFileDocumentsBean> moveDocumentsToCase(List<String> documentIds, String targetCaseId, String targetFolderId, HashMap<String, String> newFileNames) throws Exception;
    public ArchiveFileDocumentsBean addDocumentFromTemplate(String archiveFileId, String fileName, String letterHead, String templateFolder, String templateName, HashMap<String,Object> placeHolderValues, String dictateSign, String externalId) throws Exception;
    
    public ArchiveFileBean createArchiveFile(ArchiveFileBean dto) throws Exception;
    public void updateArchiveFile(ArchiveFileBean dto) throws Exception;
    public void removeArchiveFile(String id) throws Exception;

    public int getArchiveFileCount();
    public ArchiveFileBean getArchiveFile(String id) throws Exception;
    public ArrayList<String> getAllArchiveFileIds();

    /**
     * Returns one ACL-restricted, filtered, paginated page of cases for the current caller
     * (server-side pagination for the web-UI case list — OpenSpec change {@code add-web-client}).
     *
     * @param search   case-insensitive term over name/file number/reason/subject/lawyer, or null
     * @param archived {@code true}/{@code false} to filter by archived state, or {@code null} for both
     * @param responsible only cases with one of these users as lawyer or assistant, or null/empty for all
     * @param offset   0-based row offset
     * @param limit    page size (clamped server-side)
     */
    public List<ArchiveFileBean> getManagedCasesPage(String search, Boolean archived, Collection<String> responsible, int offset, int limit);

    /** Total cases matching {@link #getManagedCasesPage} for the current caller (ignores offset/limit). */
    public long countManagedCases(String search, Boolean archived, Collection<String> responsible);
    public Date getLastChangedForArchiveFile(String archiveFileKey);
    public ArrayList<String> getAllArchiveFileNumbers(boolean activeCasesOnly) throws Exception;
    public ArrayList<String> getAllArchiveFileNumbersUnrestricted(boolean activeCasesOnly) throws Exception;
    public ArchiveFileBean getArchiveFileByFileNumber(String fileNumber) throws Exception;
    public ArchiveFileBean getArchiveFileByFileNumberUnrestricted(String fileNumber) throws Exception;
    public java.util.Collection<Keyword> extractKeywordsFromText(String text) throws Exception;
    public ArrayList<String> getAllReferencedFileNumbers(int minChars, boolean activeCasesOnly) throws Exception;
    
    
    public int getDocumentCount();
    public Collection<ArchiveFileDocumentsBean> getDocuments(String archiveFileKey);
    public Collection<ArchiveFileDocumentsBean> getDocuments(String archiveFileKey, boolean deleted);
    public byte[] getDocumentContent(String id) throws Exception;
    public DocumentPreview getDocumentPreview(String id, String previewType) throws Exception;
    public DataBucket getDocumentContentBucket(String id) throws Exception;
    
    public ArchiveFileHistoryBean[] getHistoryForArchiveFile(String archiveFileKey, Date since) throws Exception;
    
    ArchiveFileBean getArchiveFileUnrestricted(String archiveFileKey);

    ArchiveFileHistoryBean[] getHistoryForArchiveFileUnrestricted(String archiveFileKey) throws Exception;

    public Collection<ArchiveFileTagsBean> getTags(String archiveFileId) throws Exception;
    public Collection<ArchiveFileTagsBean> getTagsUnrestricted(String archiveFileId) throws Exception;
    HashMap<String, ArrayList<ArchiveFileTagsBean>> getTags(List<String> archiveFileId) throws Exception;

    List<CaseLinkDTO> getCaseLinks(String archiveFileId) throws Exception;

    CaseLinkDTO linkCases(String archiveFileId, String otherArchiveFileId, String description) throws Exception;

    void updateCaseLinkDescription(String linkId, String description) throws Exception;

    void unlinkCases(String linkId) throws Exception;

    Collection getDocumentsUnrestricted(String archiveFileKey);

    byte[] getDocumentContentUnrestricted(String id) throws Exception;

    /** Document metadata without the per-case ACL — for the token-guarded WOPI host (in-browser Office editing). */
    ArchiveFileDocumentsBean getDocumentUnrestricted(String id) throws Exception;

    /**
     * Replaces a document's content WITHOUT the per-case ACL/lock check, recording {@code actingUser} as
     * the change author in the case history. ONLY for callers that authorised the operation out-of-band —
     * the token-guarded WOPI host (the access token was minted for {@code actingUser} after an ACL check).
     */
    boolean setDocumentContentUnrestricted(String id, byte[] content, String actingUser) throws Exception;

    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCase(String archiveFileKey);
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCase(String archiveFileKey, boolean includeCases);
    
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseUnrestricted(String archiveFileKey);
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseUnrestricted(String archiveFileKey, boolean includeCases);

    boolean doesDocumentExist(String caseId, String documentName);
    boolean doesDocumentExistUnrestricted(String caseId, String documentName);
    
    boolean doesDocumentExist(String id);

    ArchiveFileDocumentsBean getDocument(String id) throws Exception;
    String getNewDocumentName(String fileName, Date date, DocumentNameTemplate tpl) throws Exception;
    String getNewDocumentNameUnrestricted(String fileName, Date date, DocumentNameTemplate tpl) throws Exception;
    
    Collection<DocumentTagsBean> getDocumentTags(String documentId) throws Exception;
    HashMap<String, ArrayList<DocumentTagsBean>> getDocumentTags(List<String> documentId) throws Exception;
    
    public boolean renameDocument(String id, String newName) throws Exception;
    
    public void removeDocument(String id) throws Exception;
    
    public void removeDocumentInNewTx(String id) throws Exception;
    
    public boolean setDocumentContent(String id, byte[] content) throws Exception;

    ArchiveFileAddressesBean addAddressToCase(ArchiveFileAddressesBean address) throws Exception;

    ArchiveFileAddressesBean updateParty(String caseId, ArchiveFileAddressesBean party) throws Exception;

    void removeParty(String id) throws Exception;

    List<ArchiveFileGroupsBean> getAllowedGroups(String caseId) throws Exception;
    
    List<ArchiveFileGroupsBean> getAllowedGroups(ArchiveFileBean archiveFile);
    
    void updateAllowedGroups(String caseId, Collection<Group> allowedGroups) throws Exception;

    List<DocumentFolderTemplate> getAllFolderTemplates();

    void addFolderTemplate(DocumentFolderTemplate template) throws Exception;

    void removeFolderTemplate(String name);

    void updateFolderTemplate(DocumentFolderTemplate template);

    DocumentFolderTemplate getFolderTemplate(String name);

    DocumentFolder addFolderToTemplate(String templateName, DocumentFolder folder) throws Exception;
    
    ArchiveFileHistoryBean addHistory(String archiveFileId, ArchiveFileHistoryBean history) throws Exception;

    void removeFolderFromTemplate(String folderId) throws Exception;

    DocumentFolder renameFolderInTemplate(String folderId, String newName) throws Exception;

    void cloneFolderTemplate(String sourceTemplateName, String targetTemplateName) throws Exception;
    
    void moveDocumentsToFolder(Collection<String> documentIds, String folderId) throws Exception;
    
    CaseFolder applyFolderTemplate(String caseId, String templateName) throws Exception;

    CaseFolder applyFolderTemplateById(String id, String templateId) throws Exception;

    DocumentFolderTemplate getFolderTemplateById(String id);
    
    List<CaseFolder> getFolderHierarchy(String folderId);
    List<CaseFolder> getFolderHierarchyUnrestricted(String folderId);

    CaseFolder createCaseFolder(String parentId, String name) throws Exception;

    CaseFolder updateCaseFolder(CaseFolder folder) throws Exception;

    void deleteCaseFolder(String folderId) throws Exception;

    Collection<ArchiveFileDocumentsBean> getDocumentsBin();

    void removeDocumentFromBin(String docId) throws Exception;

    boolean restoreDocumentFromBin(String docId) throws Exception;

    void purgeDocumentBin() throws Exception;
    
    void enableCaseSync(List<String> caseIds, String principalId, boolean enabled) throws Exception;

    List<CaseSyncSettings> getCaseSyncs(String caseId);

    List<CaseSyncSettings> getCaseSyncsForUser(String principalId) throws Exception;
    
    Collection<ArchiveFileAddressesBean> getArchiveFileAddressesForAddress(String adressId);
    Collection<ArchiveFileAddressesBean> getArchiveFileAddressesForAddressUnrestricted(String adressId);
    
    void setTag(String archiveFileId, ArchiveFileTagsBean tag, boolean active) throws Exception;
    
    void setDocumentTag(String documentId, DocumentTagsBean tag, boolean active) throws Exception;
    void setDocumentTagUnrestricted(String documentId, DocumentTagsBean tag, boolean active) throws Exception;
    
    public ArchiveFileBean getCaseByExternalId(String extId) throws Exception;
    public ArchiveFileDocumentsBean getDocumentByExternalId(String extId) throws Exception;

    void updateDocumentExternalId(String id, String externalId) throws Exception;
    
    void addCaseHistory(String newHistoryId, ArchiveFileBean dto, String description);

    void addCaseHistory(String newHistoryId, ArchiveFileBean dto, String description, String principalId, Date changeDate);
    
    void renameTag(String fromName, String toName) throws Exception;

    void renameDocumentTag(String fromName, String toName) throws Exception;

    int renameCaseTagName(String oldName, String newName);
    int renameCaseTagValue(String tagName, String oldValue, String newValue);
    int deleteCaseTagsByNameAndValue(String tagName, String tagValue);
    int deleteCaseTagsByName(String tagName);
    int renameDocumentTagName(String oldName, String newName);
    int renameDocumentTagValue(String tagName, String oldValue, String newValue);
    int deleteDocumentTagsByNameAndValue(String tagName, String tagValue);
    int deleteDocumentTagsByName(String tagName);

    /**
     * Searches cases the caller may access, including archived ones. Unlike searchEnhanced, this also
     * finds a case by its full file number including the extension.
     *
     * @param query the search term
     * @return the matching cases, empty if the search term is empty
     */
    ArchiveFileBean[] searchSimple(String query);
    ArchiveFileBean[] searchEnhanced(String query, boolean withArchive, String[] tagName, String[] documentTagNames);
    ArchiveFileBean[] searchEnhanced(String query, boolean withArchive, String[] tagName, String[] documentTagNames, HashMap<String, String[]> caseTagValues, HashMap<String, String[]> documentTagValues);
    List<ArchiveFileBean> getTagged(String[] tagName, String[] docTagName, int limit);
    List<ArchiveFileBean> getTagged(String[] tagName, String[] docTagName, int limit, HashMap<String, String[]> caseTagValues, HashMap<String, String[]> documentTagValues);
    List<ArchiveFileDocumentsBean> getTaggedDocuments(java.lang.String[] docTagName, int limit);
    List<ArchiveFileDocumentsBean> getTaggedDocuments(java.lang.String[] docTagName, int limit, HashMap<String, String[]> documentTagValues);
    List<ArchiveFileAddressesBean> getArchiveFileAddressesByReference(String reference) throws Exception;

    boolean performOcr(String docId) throws Exception;
    
    List<Invoice> getInvoices(String caseId);
    List<Invoice> getInvoicesUnrestricted(String caseId);
    List<InvoicePosition> getInvoicePositions(String invoiceId) throws Exception;
    Invoice addInvoice(String caseId, InvoicePool invoicePool, InvoiceType invoiceType, String currency) throws Exception;
    Invoice updateInvoice(String caseId, Invoice invoice) throws Exception;
    Payment updatePayment(String caseId, Payment payment) throws Exception;
    Invoice updateInvoiceType(String caseId, Invoice invoice, InvoicePool invoicePool, InvoiceType invoiceType) throws Exception;
    List<Payment> getPayments(String caseId);
    Payment addPayment(String caseId, Payment payment) throws Exception;
    void removePayment(String paymentId) throws Exception;
    Payment copyPayment(String paymentId, String toCaseId) throws Exception;
    CaseAccountEntry addAccountEntry(String caseId, CaseAccountEntry accountEntry) throws Exception;
    InvoicePosition addInvoicePosition(String invoiceId, InvoicePosition position) throws Exception;
    InvoicePosition updateInvoicePosition(String invoiceId, InvoicePosition position) throws Exception;
    void removeInvoicePosition(String invoiceId, InvoicePosition position) throws Exception;
    void removeInvoice(String invoiceId) throws Exception;
    Invoice copyInvoice(String invoiceId, String toCaseId, InvoicePool invoicePool, boolean asCredit, boolean markAsCopy, Date periodFrom, Date periodTo, Date due) throws Exception;

    List<CaseAccountEntry> getAccountEntries(String caseId) throws Exception;
    List<CaseAccountEntry> getAccountEntriesUnrestricted(String caseId) throws Exception;

    /**
     * @param entryId ID of an account entry
     * @return the entry, or null if it does not exist
     * @throws Exception if the caller may not access the case of the entry
     */
    CaseAccountEntry getAccountEntry(String entryId) throws Exception;
    CaseAccountEntry updateAccountEntry(String caseId, CaseAccountEntry accountEntry) throws Exception;
    void removeAccountEntry(String entryId) throws Exception;

    // Timesheets
    List<Timesheet> getTimesheets(String caseId) throws Exception;
    List<Timesheet> getOpenTimesheets(String caseId) throws Exception;
    List<Timesheet> getOpenTimesheets() throws Exception;
    Timesheet getTimesheet(String timesheetId) throws Exception;
    List<TimesheetPosition> getTimesheetPositions(String timesheetId) throws Exception;
    List<TimesheetPosition> getOpenTimesheetPositions(String principal) throws Exception;
    List<TimesheetPosition> getLastTimesheetPositions(String caseId, String principal) throws Exception;
    TimesheetPosition timesheetPositionStart(String timesheetId, TimesheetPosition position) throws Exception;
    TimesheetPosition timesheetPositionStop(String timesheetId, TimesheetPosition position) throws Exception;
    TimesheetPosition timesheetPositionSave(String timesheetId, TimesheetPosition position) throws Exception;
    TimesheetPosition timesheetPositionAdd(String timesheetId, TimesheetPosition position) throws Exception;
    TimesheetPosition updateTimesheetPositionBilling(String timesheetId, TimesheetPosition position, String invoiceId) throws Exception;
    int hasOpenTimesheetPositions(String principal) throws Exception;
    void removeTimesheetPosition(String timesheetId, TimesheetPosition position) throws Exception;
    Timesheet addTimesheet(String caseId, Timesheet timesheet) throws Exception;
    Timesheet updateTimesheet(String caseId, Timesheet timesheet) throws Exception;
    void removeTimesheet(String timesheetId) throws Exception;

    String[] previewCaseNumbering(String pattern, int startFrom, int increment, boolean extension, String dividerMain, String dividerExt, boolean bPrefix, String prefix, boolean bSuffix, String suffix, boolean userAbbr, boolean groupAbbr) throws Exception;

    ClaimLedgerTotals calculateClaimLedgerTotals(String ledgerId, java.util.Date forDate) throws Exception;

    // used by the server-side AI tools (DocumentTools)
    ArchiveFileDocumentsBean addDocumentFromTemplate(String archiveFileId, String fileName, String letterHead, org.jlawyer.data.tree.GenericNode templateFolder, String templateName, HashMap<String,Object> placeHolderValues, String dictateSign, String externalId) throws Exception;

    // used by the REST API
    DataBucket loadHtmlCaseExport(String caseId) throws Exception;
    DataBucket loadHtmlCaseExport(List<String> caseIds) throws Exception;

}
