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

import com.google.i18n.phonenumbers.PhoneNumberMatch;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.jdimension.jlawyer.documents.DocumentHierarchy;
import com.jdimension.jlawyer.documents.DocumentKeywords;
import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.documents.LibreOfficeAccess;
import com.jdimension.jlawyer.documents.PreviewGenerator;
import com.jdimension.jlawyer.events.CaseCreatedEvent;
import com.jdimension.jlawyer.events.CaseRemovedEvent;
import com.jdimension.jlawyer.events.CaseTagChangedEvent;
import com.jdimension.jlawyer.events.CaseUpdatedEvent;
import com.jdimension.jlawyer.events.DocumentCreatedEvent;
import com.jdimension.jlawyer.events.PdfPreviewGenerationRequest;
import com.jdimension.jlawyer.events.DocumentRemovedEvent;
import com.jdimension.jlawyer.events.DocumentTagChangedEvent;
import com.jdimension.jlawyer.events.DocumentUpdatedEvent;
import com.jdimension.jlawyer.export.AdvancedHtmlExport;
import com.jdimension.jlawyer.persistence.*;
import com.jdimension.jlawyer.persistence.utils.JDBCUtils;
import com.jdimension.jlawyer.persistence.utils.StringGenerator;
import com.jdimension.jlawyer.pojo.ClaimComponentBalance;
import com.jdimension.jlawyer.pojo.ClaimLedgerTotals;
import com.jdimension.jlawyer.pojo.ContinuingInterest;
import com.jdimension.jlawyer.pojo.DebtorBalance;
import com.jdimension.jlawyer.pojo.DataBucket;
import com.jdimension.jlawyer.server.services.settings.ServerSettingsKeys;
import com.jdimension.jlawyer.server.utils.CaseNumberGenerator;
import com.jdimension.jlawyer.server.utils.FileNameGenerator;
import com.jdimension.jlawyer.server.utils.InvalidSchemaPatternException;
import com.jdimension.jlawyer.server.utils.SecurityUtils;
import com.jdimension.jlawyer.server.utils.ServerFileUtils;
import com.jdimension.jlawyer.server.utils.ServerStringUtils;
import com.jdimension.jlawyer.server.utils.StringUtils;
import com.jdimension.jlawyer.stirlingpdf.StirlingPdfAPI;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import javax.annotation.Resource;
import javax.annotation.security.RolesAllowed;
import javax.ejb.EJB;
import javax.ejb.EJBException;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import static javax.ejb.TransactionAttributeType.NOT_SUPPORTED;
import static javax.ejb.TransactionAttributeType.REQUIRES_NEW;
import javax.enterprise.event.Event;
import javax.inject.Inject;
import javax.jms.JMSConnectionFactory;
import javax.jms.JMSContext;
import javax.jms.ObjectMessage;
import org.apache.log4j.Logger;
import org.jlawyer.data.tree.GenericNode;
import org.jlawyer.data.tree.TreeNodeUtils;
import org.jlawyer.databucket.DataBucketUtils;
import org.jlawyer.search.SearchIndexRequest;
import org.jlawyer.utils.ocr.OcrUtils;

/**
 *
 * @author jens
 */
@Stateless
//@SecurityDomain("j-lawyer-security")
public class ArchiveFileService implements ArchiveFileServiceRemote, ArchiveFileServiceLocal {

    private static final Logger log = Logger.getLogger(ArchiveFileService.class.getName());

    private static final String MSG_MISSINGPRIVILEGE_CASE = "Keine Berechtigung für diese Akte";
    private static final String MSG_MISSING_INVOICE = "Rechnung kann nicht gefunden werden";
    private static final String MSG_MISSING_LEDGER = "Forderungskonto kann nicht gefunden werden";
    private static final String MSG_MISSING_PAYMENT = "Zahlung kann nicht gefunden werden";
    private static final String MSG_MISSING_TIMESHEET = "Zeiterfassungsprojekt kann nicht gefunden werden";
    private static final String MSG_MISSING_TIMESHEETPOS = "Zeiterfassungsposition kann nicht gefunden werden";

    // column sizes of the payments table - values exceeding them would fail the flush and
    // roll back the entire call instead of just losing the surplus characters
    private static final int MAXLEN_PAYMENT_NAME = 250;
    private static final int MAXLEN_PAYMENT_DESCRIPTION = 160;
    private static final int MAXLEN_PAYMENT_REASON = 160;

    @Resource
    private SessionContext context;
    @EJB
    private AiScheduleServiceLocal aiScheduleService;
    @EJB
    private ArchiveFileBeanFacadeLocal archiveFileFacade;
    @EJB
    private ArchiveFileAddressesBeanFacadeLocal archiveFileAddressesFacade;
    @EJB
    private ArchiveFileReviewsBeanFacadeLocal archiveFileReviewsFacade;
    @EJB
    private ArchiveFileTagsBeanFacadeLocal archiveFileTagsFacade;
    @EJB
    private CaseLinkFacadeLocal caseLinkFacade;
    @EJB
    private AppUserBeanFacadeLocal userFacade;
    @EJB
    private DocumentTagsBeanFacadeLocal documentTagsFacade;
    @EJB
    private ArchiveFileDocumentsBeanFacadeLocal archiveFileDocumentsFacade;
    @EJB
    private ArchiveFileHistoryBeanFacadeLocal archiveFileHistoryFacade;
    @EJB
    private AddressBeanFacadeLocal addressFacade;
    @EJB
    private ArchiveFileGroupsBeanFacadeLocal caseGroupsFacade;
    @EJB
    private ServerSettingsBeanFacadeLocal settingsFacade;
    @EJB
    private SecurityServiceLocal securityFacade;
    @EJB
    private SystemManagementLocal sysFacade;
    @EJB
    private DocumentFolderTemplateFacadeLocal folderTemplateFacade;
    @EJB
    private DocumentFolderFacadeLocal folderFacade;
    @EJB
    private CaseFolderFacadeLocal caseFolderFacade;
    @EJB
    private CaseFolderSettingsFacadeLocal caseFolderSettingsFacade;
    @EJB
    private CalendarServiceLocal calendarFacade;
    @EJB
    private CaseSyncSettingsFacadeLocal caseSyncFacade;
    @EJB
    private FormsServiceLocal formsFacade;
    @EJB
    private InvoiceFacadeLocal invoicesFacade;
    @EJB
    private ClaimLedgerFacadeLocal claimLedgersFacade;
    @EJB
    private ClaimComponentFacadeLocal claimComponentsFacade;
    @EJB
    private ClaimLedgerEntryFacadeLocal claimLedgerEntriesFacade;
    @EJB
    private InterestRuleFacadeLocal claimComponentInterestRuleFacade;
    @EJB
    private BaseInterestFacadeLocal baseInterestFacade;
    @EJB
    private ClaimLedgerServiceLocal claimLedgerService;

    @EJB
    private PaymentFacadeLocal paymentsFacade;
    @EJB
    private InvoicePositionFacadeLocal invoicePositionsFacade;
    @EJB
    private InvoicePoolFacadeLocal invoicesPoolsFacade;
    @EJB
    private InvoiceTypeFacadeLocal invoicesTypesFacade;
    @EJB
    private InvoiceServiceLocal invoiceService;
    @EJB
    private TimesheetFacadeLocal timesheetFacade;
    @EJB
    private TimesheetPositionFacadeLocal timesheetPositionsFacade;
    @EJB
    private TimesheetPositionTemplateFacadeLocal timesheetPositionTemplateFacade;
    @EJB
    private TimesheetAllowedPositionTplFacadeLocal timesheetAllowedTemplatesFacade;
    @EJB
    private CaseAccountEntryFacadeLocal accountEntries;
    @EJB
    private DocumentTagRuleFacadeLocal documentTagRuleFacade;

    // custom hooks support
    @Inject
    Event<CaseCreatedEvent> newCaseEvent;
    @Inject
    Event<CaseRemovedEvent> removedCaseEvent;
    @Inject
    Event<CaseUpdatedEvent> updatedCaseEvent;
    @Inject
    Event<DocumentCreatedEvent> newDocumentEvent;
    @Inject
    Event<DocumentRemovedEvent> removedDocumentEvent;
    @Inject
    Event<DocumentUpdatedEvent> updatedDocumentEvent;
    @Inject
    Event<CaseTagChangedEvent> caseTagChangedEvent;
    @Inject
    Event<DocumentTagChangedEvent> docTagChangedEvent;
    @Inject
    Event<PdfPreviewGenerationRequest> pdfPreviewEvent;

    @Inject
    @JMSConnectionFactory("java:/JmsXA")
    private JMSContext jmsContext;

    @Resource(lookup = "java:/jms/queue/searchIndexProcessorQueue")
    private javax.jms.Queue searchIndexQueue;

    private long lastSearchIndexSkipCheck = -1;
    private boolean skipSearchIndex = false;

    /**
     * Matches the file number with common separator characters removed against a search term that has been
     * normalized the same way (see {@link #normalizedFileNumberWildcard(String, String)}), so that e.g. a search for
     * "1826" finds the case with file number "018/26".
     */
    private static final String SQL_COND_FILENUMBER_NORMALIZED = "replace(replace(replace(replace(replace(ucase(fileNumber),'/',''),'-',''),'.',''),' ',''),'_','') like ?";
    private static final String PS_SEARCHENHANCED_2 = "select distinct(t1.id) from (select id from cases where ucase(name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + " union select archiveFileKey as id from case_contacts where ucase(reference) like ?) t1";
    private static final String PS_SEARCHENHANCED_4 = "select distinct(t1.id) from (select id from cases where (ucase(name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + ") and archived=0 union select cc.archiveFileKey as id from case_contacts cc, cases c where ucase(reference) like ? and cc.archiveFileKey=c.id and c.archived=0) t1";

    @Override
    @RolesAllowed({"loginRole"})
    public int getArchiveFileCount() {
        JDBCUtils utils = new JDBCUtils();
        try {
            return utils.getRowCount("cases");
        } catch (Exception ex) {
            throw new EJBException("Error getting number of archive files", ex);
        }
    }

    private String getExtension(String userAbbr, String groupAbbr) throws Exception {

        ServerSettingsBean s = this.settingsFacade.find("jlawyer.server.numbering.ext.enabled");
        if (s == null) {
            return "";
        }
        boolean extension = false;
        try {
            extension = Boolean.parseBoolean(s.getSettingValue());
        } catch (Throwable t) {
            log.error("non-boolean value for jlawyer.server.numbering.ext.enabled: " + s.getSettingValue());
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.divider.main");
        String dividerMain = "";
        if (s != null) {
            dividerMain = s.getSettingValue();
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.divider.ext");
        String dividerExt = "";
        if (s != null) {
            dividerExt = s.getSettingValue();
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.prefix.enabled");
        boolean bPrefix = false;
        try {
            bPrefix = Boolean.parseBoolean(s.getSettingValue());
        } catch (Throwable t) {
            log.error("non-boolean value for jlawyer.server.numbering.ext.prefix.enabled: " + s.getSettingValue());
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.suffix.enabled");
        boolean bSuffix = false;
        try {
            bSuffix = Boolean.parseBoolean(s.getSettingValue());
        } catch (Throwable t) {
            log.error("non-boolean value for jlawyer.server.numbering.ext.suffix.enabled: " + s.getSettingValue());
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.lawyer.enabled");
        boolean bUserAbbr = false;
        try {
            bUserAbbr = Boolean.parseBoolean(s.getSettingValue());
        } catch (Throwable t) {
            log.error("non-boolean value for jlawyer.server.numbering.ext.lawyer.enabled: " + s.getSettingValue());
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.group.enabled");
        boolean bGroupAbbr = false;
        try {
            bGroupAbbr = Boolean.parseBoolean(s.getSettingValue());
        } catch (Throwable t) {
            log.error("non-boolean value for jlawyer.server.numbering.ext.group.enabled: " + s.getSettingValue());
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.prefix");
        String prefix = "";
        if (s != null) {
            prefix = s.getSettingValue();
        }

        s = this.settingsFacade.find("jlawyer.server.numbering.ext.suffix");
        String suffix = "";
        if (s != null) {
            suffix = s.getSettingValue();
        }

        if (userAbbr == null) {
            userAbbr = "";
        }

        if (groupAbbr == null) {
            groupAbbr = "";
        }

        return CaseNumberGenerator.getExtension(extension, dividerMain, dividerExt, bPrefix, prefix, bSuffix, suffix, bUserAbbr, userAbbr, bGroupAbbr, groupAbbr);

    }

    // @todo: more efficient implementation
    private synchronized String getNextCaseNumber() throws InvalidSchemaPatternException {

        ServerSettingsBean obs = this.settingsFacade.find("jlawyer.server.numbering.pattern");
        boolean legacy = true;
        String numberingPattern = "";
        if (obs != null) {
            if (obs.getSettingValue() != null) {
                if (obs.getSettingValue().trim().length() > 1) {
                    legacy = false;
                    numberingPattern = obs.getSettingValue();
                }
            }
        }

        ServerSettingsBean startFromSetting = this.settingsFacade.find("jlawyer.server.numbering.startfrom");
        int startFromIndex = -1;
        if (startFromSetting != null) {
            if (startFromSetting.getSettingValue() != null) {
                try {
                    startFromIndex = Integer.parseInt(startFromSetting.getSettingValue());
                } catch (Throwable t) {
                    // do nothing
                }
            }
        }

        ServerSettingsBean incrementSetting = this.settingsFacade.find("jlawyer.server.numbering.increment");
        int increment = 1;
        if (incrementSetting != null) {
            if (incrementSetting.getSettingValue() != null) {
                try {
                    increment = Integer.parseInt(incrementSetting.getSettingValue());
                } catch (Throwable t) {
                    // do nothing
                }
            }
        }

        if (!legacy) {

            JDBCUtils utils = new JDBCUtils();
            ArrayList<String> allExisting = new ArrayList<>();

            try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select distinct (fileNumber) from cases"); ResultSet rs = st.executeQuery()) {

                while (rs.next()) {
                    allExisting.add(rs.getString("fileNumber"));
                }

            } catch (SQLException sqle) {
                log.error("Error calculating new file number", sqle);
                throw new EJBException("Es konnte kein neues Aktenzeichen ermittelt werden.", sqle);
            }

            return CaseNumberGenerator.getNextCaseNumber(allExisting, numberingPattern, startFromIndex, increment);

        } else {
            String forYear = System.getProperty("jlawyer.server.numbering.foryear");
            String startFrom = System.getProperty("jlawyer.server.numbering.startfrom");

            JDBCUtils utils = new JDBCUtils();
            SimpleDateFormat df = new SimpleDateFormat("yyyy");
            ResultSet rs = null;
            String newKey = "";
            int index = 1;
            NumberFormat nf = new DecimalFormat("00000");

            String suffix = df.format(new Date());

            if (suffix.equals(forYear)) {
                try {
                    index = Integer.parseInt(startFrom);
                } catch (Throwable t) {
                    log.error("invalid configuration for custom archive file numbering", t);
                }
            }

            suffix = "/" + suffix.substring(2);
            try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select id from cases where fileNumber = ?")) {

                boolean found = true;
                while (found) {
                    newKey = nf.format(index) + suffix;
                    st.setString(1, newKey);
                    rs = st.executeQuery();
                    if (!rs.next()) {
                        found = false;
                    }

                    try {
                        rs.close();
                    } catch (Exception ex) {
                        log.error(ex);
                    }
                    index++;
                }

            } catch (SQLException sqle) {
                log.error("Error calculating new file number", sqle);
                throw new EJBException("Es konnte kein neues Aktenzeichen ermittelt werden.", sqle);
            }

            return newKey;
        }

    }

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean[] searchSimple(String query) {

        if (query == null) {
            query = "";
        }

        query = query.trim();
        if ("".equalsIgnoreCase(query)) {
            return new ArchiveFileBean[0];
        }

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;
        ArrayList<ArchiveFileBean> list = new ArrayList<>();
        try {
            con = utils.getConnection();
            // ? LIKE CONCAT(ucase(fileNumber), '%') --> user may search by full filenumber including extension, therefore need to match by the search term, beginning with the filenumber
            st = con.prepareStatement("select distinct(t1.id) from (select id from cases where ucase(name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ? LIKE CONCAT(ucase(fileNumber), '%') or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? union select archiveFileKey as id from case_contacts where ucase(reference) like ?) t1");
            String wildCard = "%" + StringUtils.germanToUpperCase(query) + "%";
            st.setString(1, wildCard);
            st.setString(2, wildCard);
            st.setString(3, wildCard);
            st.setString(4, StringUtils.germanToUpperCase(query));
            st.setString(5, wildCard);
            st.setString(6, wildCard);
            st.setString(7, wildCard);
            st.setString(8, wildCard);
            st.setString(9, wildCard);
            st.setString(10, wildCard);
            st.setString(11, wildCard);
            st.setString(12, wildCard);
            rs = st.executeQuery();

            while (rs.next()) {
                String id = rs.getString(1);
                if (allowedCases.contains(id)) {
                    ArchiveFileBean dto = this.archiveFileFacade.find(id);
                    list.add(dto);
                }

            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (con != null) {
                    con.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return (ArchiveFileBean[]) list.toArray(new ArchiveFileBean[list.size()]);

    }

    @Override
    @RolesAllowed({"removeArchiveFileRole"})
    public void removeArchiveFile(String id) throws Exception {
        ArchiveFileBean b = this.archiveFileFacade.find(id);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), b, this.securityFacade, this.getAllowedGroups(b));

        Collection docs = this.getDocuments(id);
        ArrayList docList = new ArrayList(docs);
        for (int i = 0; i < docList.size(); i++) {

            try {
                ArchiveFileDocumentsBean db = (ArchiveFileDocumentsBean) docList.get(i);
                SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_DELETE);
                req.setId(db.getId());

                this.publishSearchIndexRequest(req);

            } catch (Throwable t) {
                log.error("Error publishing search index request ADD", t);
            }
        }

        //String fileNumber=b.getFileNumber();
        // scheduled prompts that target this case are deleted with it
        this.aiScheduleService.removeSchedulesForCase(id);
        this.archiveFileFacade.remove(b);

        try {
            String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
            localBaseDir = localBaseDir.trim();
            if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
                localBaseDir = localBaseDir + System.getProperty("file.separator");
            }
            String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + b.getId() + System.getProperty("file.separator");
            File delFile = new File(dst);
            // a case that never had documents has no directory
            if (delFile.exists()) {
                ServerFileUtils.getInstance().delete(delFile);
            }

            dst = localBaseDir + "archivefiles-preview" + System.getProperty("file.separator") + b.getId() + System.getProperty("file.separator");
            delFile = new File(dst);
            if (delFile.exists()) {
                ServerFileUtils.getInstance().delete(delFile);
            }
        } catch (Throwable t) {
            log.error("could not remove documents for archive file " + id, t);
        }

        CaseRemovedEvent evt = new CaseRemovedEvent();
        evt.setCaseId(id);
        this.removedCaseEvent.fireAsync(evt);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileHistoryBean[] getHistoryForArchiveFile(String archiveFileKey, Date since) throws Exception {

        return getHistoryForArchiveFileImpl(archiveFileKey, context.getCallerPrincipal().getName(), since);

    }

    private ArchiveFileHistoryBean[] getHistoryForArchiveFileImpl(String archiveFileKey, String principalId, Date since) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileKey);
        SecurityUtils.checkGroupsForCase(principalId, aFile, this.securityFacade, this.getAllowedGroups(aFile));

        List resultList = null;
        if (since == null) {
            resultList = this.archiveFileHistoryFacade.findByArchiveFileKey(aFile);
        } else {
            resultList = this.archiveFileHistoryFacade.findByArchiveFileKeySince(aFile, since);
        }

        ArchiveFileHistoryBean[] resultArray = new ArchiveFileHistoryBean[0];
        if (resultList != null) {
            resultArray = (ArchiveFileHistoryBean[]) resultList.toArray(resultArray);
        }
        return resultArray;
    }

    @Override
    @RolesAllowed({"createArchiveFileRole"})
    public ArchiveFileBean createArchiveFile(ArchiveFileBean dto) throws Exception {

        StringGenerator idGen = new StringGenerator();

        String newArchiveFileKey = null;
        String newArchiveFileKeyExtension = null;
        try {
            newArchiveFileKey = this.getNextCaseNumber();

            Group g = dto.getGroup();
            String gs = "";
            if (g != null) {
                gs = g.getAbbreviation();
            }

            String lawyer = dto.getLawyer();
            String lawyerAbbr = "";
            if (lawyer != null && !("".equalsIgnoreCase(lawyer))) {
                AppUserBean u = null;
                if (this.userFacade.hasPrincipalId(lawyer)) {
                    u = this.userFacade.findByPrincipalId(lawyer);
                } else {
                    // lawyer not found
                    log.warn("there is no lawyer with user name " + lawyer);
                }
                if (u != null) {
                    lawyerAbbr = u.getAbbreviation();
                }
            }

            newArchiveFileKeyExtension = this.getExtension(lawyerAbbr, gs);
        } catch (InvalidSchemaPatternException icpe) {
            throw new Exception(icpe.getMessage());
        }
        dto.setFileNumberMain(newArchiveFileKey);
        dto.setFileNumberExtension(newArchiveFileKeyExtension);

        String id = idGen.getID().toString();
        dto.setId(id);
        dto.setRootFolder(null);

        List<ArchiveFileAddressesBean> addresses = dto.getArchiveFileAddressesBeanList();
        if (addresses != null) {
            for (ArchiveFileAddressesBean ad : addresses) {
                ad.setId(idGen.getID().toString());
                ad.setArchiveFileKey(dto);
                this.archiveFileAddressesFacade.create(ad);
                if (ad.getAddressKey() != null) {
                    this.addCaseHistory(idGen.getID().toString(), dto, "Beteiligte(n) hinzugefügt: " + ad.getAddressKey().toDisplayName() + " (" + ad.getReferenceTypeAsString() + ")");
                }
            }
        }

        List<ArchiveFileReviewsBean> reviews = dto.getArchiveFileReviewsBeanList();
        if (reviews != null) {
            for (ArchiveFileReviewsBean ar : reviews) {
                ar.setId(idGen.getID().toString());
                ar.setArchiveFileKey(dto);
                ar.setCreatedBy(context.getCallerPrincipal().getName());
                this.archiveFileReviewsFacade.create(ar);
            }
        }

        dto.setDateCreated(new Date());
        dto.setDateChanged(new Date());
        dto.setDateArchived(null);
        this.archiveFileFacade.create(dto);

        this.addCaseHistory(idGen.getID().toString(), dto, "Akte erstellt");

        ArchiveFileBean aFile = this.archiveFileFacade.find(dto.getId());

        CaseFolder rootFolder = aFile.getRootFolder();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName("Dokumente");
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            aFile.setDateChanged(new Date());
            this.archiveFileFacade.edit(aFile);
        }

        CaseCreatedEvent evt = new CaseCreatedEvent();
        evt.setCaseId(id);
        this.newCaseEvent.fireAsync(evt);

        return aFile;

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateArchiveFile(ArchiveFileBean dto) throws Exception {

        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(dto.getId());
        dto.setFileNumberMain(aFile.getFileNumberMain());
        dto.setRootFolder(aFile.getRootFolder());
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        Group g = dto.getGroup();
        String gs = "";
        if (g != null) {
            gs = g.getAbbreviation();
        }

        String lawyer = dto.getLawyer();
        String lawyerAbbr = "";
        if (lawyer != null && !("".equalsIgnoreCase(lawyer))) {
            AppUserBean u = null;
            if (this.userFacade.hasPrincipalId(lawyer)) {
                u = this.userFacade.findByPrincipalId(lawyer);
            } else {
                // lawyer not found
                log.warn("there is no lawyer with user name " + lawyer);
            }
            if (u != null) {
                lawyerAbbr = u.getAbbreviation();
            }
        }

        String newArchiveFileKeyExtension = this.getExtension(lawyerAbbr, gs);
        dto.setFileNumberExtension(newArchiveFileKeyExtension);

        boolean archivedOld = aFile.isArchived();
        boolean archivedNew = dto.isArchived();

        this.addCaseHistory(idGen.getID().toString(), dto, "Akte geändert");

        if (archivedOld != archivedNew) {
            // archive flag was changed
            String historyDescription;
            if (archivedNew) {
                // archived
                historyDescription = "Akte abgelegt / archiviert";
                dto.setDateArchived(new Date());
            } else {
                // de-archived
                historyDescription = "Akte wieder aufgenommen / dearchiviert";
                dto.setDateArchived(null);
            }

            this.addCaseHistory(idGen.getID().toString(), dto, historyDescription);
        } else {
            dto.setDateArchived(aFile.getDateArchived());
        }

        // added because of lazy load issue when getting reviews from dto
        List<ArchiveFileReviewsBean> reviewList = this.archiveFileReviewsFacade.findByArchiveFileKey(aFile);
        dto.setArchiveFileReviewsBeanList(reviewList);

        dto.setDateCreated(aFile.getDateCreated());
        dto.setDateChanged(new Date());
        this.archiveFileFacade.edit(dto);

        CaseUpdatedEvent evt = new CaseUpdatedEvent();
        evt.setCaseId(dto.getId());
        this.updatedCaseEvent.fireAsync(evt);

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateArchivedFlag(String caseId, boolean archived) throws Exception {

        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        boolean archivedOld = aFile.isArchived();
        boolean archivedNew = archived;

        if (archivedOld != archivedNew) {
            // archive flag was changed
            String historyDescription;
            if (archivedNew) {
                // archived
                historyDescription = "Akte abgelegt / archiviert";
                aFile.setDateArchived(new Date());
                aFile.setArchived(true);
            } else {
                // de-archived
                historyDescription = "Akte wieder aufgenommen / dearchiviert";
                aFile.setDateArchived(null);
                aFile.setArchived(false);
            }

            this.addCaseHistory(idGen.getID().toString(), aFile, historyDescription);

            this.archiveFileFacade.edit(aFile);

            CaseUpdatedEvent evt = new CaseUpdatedEvent();
            evt.setCaseId(caseId);
            this.updatedCaseEvent.fireAsync(evt);
        }

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public void addCaseHistory(String newHistoryId, ArchiveFileBean dto, String description) {
        this.addCaseHistory(newHistoryId, dto, description, context.getCallerPrincipal().getName(), new Date());
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public void addCaseHistory(String newHistoryId, ArchiveFileBean dto, String description, String principalId, Date changeDate) {
        ArchiveFileHistoryBean archiveHistEntry = new ArchiveFileHistoryBean();
        archiveHistEntry.setId(newHistoryId);
        archiveHistEntry.setArchiveFileKey(dto);
        archiveHistEntry.setChangeDate(changeDate);
        archiveHistEntry.setChangeDescription(description);
        archiveHistEntry.setPrincipal(principalId);
        this.archiveFileHistoryFacade.create(archiveHistEntry);

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        PreparedStatement st = null;
        try {
            con = utils.getConnection();
            st = con.prepareStatement("update cases set date_changed=? where id=?");
            st.setTimestamp(1, new Timestamp(System.currentTimeMillis()));
            st.setString(2, dto.getId());
            st.executeUpdate();

        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (con != null) {
                    con.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileBean> getLastChanged(String lastChangeUser, boolean userOnly, int limit) {
        // returns a list of archive files that were last changed
        // limit = max number of returned files
        // userOnly = true  --> only files for this user#
        // userOnly = false  --> only files NOT changed by this user

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        int dbLimit = 5 * limit;
        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;
        List<ArchiveFileBean> returnList = new ArrayList<>();

        try {
            con = utils.getConnection();
            if (userOnly) {
                //st = con.prepareStatement("select distinct(archiveFileKey) from (select archiveFileKey, changeDate from ArchiveFileHistoryBean where principal = ? order by changeDate DESC limit 0,200) as t1 limit 0,?");
                // leave out archived
                //st = con.prepareStatement("select distinct(t1.archiveFileKey) from (select archiveFileKey, changeDate from ArchiveFileHistoryBean where principal = ? order by changeDate DESC limit 0,200) t1, ArchiveFileBean t2 where t1.archiveFileKey = t2.id and t2.archived=0 limit 0,?");
                st = con.prepareStatement("select t1.archiveFileKey from (select archiveFileKey, max(changeDate) as changeDate from case_history where principal = ? group by archiveFileKey order by changeDate desc) t1, cases t2 where t1.archiveFileKey = t2.id and t2.archived=0 order by changeDate DESC limit 0,?");
            } else {
                //st = con.prepareStatement("select distinct(archiveFileKey) from (select archiveFileKey, changeDate from ArchiveFileHistoryBean where principal != ? order by changeDate DESC limit 0,200) as t1 limit 0,?");
                // leave out archived
                //st = con.prepareStatement("select distinct(t1.archiveFileKey) from (select archiveFileKey, changeDate from ArchiveFileHistoryBean where principal != ? order by changeDate DESC limit 0,200) t1, ArchiveFileBean t2 where t1.archiveFileKey = t2.id and t2.archived=0 limit 0,?");
                st = con.prepareStatement("select t1.archiveFileKey from (select archiveFileKey, max(changeDate) as changeDate from case_history where principal != ? group by archiveFileKey order by changeDate desc) t1, cases t2 where t1.archiveFileKey = t2.id and t2.archived=0 order by changeDate DESC limit 0,?");
            }

            st.setString(1, lastChangeUser);
            st.setInt(2, dbLimit);
            rs = st.executeQuery();
            while (rs.next()) {
                String id = rs.getString(1);
                if (allowedCases.contains(id)) {
                    ArchiveFileBean aFile = this.archiveFileFacade.find(id);
                    returnList.add(aFile);
                }

                if (returnList.size() == limit) {
                    break;
                }
            }

            try {
                rs.close();
            } catch (Exception ex) {
                log.error(ex);
            }

        } catch (SQLException sqle) {
            log.error("Error getting last changed archive files", sqle);
            throw new EJBException("Die zuletzt geänderten Akten konnten nicht ermittelt werden.", sqle);
        } finally {
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                con.close();
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean getArchiveFile(String id) throws Exception {

        ArchiveFileBean aFile = this.archiveFileFacade.find(id);
        if (aFile == null) {
            return null;
        }

        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        CaseFolder rootFolder = aFile.getRootFolder();
        StringGenerator idGen = new StringGenerator();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName("Dokumente");
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }

        return aFile;
    }

    @Override
    public List<Invoice> getInvoicesUnrestricted(String caseId) {
        return getInvoicesImpl(caseId);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Invoice> getInvoices(String caseId) {
        return getInvoicesImpl(caseId);
    }

    private List<Invoice> getInvoicesImpl(String caseId) {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            return this.invoicesFacade.findByArchiveFileKey(aFile);
        } else {
            return new ArrayList<>();
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileDocumentsBean> getDocuments(String archiveFileKey) {
        return getDocumentsImpl(archiveFileKey, false, context.getCallerPrincipal().getName());
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileDocumentsBean> getDocuments(String archiveFileKey, boolean deleted) {
        return getDocumentsImpl(archiveFileKey, deleted, context.getCallerPrincipal().getName());
    }

    private Collection<ArchiveFileDocumentsBean> getDocumentsImpl(String archiveFileKey, boolean deleted, String principalId) {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileKey);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            List resultList = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, deleted);
            for (Object d : resultList) {
                if (d instanceof ArchiveFileDocumentsBean) {
                    ArchiveFileDocumentsBean doc = (ArchiveFileDocumentsBean) d;
                    if (doc.getSize() <= 0) {
                        doc.setSize(this.getDocumentSize(doc));
                    }
                }
            }
            return resultList;
        } else {
            return new ArrayList();
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public boolean archiveFileExists(String id) {
        Object o = this.archiveFileFacade.find(id);
        if (o == null) {
            return false;
        }
        return true;
    }

    @Override
    @RolesAllowed({"createArchiveFileRole"})
    public ArchiveFileBean createArchiveFile(ArchiveFileBean dto, String id) throws Exception {
        StringGenerator idGen = new StringGenerator();

//        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd-", Locale.GERMAN);
//        String newArchiveFileKey = this.getNextArchiveFileKey(df.format(new Date()));
        // required by the CLI migrate handler
        if ("auto".equals(dto.getFileNumber())) {
            String newArchiveFileKey = null;
            String newArchiveFileKeyExtension = null;
            try {
                newArchiveFileKey = this.getNextCaseNumber();

                Group g = dto.getGroup();
                String gs = "";
                if (g != null) {
                    gs = g.getAbbreviation();
                }

                String lawyer = dto.getLawyer();
                String lawyerAbbr = "";
                if (lawyer != null && !("".equalsIgnoreCase(lawyer))) {
                    AppUserBean u = this.sysFacade.getUser(lawyer);
                    if (u != null) {
                        lawyerAbbr = u.getAbbreviation();
                    }
                }

                newArchiveFileKeyExtension = this.getExtension(lawyerAbbr, gs);
            } catch (InvalidSchemaPatternException ipe) {
                throw new Exception(ipe.getMessage());
            }
            dto.setFileNumberMain(newArchiveFileKey);
            dto.setFileNumberExtension(newArchiveFileKeyExtension);
        }

        dto.setId(id);
        dto.setRootFolder(null);

        List<ArchiveFileAddressesBean> addresses = dto.getArchiveFileAddressesBeanList();
        if (addresses != null) {
            for (ArchiveFileAddressesBean ad : addresses) {
                ad.setId(idGen.getID().toString());
                ad.setArchiveFileKey(dto);
                this.archiveFileAddressesFacade.create(ad);
                if (ad.getAddressKey() != null) {
                    this.addCaseHistory(idGen.getID().toString(), dto, "Beteiligte(n) hinzugefügt: " + ad.getAddressKey().toDisplayName() + " (" + ad.getReferenceTypeAsString() + ")");
                }
            }
        }

        List<ArchiveFileReviewsBean> reviews = dto.getArchiveFileReviewsBeanList();
        if (reviews != null) {
            for (ArchiveFileReviewsBean ar : reviews) {
                ar.setId(idGen.getID().toString());
                ar.setArchiveFileKey(dto);
                ar.setCreatedBy(context.getCallerPrincipal().getName());
                this.archiveFileReviewsFacade.create(ar);
            }
        }

        this.archiveFileFacade.create(dto);

        this.addCaseHistory(idGen.getID().toString(), dto, "Akte erstellt");

        ArchiveFileBean aFile = this.archiveFileFacade.find(dto.getId());

        CaseFolder rootFolder = aFile.getRootFolder();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName("Dokumente");
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }

        CaseCreatedEvent evt = new CaseCreatedEvent();
        evt.setCaseId(id);
        this.newCaseEvent.fireAsync(evt);

        return aFile;
    }

    @Override
    public ArchiveFileDocumentsBean addDocumentUnrestricted(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId) throws Exception {
        return this.addDocumentImpl(archiveFileId, fileName, data, dictateSign, externalId, false, null);
    }

    @Override
    public ArchiveFileDocumentsBean addDocumentUnrestricted(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId, DocumentMetadata metadata) throws Exception {
        return this.addDocumentImpl(archiveFileId, fileName, data, dictateSign, externalId, false, metadata);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean addDocument(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId, DocumentMetadata metadata) throws Exception {
        return this.addDocumentImpl(archiveFileId, fileName, data, dictateSign, externalId, true, metadata);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean addDocument(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId) throws Exception {
        return this.addDocumentImpl(archiveFileId, fileName, data, dictateSign, externalId, true, null);
    }

    private ArchiveFileDocumentsBean addDocumentImpl(String archiveFileId, String fileName, byte[] data, String dictateSign, String externalId, boolean roleCheck, DocumentMetadata metadata) throws Exception {

        if (fileName == null || "".equals(fileName)) {
            throw new Exception("Dokumentname darf nicht leer sein!");
        }

        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);

        if (roleCheck) {
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        }

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aFile.getId() + System.getProperty("file.separator");

        File dstDir = new File(dst);
        dstDir.mkdirs();

        String docId = idGen.getID().toString();
        dst = dst + docId;

        ArchiveFileDocumentsBean existingDoc = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, fileName);
        if (existingDoc != null) {
            throw new Exception("Dokument " + fileName + " existiert bereits in der Akte oder deren Papierkorb - bitte einen anderen Namen wählen!");
        }

        if (new File(dst).exists()) {
            throw new Exception("Datei " + docId + " existiert bereits im Datenverzeichnis der Akte!");
        }

        ServerFileUtils.createFile(dst, data);

        ArchiveFileDocumentsBean db = new ArchiveFileDocumentsBean();
        db.setId(docId);
        db.setExternalId(externalId);
        db.setVersion(1);
        db.setDictateSign(dictateSign);
        db.setArchiveFileKey(aFile);
        Date created = new Date();
        db.setCreationDate(created);
        db.setChangeDate(created);
        db.setName(fileName);
        db.setFolder(aFile.getRootFolder());
        if (data != null) {
            db.setSize(data.length);
        } else {
            db.setSize(-1);
        }
        if (aFile.getRootFolder() != null) {
            db.setFolder(aFile.getRootFolder());
        }
        db.setFavorite(false);
        db.setDeleted(false);
        db.setDeletedBy(null);
        db.setDeletionDate(null);
        if (metadata != null) {
            metadata.applyTo(db);
            db.setParentId(this.validateDocumentParent(null, aFile, metadata.getParentId()));
        }
        this.archiveFileDocumentsFacade.create(db);

        this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument hinzugefügt: " + fileName);

        this.applyAutomatedDocumentTags(db);

        if (!this.skipSearchIndex()) {
            DocumentPreview txtPreview = new DocumentPreview("");
            try {
                // TEXT preview synchron (fuer Suchindex)
                PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
                txtPreview = pg.createPreview(archiveFileId, docId, fileName, DocumentPreview.TYPE_TEXT);

                // PDF preview asynchron
                if (DocumentPreview.supportsPdfPreview(fileName)) {
                    PdfPreviewGenerationRequest pdfRequest = new PdfPreviewGenerationRequest(
                            aFile.getId(), docId, db.getName(), false
                    );
                    this.pdfPreviewEvent.fireAsync(pdfRequest);
                }
            } catch (Throwable t) {
                log.error("Error creating document preview", t);
            }

            try {
                SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_ADD);
                req.setArchiveFileId(archiveFileId);
                req.setArchiveFileName(aFile.getName());
                req.setArchiveFileNumber(aFile.getFileNumber());
                req.setFileName(fileName);
                req.setId(docId);
                req.setText(txtPreview.getText());

                this.publishSearchIndexRequest(req);
            } catch (Throwable t) {
                log.error("Error publishing search index request ADD", t);
            }
        }

        DocumentCreatedEvent evt = new DocumentCreatedEvent();
        evt.setDocumentId(docId);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(fileName);
        this.newDocumentEvent.fireAsync(evt);

        return this.archiveFileDocumentsFacade.find(docId);
    }

    /**
     * Validates the parent of a document and returns the id to store.
     *
     * @param documentId the document the parent is set for, null for a new document
     * @param aFile the case of the document
     * @param parentId the requested parent, null or empty to remove the parent
     * @return the parent id to store, or null
     * @throws Exception if the parent does not exist, is deleted, belongs to another case or the
     * relation would create a cycle
     */
    private String validateDocumentParent(String documentId, ArchiveFileBean aFile, String parentId) throws Exception {
        if (ServerStringUtils.isEmpty(parentId)) {
            return null;
        }
        if (parentId.equals(documentId)) {
            throw new Exception("Ein Dokument kann nicht sein eigenes übergeordnetes Dokument sein!");
        }
        ArchiveFileDocumentsBean parent = this.archiveFileDocumentsFacade.find(parentId);
        if (parent == null || parent.isDeleted()) {
            throw new Exception("Übergeordnetes Dokument existiert nicht!");
        }
        if (!parent.getArchiveFileKey().getId().equals(aFile.getId())) {
            throw new Exception("Das übergeordnete Dokument muss zur selben Akte gehören!");
        }
        // walk up from the new parent - reaching the document itself means a cycle
        boolean cycle = DocumentHierarchy.wouldCreateCycle(documentId, parentId, id -> {
            ArchiveFileDocumentsBean ancestor = this.archiveFileDocumentsFacade.find(id);
            return ancestor == null ? null : ancestor.getParentId();
        });
        if (cycle) {
            throw new Exception("Das Dokument " + parent.getName() + " ist diesem Dokument bereits untergeordnet!");
        }
        return parentId;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public DocumentMetadata resolveCorrespondent(String caseId, int keyType, String key, String displayName, int direction) throws Exception {
        return this.resolveCorrespondentImpl(caseId, keyType, key, displayName, direction, true);
    }

    @Override
    public DocumentMetadata resolveCorrespondentUnrestricted(String caseId, int keyType, String key, String displayName, int direction) throws Exception {
        return this.resolveCorrespondentImpl(caseId, keyType, key, displayName, direction, false);
    }

    private DocumentMetadata resolveCorrespondentImpl(String caseId, int keyType, String key, String displayName, int direction, boolean roleCheck) throws Exception {
        DocumentMetadata md = new DocumentMetadata();
        md.setCorrespondentDirection(direction);
        String normalizedKey = normalizeCorrespondentKey(keyType, key);

        AddressBean match = null;
        if (normalizedKey != null && !ServerStringUtils.isEmpty(caseId)) {
            ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
            if (aFile != null) {
                if (roleCheck) {
                    SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
                }
                // parties of the case first: the same address may belong to several contacts
                for (ArchiveFileAddressesBean party : this.archiveFileAddressesFacade.findByArchiveFileKey(aFile)) {
                    AddressBean a = party.getAddressKey();
                    if (a != null && normalizedKey.equals(normalizeCorrespondentKey(keyType, correspondentKeyOf(keyType, a)))) {
                        match = a;
                        break;
                    }
                }
            }
        }
        if (match == null && normalizedKey != null) {
            match = this.findContactByCorrespondentKey(keyType, normalizedKey);
        }

        if (match != null) {
            md.setCorrespondentId(match.getId());
            md.setCorrespondentName(match.toDisplayName());
        } else if (!ServerStringUtils.isEmpty(displayName)) {
            md.setCorrespondentName(displayName.trim());
        } else if (!ServerStringUtils.isEmpty(key)) {
            md.setCorrespondentName(key.trim());
        } else {
            md.setCorrespondentDirection(ArchiveFileDocumentsBean.CORRESPONDENT_NONE);
        }
        return md;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void markDocumentsSent(List<String> documentIds, int keyType, String key, String displayName, int additionalRecipients) throws Exception {
        this.markDocumentsSentImpl(documentIds, keyType, key, displayName, additionalRecipients, true);
    }

    @Override
    public void markDocumentsSentUnrestricted(List<String> documentIds, int keyType, String key, String displayName, int additionalRecipients) throws Exception {
        this.markDocumentsSentImpl(documentIds, keyType, key, displayName, additionalRecipients, false);
    }

    private void markDocumentsSentImpl(List<String> documentIds, int keyType, String key, String displayName, int additionalRecipients, boolean roleCheck) throws Exception {
        if (documentIds == null) {
            return;
        }
        HashMap<String, DocumentMetadata> resolvedPerCase = new HashMap<>();
        for (String docId : new LinkedHashSet<>(documentIds)) {
            ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
            if (db == null || db.isDeleted() || db.hasCorrespondent()) {
                continue;
            }
            String caseId = db.getArchiveFileKey().getId();
            DocumentMetadata recipient = resolvedPerCase.get(caseId);
            if (recipient == null) {
                // checks the access to the case
                recipient = this.resolveCorrespondentImpl(caseId, keyType, key, displayName, ArchiveFileDocumentsBean.CORRESPONDENT_OUT, roleCheck);
                recipient.addAdditionalRecipients(additionalRecipients);
                resolvedPerCase.put(caseId, recipient);
            }
            if (recipient.getCorrespondentDirection() == ArchiveFileDocumentsBean.CORRESPONDENT_NONE) {
                continue;
            }
            db.setCorrespondentId(recipient.getCorrespondentId());
            db.setCorrespondentName(recipient.getCorrespondentName());
            db.setCorrespondentDirection(ArchiveFileDocumentsBean.CORRESPONDENT_OUT);
            this.archiveFileDocumentsFacade.edit(db);
            this.publishMetadataIndexUpdate(db);
        }
    }

    private static String correspondentKeyOf(int keyType, AddressBean a) {
        switch (keyType) {
            case DocumentMetadata.KEY_EMAIL:
                return a.getEmail();
            case DocumentMetadata.KEY_BEA_SAFEID:
                return a.getBeaSafeId();
            case DocumentMetadata.KEY_FAX:
                return a.getFax();
            default:
                return null;
        }
    }

    private static String normalizeCorrespondentKey(int keyType, String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String k = key.trim();
        if (keyType == DocumentMetadata.KEY_EMAIL) {
            // "Name <mail@host>" -> mail@host
            if (k.contains("<") && k.contains(">") && k.indexOf('<') < k.indexOf('>')) {
                k = k.substring(k.indexOf('<') + 1, k.indexOf('>')).trim();
            }
            return k.toLowerCase();
        } else if (keyType == DocumentMetadata.KEY_FAX) {
            String digits = k.replaceAll("[^0-9+]", "");
            if (digits.startsWith("+49")) {
                digits = "0" + digits.substring(3);
            } else if (digits.startsWith("0049")) {
                digits = "0" + digits.substring(4);
            }
            return digits.isEmpty() ? null : digits;
        } else if (keyType == DocumentMetadata.KEY_BEA_SAFEID) {
            return k;
        }
        return null;
    }

    private AddressBean findContactByCorrespondentKey(int keyType, String normalizedKey) {
        String sql;
        if (keyType == DocumentMetadata.KEY_EMAIL) {
            sql = "select id from contacts where lower(email)=? limit 1";
        } else if (keyType == DocumentMetadata.KEY_BEA_SAFEID) {
            sql = "select id from contacts where beaSafeId=? limit 1";
        } else {
            // fax numbers are stored in any format: compare the normalized digits in Java, but
            // only for contacts whose number ends with the same last digits (few enough that a
            // separator inside them is unlikely)
            String tail = normalizedKey.length() > 4 ? normalizedKey.substring(normalizedKey.length() - 4) : normalizedKey;
            JDBCUtils utils = new JDBCUtils();
            try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select id, fax from contacts where fax like ?")) {
                st.setString(1, "%" + tail);
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        if (normalizedKey.equals(normalizeCorrespondentKey(DocumentMetadata.KEY_FAX, rs.getString(2)))) {
                            return this.addressFacade.find(rs.getString(1));
                        }
                    }
                }
            } catch (SQLException sqle) {
                log.error("Error resolving fax number to contact", sqle);
            }
            return null;
        }
        JDBCUtils utils = new JDBCUtils();
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement(sql)) {
            st.setString(1, normalizedKey);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()) {
                    return this.addressFacade.find(rs.getString(1));
                }
            }
        } catch (SQLException sqle) {
            log.error("Error resolving correspondent to contact", sqle);
        }
        return null;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean updateDocumentMetadata(String documentId, DocumentMetadata metadata) throws Exception {
        if (metadata == null) {
            throw new Exception("Keine Metadaten angegeben!");
        }
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(documentId);
        if (db == null) {
            throw new Exception("Dokument existiert nicht!");
        }
        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        String parentId = this.validateDocumentParent(db.getId(), aFile, metadata.getParentId());
        metadata.applyTo(db);
        db.setParentId(parentId);
        // metadata do not touch the content: no new version, no change date
        this.archiveFileDocumentsFacade.edit(db);

        StringGenerator idGen = new StringGenerator();
        this.addCaseHistory(idGen.getID().toString(), aFile, "Metadaten geändert: " + db.getName());
        this.publishMetadataIndexUpdate(db);

        return db;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public List<ArchiveFileDocumentsBean> updateDocumentsMetadata(List<String> documentIds, DocumentMetadataPatch patch) throws Exception {
        ArrayList<ArchiveFileDocumentsBean> result = new ArrayList<>();
        if (documentIds == null || documentIds.isEmpty() || patch == null || patch.isEmpty()) {
            return result;
        }

        // check permissions for all documents before changing anything
        ArrayList<ArchiveFileDocumentsBean> documents = new ArrayList<>();
        HashSet<String> allowedCases = new HashSet<>();
        for (String docId : documentIds) {
            ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
            if (db == null) {
                throw new Exception("Dokument existiert nicht!");
            }
            if (!allowedCases.contains(db.getArchiveFileKey().getId())) {
                SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(db.getArchiveFileKey()));
                allowedCases.add(db.getArchiveFileKey().getId());
            }
            documents.add(db);
        }

        LinkedHashMap<String, Integer> changedPerCase = new LinkedHashMap<>();
        HashMap<String, ArchiveFileBean> cases = new HashMap<>();
        for (ArchiveFileDocumentsBean db : documents) {
            if (patch.applyTo(db)) {
                this.archiveFileDocumentsFacade.edit(db);
                this.publishMetadataIndexUpdate(db);
                changedPerCase.merge(db.getArchiveFileKey().getId(), 1, Integer::sum);
                cases.put(db.getArchiveFileKey().getId(), db.getArchiveFileKey());
            }
            result.add(db);
        }

        StringGenerator idGen = new StringGenerator();
        for (Map.Entry<String, Integer> e : changedPerCase.entrySet()) {
            this.addCaseHistory(idGen.getID().toString(), cases.get(e.getKey()), "Metadaten von " + e.getValue() + " Dokument(en) geändert");
        }
        return result;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean setDocumentParent(String documentId, String parentId) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(documentId);
        if (db == null) {
            throw new Exception("Dokument existiert nicht!");
        }
        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        db.setParentId(this.validateDocumentParent(db.getId(), aFile, parentId));
        this.archiveFileDocumentsFacade.edit(db);

        StringGenerator idGen = new StringGenerator();
        if (db.getParentId() == null) {
            this.addCaseHistory(idGen.getID().toString(), aFile, "Zuordnung zu übergeordnetem Dokument entfernt: " + db.getName());
        } else {
            ArchiveFileDocumentsBean parent = this.archiveFileDocumentsFacade.find(db.getParentId());
            this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument " + db.getName() + " untergeordnet zu " + parent.getName());
        }
        return db;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<String> getDocumentKeywordsForCase(String caseId) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        if (aFile == null) {
            throw new Exception("Akte existiert nicht!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        TreeMap<String, String> unique = new TreeMap<>();
        for (ArchiveFileDocumentsBean db : this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, false)) {
            for (String k : DocumentKeywords.split(db.getKeywords())) {
                unique.putIfAbsent(k.toLowerCase(), k);
            }
        }
        return new ArrayList<>(unique.values());
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public HashMap<String, ArchiveFileDocumentsBean> copyDocumentsToCase(List<String> documentIds, String targetCaseId, String targetFolderId, HashMap<String, String> newFileNames) throws Exception {
        return this.copyDocumentsToCaseImpl(documentIds, targetCaseId, targetFolderId, newFileNames);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public HashMap<String, ArchiveFileDocumentsBean> moveDocumentsToCase(List<String> documentIds, String targetCaseId, String targetFolderId, HashMap<String, String> newFileNames) throws Exception {
        if (documentIds == null || documentIds.isEmpty()) {
            return new HashMap<>();
        }
        // fail before copying anything: locked documents and moves within the same case
        for (String docId : documentIds) {
            ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
            if (db == null) {
                throw new Exception("Dokument existiert nicht!");
            }
            if (db.getArchiveFileKey().getId().equals(targetCaseId)) {
                throw new Exception("Dokument " + db.getName() + " befindet sich bereits in der Zielakte!");
            }
            if (db.isLocked() && !context.getCallerPrincipal().getName().equals(db.getLockedBy())) {
                throw new Exception(db.getName() + " ist gesperrt für Nutzer '" + db.getLockedBy() + "'");
            }
        }

        HashMap<String, ArchiveFileDocumentsBean> copies = this.copyDocumentsToCaseImpl(documentIds, targetCaseId, targetFolderId, newFileNames);
        for (String docId : documentIds) {
            this.removeDocument(docId);
        }
        // the sources stay in the recycle bin of the source case, where links would otherwise
        // survive - but the documents were moved away on purpose, so their links go
        this.calendarFacade.removeDocumentLinksForDocuments(documentIds);
        return copies;
    }

    private HashMap<String, ArchiveFileDocumentsBean> copyDocumentsToCaseImpl(List<String> documentIds, String targetCaseId, String targetFolderId, HashMap<String, String> newFileNames) throws Exception {
        HashMap<String, ArchiveFileDocumentsBean> copies = new HashMap<>();
        if (documentIds == null || documentIds.isEmpty()) {
            return copies;
        }

        ArchiveFileBean target = this.archiveFileFacade.find(targetCaseId);
        if (target == null) {
            throw new Exception("Zielakte existiert nicht!");
        }
        CaseFolder targetFolder = null;
        if (!ServerStringUtils.isEmpty(targetFolderId)) {
            targetFolder = this.caseFolderFacade.find(targetFolderId);
            if (targetFolder == null || target.getRootFolder() == null || !containsFolder(target.getRootFolder(), targetFolderId)) {
                throw new Exception("Akte " + target.getFileNumber() + " enthält keinen Ordner mit ID " + targetFolderId);
            }
        }

        String principal = context.getCallerPrincipal().getName();
        ArrayList<ArchiveFileDocumentsBean> sources = new ArrayList<>();
        for (String docId : documentIds) {
            ArchiveFileDocumentsBean src = this.archiveFileDocumentsFacade.find(docId);
            if (src == null) {
                throw new Exception("Dokument existiert nicht!");
            }
            sources.add(src);
        }

        for (ArchiveFileDocumentsBean src : sources) {
            // checks the read permission on the source case
            byte[] content = this.getDocumentContentImpl(src.getId(), principal);
            String fileName = src.getName();
            if (newFileNames != null && !ServerStringUtils.isEmpty(newFileNames.get(src.getId()))) {
                fileName = newFileNames.get(src.getId());
            }

            DocumentMetadata md = DocumentMetadata.fromDocument(src);
            // relations are rebuilt below, only within the copied set
            md.setParentId(null);
            ArchiveFileDocumentsBean copy = this.addDocumentImpl(target.getId(), fileName, content, src.getDictateSign(), null, true, md);

            copy.setFavorite(src.isFavorite());
            copy.setHighlight1(src.getHighlight1());
            copy.setHighlight2(src.getHighlight2());
            copy.setDocumentType(src.getDocumentType());
            if (targetFolder != null) {
                copy.setFolder(targetFolder);
            }
            this.archiveFileDocumentsFacade.edit(copy);

            List<DocumentTagsBean> tags = this.documentTagsFacade.findByDocumentKey(src);
            if (tags != null) {
                for (DocumentTagsBean t : tags) {
                    DocumentTagsBean tagCopy = new DocumentTagsBean();
                    tagCopy.setTagName(t.getTagName());
                    tagCopy.setTagValue(t.getTagValue());
                    tagCopy.setDateSet(t.getDateSet());
                    ArrayList<String> copyIds = new ArrayList<>();
                    copyIds.add(copy.getId());
                    this.setDocumentTagImpl(copyIds, tagCopy, true, false);
                }
            }
            copies.put(src.getId(), copy);
        }

        // preserve parent-child relations between documents of the copied set
        HashMap<String, String> sourceParents = new HashMap<>();
        HashMap<String, String> copyIds = new HashMap<>();
        HashMap<String, ArchiveFileDocumentsBean> copiesById = new HashMap<>();
        for (ArchiveFileDocumentsBean src : sources) {
            sourceParents.put(src.getId(), src.getParentId());
            copyIds.put(src.getId(), copies.get(src.getId()).getId());
            copiesById.put(copies.get(src.getId()).getId(), copies.get(src.getId()));
        }
        for (Map.Entry<String, String> rel : DocumentHierarchy.remapParents(sourceParents, copyIds).entrySet()) {
            ArchiveFileDocumentsBean copy = copiesById.get(rel.getKey());
            copy.setParentId(rel.getValue());
            this.archiveFileDocumentsFacade.edit(copy);
        }

        return copies;
    }

    private void applyAutomatedDocumentTags(ArchiveFileDocumentsBean doc) {
        List<DocumentTagRule> allRules = this.documentTagRuleFacade.findAllSorted();
        if (allRules != null) {
            // iterate over all rules
            for (DocumentTagRule rule : allRules) {
                boolean hasActions = !ServerStringUtils.isEmpty(rule.getTagList()) || rule.isMarkFavorite();
                if (hasActions && !rule.getRuleConditions().isEmpty() && !ServerStringUtils.isEmpty(doc.getName())) {
                    boolean match = false;
                    String docName = doc.getName().toLowerCase();
                    if (rule.getOperator() == DocumentTagRule.OPERATOR_OR) {
                        // at least one condition must be met
                        for (DocumentTagRuleCondition c : rule.getRuleConditions()) {
                            if (ServerStringUtils.isEmpty(c.getComparisonValue())) {
                                continue;
                            }

                            if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_CONTAINS && docName.contains(c.getComparisonValue().toLowerCase())) {
                                match = true;
                                break;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_CONTAINSNOT && !docName.contains(c.getComparisonValue().toLowerCase())) {
                                match = true;
                                break;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_EQUALS && docName.equals(c.getComparisonValue().toLowerCase())) {
                                match = true;
                                break;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_EQUALSNOT && !docName.equals(c.getComparisonValue().toLowerCase())) {
                                match = true;
                                break;
                            }
                        }
                    } else {
                        // all conditions must be met
                        match = true;
                        for (DocumentTagRuleCondition c : rule.getRuleConditions()) {
                            if (ServerStringUtils.isEmpty(c.getComparisonValue())) {
                                match = false;
                                continue;
                            }

                            if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_CONTAINS && !docName.contains(c.getComparisonValue().toLowerCase())) {
                                match = false;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_CONTAINSNOT && docName.contains(c.getComparisonValue().toLowerCase())) {
                                match = false;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_EQUALS && !docName.equals(c.getComparisonValue().toLowerCase())) {
                                match = false;
                            } else if (c.getComparisonMode() == DocumentTagRuleCondition.COMPARISON_EQUALSNOT && docName.equals(c.getComparisonValue().toLowerCase())) {
                                match = false;
                            }
                        }
                    }

                    if (match) {
                        String tagList = rule.getTagList() != null ? rule.getTagList() : "";
                        for (String tag : tagList.split(",")) {
                            tag = tag.trim();
                            if (ServerStringUtils.isEmpty(tag)) {
                                continue;
                            }

                            String tagName = tag;
                            String tagValue = null;
                            int eqIdx = tag.indexOf('=');
                            if (eqIdx > 0) {
                                tagName = tag.substring(0, eqIdx).trim();
                                tagValue = tag.substring(eqIdx + 1).trim();
                                if (tagValue.isEmpty()) {
                                    tagValue = null;
                                }
                            }

                            DocumentTagsBean dtb = new DocumentTagsBean();
                            dtb.setArchiveFileKey(doc);
                            dtb.setDateSet(new Date());
                            dtb.setTagName(tagName);
                            dtb.setTagValue(tagValue);
                            try {
                                this.setDocumentTagUnrestricted(doc.getId(), dtb, true);
                            } catch (Exception ex) {
                                log.error("Could not apply auto-tag " + tagName + " to document " + doc.getName() + "[" + doc.getId() + "]", ex);
                            }
                        }

                        if (rule.isMarkFavorite() && !doc.isFavorite()) {
                            try {
                                doc.setFavorite(true);
                                doc.bumpVersion(false);
                                this.archiveFileDocumentsFacade.edit(doc);
                            } catch (Exception ex) {
                                log.error("Could not mark document " + doc.getName() + "[" + doc.getId() + "] as favorite", ex);
                            }
                        }

                        if (rule.isCancelOnMatch()) {
                            break;
                        }
                    }
                } else {
                    log.warn("Auto-tagging rule " + rule.getName() + " has no actions (tags / favorite) or an empty conditions list");
                }
            }
        }

    }

    private boolean skipSearchIndex() {
        if ((System.currentTimeMillis() - lastSearchIndexSkipCheck) > (1000l * 60l * 5l)) {
            skipSearchIndex = false;
            ServerSettingsBean s = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_SEARCHINDEX_SKIP);
            if (s != null) {
                skipSearchIndex = "1".equals(s.getSettingValue()) || "true".equalsIgnoreCase(s.getSettingValue());
            }
            lastSearchIndexSkipCheck = System.currentTimeMillis();
        }
        return skipSearchIndex;
    }

    private void publishMetadataIndexUpdate(ArchiveFileDocumentsBean db) {
        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_UPDATE_METADATA);
            req.setId(db.getId());
            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request UPDATE_METADATA", t);
        }
    }

    private void publishSearchIndexRequest(SearchIndexRequest req) {
        if (!this.skipSearchIndex()) {
            try {
                ObjectMessage msg = this.jmsContext.createObjectMessage(req);
                jmsContext.createProducer().send(searchIndexQueue, msg);

            } catch (Exception ex) {
                log.error("could not publish search index request", ex);
            }
        }
    }

    @Override
    @RolesAllowed({"loginRole"})
    public int getArchiveFileArchivedCount() {
        JDBCUtils utils = new JDBCUtils();
        int count = 0;
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select count(*) from cases where archived=1"); ResultSet rs = st.executeQuery()) {

            if (rs.next()) {
                count = rs.getInt(1);
            }

        } catch (SQLException sqle) {
            log.error("Error getting archive files count", sqle);
            count = 0;
        }
        return count;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public int getDocumentCount() {
        JDBCUtils utils = new JDBCUtils();
        try {
            return utils.getRowCount("case_documents");
        } catch (Exception ex) {
            throw new EJBException("Error getting number of archive files", ex);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    @TransactionAttribute(REQUIRES_NEW)
    public void removeDocumentInNewTx(String id) throws Exception {
        this.removeDocument(id);

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeDocument(String id) throws Exception {
        StringGenerator idGen = new StringGenerator();
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);

        if (db.isLocked() && !context.getCallerPrincipal().getName().equals(db.getLockedBy())) {
            throw new Exception(db.getName() + " ist gesperrt für Nutzer '" + db.getLockedBy() + "'");
        }

        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        // find timesheet linked to this document and unlink it
        List<Invoice> linkedInvoices = this.invoicesFacade.findByInvoiceDocument(db);
        for (Invoice inv : linkedInvoices) {
            inv.setInvoiceDocument(null);
            this.invoicesFacade.edit(inv);
        }

        try {
            PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
            pg.deletePreview(aFile.getId(), id, db.getName(), DocumentPreview.TYPE_TEXT);
            pg.deletePreview(aFile.getId(), id, db.getName(), DocumentPreview.TYPE_PDF);
        } catch (Throwable t) {
            log.warn("Error deleting document preview", t);
        }

        this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument in den Papierkorb verschoben: " + db.getName());

        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_DELETE);
            req.setId(id);

            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request DELETE", t);
        }

        db.setDeleted(true);
        db.setDeletionDate(new Date());
        db.setDeletedBy(context.getCallerPrincipal().getName());
        db.setFolder(aFile.getRootFolder());
        db.bumpVersion(true);
        this.archiveFileDocumentsFacade.edit(db);

        // links of a document in the bin are kept, but hidden
        this.calendarFacade.documentVisibilityChanged(java.util.Collections.singletonList(id));

        DocumentRemovedEvent evt = new DocumentRemovedEvent();
        evt.setDocumentId(id);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(db.getName());
        this.removedDocumentEvent.fireAsync(evt);

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean setDocumentContent(String id, byte[] content) throws Exception {
        return this.setDocumentContent(id, content, true);
    }
    
    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean setDocumentContent(String id, byte[] content, boolean createHistoryEntry) throws Exception {
        // ACL + lock enforced against the authenticated caller; the caller is recorded in the history.
        return this.setDocumentContentImpl(id, content, createHistoryEntry, context.getCallerPrincipal().getName(), true);
    }

    /**
     * Replaces a document's content WITHOUT the per-case ACL / lock check, recording {@code actingUser}
     * as the change author in the case history. Intended ONLY for callers that authorised the operation
     * out-of-band — currently the token-guarded WOPI host for in-browser Office editing, where the
     * access token was minted for {@code actingUser} after a full ACL check. Must NOT be exposed
     * directly over REST.
     *
     * @param id         the document id
     * @param content    the new bytes
     * @param actingUser the principal id recorded as the change author (from the WOPI access token)
     * @return true on success
     * @throws Exception on I/O or persistence failure
     */
    @Override
    public boolean setDocumentContentUnrestricted(String id, byte[] content, String actingUser) throws Exception {
        return this.setDocumentContentImpl(id, content, true, actingUser, false);
    }

    private boolean setDocumentContentImpl(String id, byte[] content, boolean createHistoryEntry, String actingUser, boolean enforceAcl) throws Exception {

        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);

        if (enforceAcl && db.isLocked() && !actingUser.equals(db.getLockedBy())) {
            throw new Exception(db.getName() + " ist gesperrt für Nutzer '" + db.getLockedBy() + "'");
        }

        String aId = db.getArchiveFileKey().getId();
        if (enforceAcl) {
            SecurityUtils.checkGroupsForCase(actingUser, db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));
        }

        if (content != null) {
            db.setSize(content.length);
            db.bumpVersion(true);
            this.archiveFileDocumentsFacade.edit(db);
        }

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aId + System.getProperty("file.separator");
        this.migrateDocument(dst, id, db.getName());

        String dstId = dst + id;
        File dstFile = new File(dstId);

        if (!(dstFile.exists())) {
            throw new Exception("Dokument " + db.getName() + " existiert nicht!");
        }

        ServerFileUtils.writeFile(dstFile, content);

        DocumentPreview txtPreview = new DocumentPreview("");
        try {
            // TEXT preview synchron (fuer Suchindex)
            PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
            txtPreview = pg.updatePreview(aId, db.getId(), db.getName(), DocumentPreview.TYPE_TEXT);

            // PDF preview asynchron
            if (DocumentPreview.supportsPdfPreview(db.getName())) {
                PdfPreviewGenerationRequest pdfRequest = new PdfPreviewGenerationRequest(
                        aId, db.getId(), db.getName(), true
                );
                this.pdfPreviewEvent.fireAsync(pdfRequest);
            }
        } catch (Throwable t) {
            log.error("Error updating document preview", t);
        }

        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_UPDATE);
            req.setArchiveFileId(aId);
            req.setArchiveFileName(db.getArchiveFileKey().getName());
            req.setArchiveFileNumber(db.getArchiveFileKey().getFileNumber());
            req.setFileName(db.getName());
            req.setId(db.getId());
            req.setText(txtPreview.getText());

            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request UPDATE", t);
        }

        if(createHistoryEntry) {
            StringGenerator idGen = new StringGenerator();
            // Explicit-principal overload so the WOPI path records the token's user (not a missing caller).
            this.addCaseHistory(idGen.getID().toString(), db.getArchiveFileKey(), "Dokument geändert: " + db.getName(), actingUser, new Date());
        }

        DocumentUpdatedEvent evt = new DocumentUpdatedEvent();
        evt.setDocumentId(id);
        evt.setCaseId(aId);
        evt.setDocumentName(db.getName());
        this.updatedDocumentEvent.fireAsync(evt);

        return true;
    }

    @Override
    public String getNewDocumentNameUnrestricted(String fileName, Date date, DocumentNameTemplate tpl) throws Exception {
        return getNewDocumentNameImpl(fileName, date, tpl);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public String getNewDocumentName(String fileName, Date date, DocumentNameTemplate tpl) throws Exception {
        return getNewDocumentNameImpl(fileName, date, tpl);
    }

    private String getNewDocumentNameImpl(String fileName, Date date, DocumentNameTemplate tpl) throws Exception {
        try {
            return FileNameGenerator.getFileName(tpl.getPattern(), date, fileName);
        } catch (InvalidSchemaPatternException isp) {
            throw new Exception(isp.getMessage());
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    // OCR runs an external process (ocrmypdf / Stirling PDF) that may take far longer than the transaction
    // timeout for large documents - no transaction must be open while it runs. Reads before and the save
    // afterwards run in their own short transactions (facades / container proxy).
    @TransactionAttribute(NOT_SUPPORTED)
    public boolean performOcr(String docId) throws Exception {

        ArchiveFileDocumentsBean doc = this.archiveFileDocumentsFacade.find(docId);
        if (doc == null) {
            return false;
        }

        if (ServerStringUtils.isEmpty(doc.getName())) {
            return false;
        }

        if (!doc.getName().toLowerCase().endsWith(".pdf")) {
            return false;
        }

        // check lock and permissions before starting a potentially long-running OCR, not only when saving
        String principalId = context.getCallerPrincipal().getName();
        if (doc.isLocked() && !principalId.equals(doc.getLockedBy())) {
            throw new Exception(doc.getName() + " ist gesperrt für Nutzer '" + doc.getLockedBy() + "'");
        }
        String aId = doc.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(principalId, doc.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        // calls through the container proxy, so that each of them gets its own transaction
        ArchiveFileServiceLocal self = this.context.getBusinessObject(ArchiveFileServiceLocal.class);

        ServerSettingsBean s = this.settingsFacade.find("jlawyer.server.observe.ocrcmd");
        String[] cmd = null;
        if (s != null) {
            if (s.getSettingValue().length() > 0) {
                cmd = s.getSettingValue().split(" ");
            }
        }
        if (cmd != null) {

            log.info("performing OCR on document " + docId + " " + doc.getName() + " using ocrmypdf");

            String tmpDir = System.getProperty("java.io.tmpdir");
            if (!tmpDir.endsWith(System.getProperty("file.separator"))) {
                tmpDir = tmpDir + System.getProperty("file.separator");
            }

            // Add the "OCR" prefix to the original file name
            String tmpFileName = tmpDir + System.currentTimeMillis();

            // Create a new File instance with the modified file name in the same directory
            File outputFile = new File(tmpFileName);

            String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
            localBaseDir = localBaseDir.trim();
            if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
                localBaseDir = localBaseDir + System.getProperty("file.separator");
            }

            String src = localBaseDir + "archivefiles" + System.getProperty("file.separator") + doc.getArchiveFileKey().getId() + System.getProperty("file.separator");
            String srcId = src + doc.getId();

            File srcFile = new File(srcId);

            int exitCode = OcrUtils.performOcr(cmd, srcFile, outputFile);
            if (!outputFile.exists()) {
                log.error("OCR failed for file " + srcFile.getAbsolutePath());
                return false;
            } else {
                byte[] ocrFile = ServerFileUtils.readFile(outputFile);
                outputFile.delete();
                if (exitCode < 0) {
                    log.error("OCR failed for file " + srcFile.getAbsolutePath() + ", exit code is " + exitCode);
                    return false;
                } else {
                    return this.saveOcrResult(self, docId, doc.getName(), ocrFile, "ocrmypdf (exit code " + exitCode + ")");
                }
            }
        } else {

            ServerSettingsBean sb = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_STIRLINGPDF_ENDPOINT);
            StirlingPdfAPI pdfApi = null;
            if (sb != null && !ServerStringUtils.isEmpty(sb.getSettingValue())) {

                log.info("performing OCR on document " + docId + " " + doc.getName() + " using Stirling PDF");

                pdfApi = new StirlingPdfAPI(sb.getSettingValue(), 5000, 120000);
                byte[] docContent = self.getDocumentContent(docId);
                if (docContent == null) {
                    return false;
                }

                byte[] ocred = pdfApi.ocrPdf(doc.getName(), docContent);
                if (ocred != null) {
                    return this.saveOcrResult(self, docId, doc.getName(), ocred, "Stirling PDF");
                }
            } else {
                log.info("performing OCR on document " + docId + " " + doc.getName() + " failed because OCR tooling is not configured");
                return false;
            }

        }
        log.info("performing OCR on document " + docId + " " + doc.getName() + " failed");
        return false;

    }

    private boolean saveOcrResult(ArchiveFileServiceLocal self, String docId, String docName, byte[] content, String tool) throws Exception {
        try {
            return self.setDocumentContent(docId, content);
        } catch (Exception ex) {
            log.error("OCR of document " + docId + " " + docName + " using " + tool + " succeeded, but saving the result failed", ex);
            throw ex;
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public byte[] getDocumentContent(String id) throws Exception {

        return getDocumentContentImpl(id, context.getCallerPrincipal().getName());

    }

    private byte[] getDocumentContentImpl(String id, String principalId) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            log.error("Document with id " + id + " does not exist");
            throw new ResourceNotFoundException("Dokument mit ID " + id + " existiert nicht!");
        }
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(principalId, db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aId + System.getProperty("file.separator");

        this.migrateDocument(dst, db.getId(), db.getName());

        String dstId = dst + db.getId();

        File dstFile = new File(dstId);
        if (!(dstFile.exists())) {
            throw new Exception("Dokument " + db.getName() + " existiert nicht!");
        }

        return ServerFileUtils.readFile(dstFile);
    }

    private long getDocumentSize(ArchiveFileDocumentsBean db) {
        String aId = db.getArchiveFileKey().getId();

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aId + System.getProperty("file.separator");

        this.migrateDocument(dst, db.getId(), db.getName());
        String dstId = dst + db.getId();

        File dstFile = new File(dstId);

        if (!(dstFile.exists())) {
            log.error("Dokument " + dst + db.getName() + " existiert nicht!");
            return 0;
        }
        return dstFile.length();

    }

    @Override
    public Collection<ArchiveFileAddressesBean> getArchiveFileAddressesForAddressUnrestricted(String adressId) {

        AddressBean ab = this.addressFacade.find(adressId);
        return this.archiveFileAddressesFacade.findByAddressKey(ab);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileAddressesBean> getArchiveFileAddressesForAddress(String adressId) {

        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(context.getCallerPrincipal().getName());
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + context.getCallerPrincipal().getName(), t);
        }

        AddressBean ab = this.addressFacade.find(adressId);
        List<ArchiveFileAddressesBean> l = this.archiveFileAddressesFacade.findByAddressKey(ab);
        ArrayList<ArchiveFileAddressesBean> l2 = new ArrayList<>();
        for (ArchiveFileAddressesBean aab : l) {

            if (SecurityUtils.checkGroupsForCase(userGroups, aab.getArchiveFileKey(), this.caseGroupsFacade)) {
                l2.add(aab);
            }

        }

        return l2;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean renameDocument(String id, String newName) throws Exception {

        if (newName == null || "".equals(newName)) {
            throw new Exception("Dokumentname darf nicht leer sein!");
        }

        StringGenerator idGen = new StringGenerator();
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);

        if (db.isLocked() && !context.getCallerPrincipal().getName().equals(db.getLockedBy())) {
            throw new Exception(db.getName() + " ist gesperrt für Nutzer '" + db.getLockedBy() + "'");
        }

        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        ArchiveFileDocumentsBean existingDoc = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, newName);
        if (existingDoc != null && !id.equals(existingDoc.getId())) {
            throw new Exception("Dokument " + newName + " existiert bereits in der Akte oder deren Papierkorb - bitte einen anderen Namen wählen!");
        }

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        // a document that is still stored under its name gets its file named by its id before the name changes,
        // otherwise its content can not be found any more
        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aFile.getId() + System.getProperty("file.separator");
        this.migrateDocument(dst, id, db.getName());

        String preview = "";
        PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
        if (pg.previewExists(aFile.getId(), id, db.getName(), DocumentPreview.TYPE_TEXT)) {
            String prv = localBaseDir + "archivefiles-preview" + System.getProperty("file.separator") + aFile.getId() + System.getProperty("file.separator");
            String prvName = prv + db.getName();
            String prvId = prv + id + "." + DocumentPreview.TYPE_TEXT;

            File prvFile = new File(prvName);
            File prvFileId = new File(prvId);
            if (ServerFileUtils.isSimpleName(db.getName()) && prvFile.exists()) {
                prvFile.renameTo(prvFileId);
            }

            if (!prvFileId.exists()) {
                throw new Exception("Dokumentvorschau " + db.getName() + " konnte nicht gefunden werden!");
            }

            preview = ServerFileUtils.readFileAsString(prvFileId);
        }

        this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument umbenannt: " + db.getName() + " (neuer Name: " + newName + ")");

        db.setName(newName);
        db.bumpVersion(true);
        this.archiveFileDocumentsFacade.edit(db);

        this.applyAutomatedDocumentTags(db);

        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_UPDATE);
            req.setArchiveFileId(aFile.getId());
            req.setArchiveFileName(aFile.getName());
            req.setArchiveFileNumber(aFile.getFileNumber());
            req.setFileName(newName);
            req.setId(db.getId());
            req.setText(preview);

            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request ADD", t);
        }

        DocumentUpdatedEvent evt = new DocumentUpdatedEvent();
        evt.setDocumentId(id);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(db.getName());
        this.updatedDocumentEvent.fireAsync(evt);

        return true;
    }

    private ArchiveFileBean getArchiveFileByFileNumberImpl(String fileNumber, boolean roleCheck) throws Exception {

        boolean extension = false;
        String dividerMain = null;
        ServerSettingsBean s = this.settingsFacade.find("jlawyer.server.numbering.ext.enabled");
        if (s != null) {
            try {
                extension = Boolean.parseBoolean(s.getSettingValue());
            } catch (Throwable t) {
                log.error("non-boolean value for jlawyer.server.numbering.ext.enabled: " + s.getSettingValue());
            }

            // extension is enabled
            if (extension) {
                s = this.settingsFacade.find("jlawyer.server.numbering.ext.divider.main");
                if (s != null) {
                    dividerMain = s.getSettingValue();
                    if ("".equals(dividerMain)) {
                        dividerMain = null;
                    }
                }
            }

        }

        try {
            if (dividerMain != null) {
                int i = fileNumber.lastIndexOf(dividerMain);
                if (i > -1) {
                    fileNumber = fileNumber.substring(0, i);
                }
            }
        } catch (Throwable t) {
            log.error("Error getting file number from " + fileNumber + " and divider " + dividerMain);
        }

        List<ArchiveFileBean> result = this.archiveFileFacade.findByFileNumber(fileNumber);
        if (result == null) {
            return null;
        }

        if (result.isEmpty()) {
            return null;
        }

        if (result.size() > 1) {
            throw new Exception("Es wurde mehr als eine Akte mit AZ '" + fileNumber + "' gefunden!");
        }

        ArchiveFileBean aFile = result.get(0);

        if (roleCheck) {
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), result.get(0), this.securityFacade, this.getAllowedGroups(aFile));
        }

        CaseFolder rootFolder = aFile.getRootFolder();
        StringGenerator idGen = new StringGenerator();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName("Dokumente");
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }

        return aFile;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean getArchiveFileByFileNumber(String fileNumber) throws Exception {
        return this.getArchiveFileByFileNumberImpl(fileNumber, true);
    }

    @Override
    public ArchiveFileBean getArchiveFileByFileNumberUnrestricted(String fileNumber) throws Exception {

        return this.getArchiveFileByFileNumberImpl(fileNumber, false);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileHistoryBean addHistory(String archiveFileId, ArchiveFileHistoryBean history) throws Exception {
        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        String princ = context.getCallerPrincipal().getName();
        SecurityUtils.checkGroupsForCase(princ, aFile, this.securityFacade, this.getAllowedGroups(aFile));

        String histId = idGen.getID().toString();
        this.addCaseHistory(histId, aFile, history.getChangeDescription(), princ, history.getChangeDate());

        return this.archiveFileHistoryFacade.find(histId);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setTag(String archiveFileId, ArchiveFileTagsBean tag, boolean active) throws Exception {
        
        if(tag==null) {
            log.warn("Tried to set a null tag on a case - skipping");
            return;
        }
        
        if(tag.getTagName()==null) {
            log.warn("Tried to set a tag with name null on a case - skipping");
            return;
        }
        
        if("".equals(tag.getTagName().trim())) {
            log.warn("Tried to set a tag with an empty name on a case - skipping");
            return;
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        List check = this.archiveFileTagsFacade.findByArchiveFileKeyAndTagName(aFile, tag.getTagName());
        StringGenerator idGen = new StringGenerator();
        String historyText = "";

        if (active) {
            if (check.isEmpty()) {

                String tagId = idGen.getID().toString();
                tag.setId(tagId);
                tag.setArchiveFileKey(aFile);
                if (tag.getDateSet() == null) {
                    tag.setDateSet(new Date());
                }
                this.archiveFileTagsFacade.create(tag);
                if (tag.getTagValue() != null && !tag.getTagValue().isEmpty()) {
                    historyText = "Akten-Etikett gesetzt: " + tag.getTagName() + " = " + tag.getTagValue();
                } else {
                    historyText = "Akten-Etikett gesetzt: " + tag.getTagName();
                }
            } else {
                ArchiveFileTagsBean existing = (ArchiveFileTagsBean) check.get(0);
                if (tag.getTagValue() != null) {
                    String oldValue = existing.getTagValue();
                    existing.setTagValue(tag.getTagValue());
                    existing.setDateSet(new Date());
                    this.archiveFileTagsFacade.edit(existing);
                    if (oldValue != null && !oldValue.isEmpty()) {
                        historyText = "Akten-Etikett geändert: " + tag.getTagName() + " = " + oldValue + " \u2192 " + tag.getTagValue();
                    } else {
                        historyText = "Akten-Etikett gesetzt: " + tag.getTagName() + " = " + tag.getTagValue();
                    }
                } else {
                    historyText = "Akten-Etikett gesetzt: " + tag.getTagName() + " (war bereits gesetzt)";
                }
            }
        } else if (!check.isEmpty()) {
            ArchiveFileTagsBean remove = (ArchiveFileTagsBean) check.get(0);
            this.archiveFileTagsFacade.remove(remove);
            historyText = "Akten-Etikett entfernt: " + tag.getTagName();
        }

        this.addCaseHistory(idGen.getID().toString(), aFile, historyText);

        CaseTagChangedEvent evt = new CaseTagChangedEvent();
        evt.setCaseId(archiveFileId);
        evt.setActive(active);
        evt.setTagName(tag.getTagName());
        evt.setTagValue(tag.getTagValue());
        this.caseTagChangedEvent.fireAsync(evt);

    }

    @Override
    public void setDocumentTagUnrestricted(String documentId, DocumentTagsBean tag, boolean active) throws Exception {
        ArrayList<String> documentIds=new ArrayList<>();
        documentIds.add(documentId);
        this.setDocumentTagImpl(documentIds, tag, active, false);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setDocumentTag(String documentId, DocumentTagsBean tag, boolean active) throws Exception {
        ArrayList<String> documentIds=new ArrayList<>();
        documentIds.add(documentId);
        this.setDocumentTagImpl(documentIds, tag, active, true);
    }

    private void setDocumentTagImpl(List<String> documentIds, DocumentTagsBean tag, boolean active, boolean roleCheck) throws Exception {
        
        if (documentIds == null || documentIds.isEmpty()) {
            return;
        }
        
        if(tag==null) {
            log.warn("Tried to set a null tag on a document - skipping");
            return;
        }
        
        if(tag.getTagName()==null) {
            log.warn("Tried to set a tag with name null on a document - skipping");
            return;
        }
        
        if("".equals(tag.getTagName().trim())) {
            log.warn("Tried to set a tag with an empty name on a document - skipping");
            return;
        }

        StringGenerator idGen = new StringGenerator();
        ArrayList<String> allowedCases=new ArrayList<>();
        
        for (String documentId : documentIds) {
            ArchiveFileDocumentsBean aFile = this.archiveFileDocumentsFacade.find(documentId);

            // cache case permission
            if (roleCheck && !allowedCases.contains(aFile.getArchiveFileKey().getId())) {
                SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aFile.getArchiveFileKey()));
                allowedCases.add(aFile.getArchiveFileKey().getId());
            }

            List check = this.documentTagsFacade.findByDocumentKeyAndTagName(aFile, tag.getTagName());
            
            String historyText = "";

            if (active) {
                if (check.isEmpty()) {

                    String tagId = idGen.getID().toString();
                    DocumentTagsBean newTag=new DocumentTagsBean(tagId);
                    newTag.setArchiveFileKey(aFile);
                    if (tag.getDateSet() == null) {
                        newTag.setDateSet(new Date());
                    } else {
                        newTag.setDateSet(tag.getDateSet());
                    }
                    newTag.setTagName(tag.getTagName());
                    newTag.setTagValue(tag.getTagValue());
                    this.documentTagsFacade.create(newTag);
                    if (tag.getTagValue() != null && !tag.getTagValue().isEmpty()) {
                        historyText = "Dokument-Etikett gesetzt an " + aFile.getName() + ": " + newTag.getTagName() + " = " + tag.getTagValue();
                    } else {
                        historyText = "Dokument-Etikett gesetzt an " + aFile.getName() + ": " + newTag.getTagName();
                    }
                } else {
                    DocumentTagsBean existing = (DocumentTagsBean) check.get(0);
                    if (tag.getTagValue() != null) {
                        String oldValue = existing.getTagValue();
                        existing.setTagValue(tag.getTagValue());
                        existing.setDateSet(new Date());
                        this.documentTagsFacade.edit(existing);
                        if (oldValue != null && !oldValue.isEmpty()) {
                            historyText = "Dokument-Etikett geändert an " + aFile.getName() + ": " + tag.getTagName() + " = " + oldValue + " \u2192 " + tag.getTagValue();
                        } else {
                            historyText = "Dokument-Etikett gesetzt an " + aFile.getName() + ": " + tag.getTagName() + " = " + tag.getTagValue();
                        }
                    }
                }
            } else if (!check.isEmpty()) {
                DocumentTagsBean remove = (DocumentTagsBean) check.get(0);
                this.documentTagsFacade.remove(remove);
                historyText = "Dokument-Etikett entfernt von " + aFile.getName() + ": " + tag.getTagName();
            }

            this.addCaseHistory(idGen.getID().toString(), aFile.getArchiveFileKey(), historyText);

            DocumentTagChangedEvent evt = new DocumentTagChangedEvent();
            evt.setCaseId(aFile.getArchiveFileKey().getId());
            evt.setDocumentId(documentId);
            evt.setActive(active);
            evt.setTagName(tag.getTagName());
            evt.setTagValue(tag.getTagValue());
            this.docTagChangedEvent.fireAsync(evt);
        }

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setDocumentTags(List<String> documentIds, DocumentTagsBean tag, boolean active) throws Exception {
        this.setDocumentTagImpl(documentIds, tag, active, true);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileTagsBean> getTags(String archiveFileId) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);

        // just knowing the tags is likely not critical, but checking costs time
        // therefore, no security check here
        return this.archiveFileTagsFacade.findByArchiveFileKey(aFile);
    }

    @Override
    public Collection<ArchiveFileTagsBean> getTagsUnrestricted(String archiveFileId) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        return this.archiveFileTagsFacade.findByArchiveFileKey(aFile);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<CaseLinkDTO> getCaseLinks(String archiveFileId) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        if (aFile == null) {
            throw new Exception("Akte mit ID " + archiveFileId + " existiert nicht!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        List<CaseLinkDTO> links = this.caseLinkFacade.findDTOsByCase(archiveFileId);
        if (links.isEmpty()) {
            return links;
        }

        // a link must not widen access: cases the user may not see are dropped silently, so
        // neither their existence nor their file number is disclosed
        List<String> candidateIds = new ArrayList<>();
        for (CaseLinkDTO link : links) {
            candidateIds.add(link.getOtherCaseId());
        }
        List<String> allowedIds = SecurityUtils.filterAllowedCases(context.getCallerPrincipal().getName(), candidateIds, this.securityFacade);

        List<CaseLinkDTO> allowedLinks = new ArrayList<>();
        for (CaseLinkDTO link : links) {
            if (allowedIds.contains(link.getOtherCaseId())) {
                allowedLinks.add(link);
            }
        }
        return allowedLinks;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseLinkDTO linkCases(String archiveFileId, String otherArchiveFileId, String description) throws Exception {
        if (archiveFileId == null || otherArchiveFileId == null) {
            throw new Exception("Es wurden nicht zwei Akten angegeben!");
        }
        if (archiveFileId.equals(otherArchiveFileId)) {
            throw new Exception("Eine Akte kann nicht mit sich selbst verknüpft werden!");
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        if (aFile == null) {
            throw new Exception("Akte mit ID " + archiveFileId + " existiert nicht!");
        }
        ArchiveFileBean otherFile = this.archiveFileFacade.find(otherArchiveFileId);
        if (otherFile == null) {
            throw new Exception("Akte mit ID " + otherArchiveFileId + " existiert nicht!");
        }

        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        List<String> allowedIds = SecurityUtils.filterAllowedCases(context.getCallerPrincipal().getName(),
                Collections.singletonList(otherArchiveFileId), this.securityFacade);
        if (!allowedIds.contains(otherArchiveFileId)) {
            throw new CaseAccessDeniedException("Nutzer " + context.getCallerPrincipal().getName() + " ist für die zu verknüpfende Akte nicht zugriffsberechtigt!");
        }

        // the link is symmetric and stored once - normalising the order lets the unique index
        // reject a duplicate no matter which side the user linked from
        String[] pair = CaseLink.normalisePair(archiveFileId, otherArchiveFileId);
        ArchiveFileBean caseA = pair[0].equals(archiveFileId) ? aFile : otherFile;
        ArchiveFileBean caseB = pair[0].equals(archiveFileId) ? otherFile : aFile;

        if (this.caseLinkFacade.findByPair(caseA.getId(), caseB.getId()) != null) {
            throw new CaseLinkExistsException("Die Akten " + aFile.getFileNumber() + " und " + otherFile.getFileNumber() + " sind bereits verknüpft!");
        }

        StringGenerator idGen = new StringGenerator();
        CaseLink link = new CaseLink();
        link.setId(idGen.getID().toString());
        link.setCaseA(caseA);
        link.setCaseB(caseB);
        link.setDescription(description);
        link.setDateCreated(new Date());
        link.setCreatedBy(context.getCallerPrincipal().getName());
        this.caseLinkFacade.create(link);

        this.addCaseHistory(idGen.getID().toString(), aFile, "Akte verknüpft mit " + caseDescription(otherFile));
        this.addCaseHistory(idGen.getID().toString(), otherFile, "Akte verknüpft mit " + caseDescription(aFile));

        return new CaseLinkDTO(link.getId(), link.getDescription(), link.getDateCreated(), link.getCreatedBy(),
                otherFile.getId(), otherFile.getFileNumberMain(), otherFile.getFileNumberExtension(),
                otherFile.getName(), otherFile.getReason(), otherFile.isArchived());
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateCaseLinkDescription(String linkId, String description) throws Exception {
        CaseLink link = this.caseLinkFacade.find(linkId);
        if (link == null) {
            throw new Exception("Verknüpfung mit ID " + linkId + " existiert nicht!");
        }
        this.checkLinkAccess(link);

        link.setDescription(description);
        this.caseLinkFacade.edit(link);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void unlinkCases(String linkId) throws Exception {
        CaseLink link = this.caseLinkFacade.find(linkId);
        if (link == null) {
            throw new Exception("Verknüpfung mit ID " + linkId + " existiert nicht!");
        }
        this.checkLinkAccess(link);

        ArchiveFileBean caseA = link.getCaseA();
        ArchiveFileBean caseB = link.getCaseB();
        this.caseLinkFacade.remove(link);

        StringGenerator idGen = new StringGenerator();
        this.addCaseHistory(idGen.getID().toString(), caseA, "Verknüpfung mit " + caseDescription(caseB) + " entfernt");
        this.addCaseHistory(idGen.getID().toString(), caseB, "Verknüpfung mit " + caseDescription(caseA) + " entfernt");
    }

    /**
     * Requires the caller to be allowed on at least one of the two linked cases - either side of a
     * symmetric link may maintain it.
     */
    private void checkLinkAccess(CaseLink link) throws Exception {
        List<String> caseIds = new ArrayList<>();
        caseIds.add(link.getCaseA().getId());
        caseIds.add(link.getCaseB().getId());
        List<String> allowedIds = SecurityUtils.filterAllowedCases(context.getCallerPrincipal().getName(), caseIds, this.securityFacade);
        if (allowedIds.isEmpty()) {
            throw new CaseAccessDeniedException("Nutzer " + context.getCallerPrincipal().getName() + " ist für die verknüpften Akten nicht zugriffsberechtigt!");
        }
    }

    private String caseDescription(ArchiveFileBean aFile) {
        if (aFile.getName() == null || "".equals(aFile.getName().trim())) {
            return aFile.getFileNumber();
        }
        return aFile.getFileNumber() + " (" + aFile.getName() + ")";
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public HashMap<String, ArrayList<ArchiveFileTagsBean>> getTags(List<String> archiveFileId) throws Exception {

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        HashMap<String, ArrayList<ArchiveFileTagsBean>> returnList = new HashMap<>();
        if (allowedCases == null) {
            return returnList;
        }

        for (String aId : archiveFileId) {
            if (allowedCases.contains(aId)) {
                ArchiveFileBean aFile = this.archiveFileFacade.find(aId);
                List resultList = this.archiveFileTagsFacade.findByArchiveFileKey(aFile);
                returnList.put(aId, new ArrayList<>(resultList));
            }
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<DocumentTagsBean> getDocumentTags(String documentId) throws Exception {
        ArchiveFileDocumentsBean aFile = this.archiveFileDocumentsFacade.find(documentId);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aFile.getArchiveFileKey()));

        List resultList = this.documentTagsFacade.findByDocumentKey(aFile);
        return resultList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public HashMap<String, ArrayList<DocumentTagsBean>> getDocumentTags(List<String> documentId) throws Exception {

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        HashMap<String, ArrayList<DocumentTagsBean>> returnList = new HashMap<>();
        if (allowedCases == null) {
            return returnList;
        }

        for (String dId : documentId) {
            ArchiveFileDocumentsBean aFile = this.archiveFileDocumentsFacade.find(dId);
            if (allowedCases.contains(aFile.getArchiveFileKey().getId())) {
                List resultList = this.documentTagsFacade.findByDocumentKey(aFile);
                returnList.put(dId, new ArrayList<>(resultList));
            }
        }

        return returnList;

    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<String> searchTagsInUse() {

        JDBCUtils utils = new JDBCUtils();
        ArrayList<String> list = new ArrayList<>();
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select distinct(tagName) from case_tags order by tagName asc"); ResultSet rs = st.executeQuery()) {

            while (rs.next()) {
                String t = rs.getString(1);
                list.add(t);
            }
        } catch (SQLException sqle) {
            log.error("Error finding tags in use", sqle);
            throw new EJBException("Aktuelle genutzte Etiketten konnten nicht gefunden werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<String> searchDocumentTagsInUse() {

        JDBCUtils utils = new JDBCUtils();
        ArrayList<String> list = new ArrayList<>();
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select distinct(tagName) from document_tags order by tagName asc"); ResultSet rs = st.executeQuery();) {

            while (rs.next()) {
                String t = rs.getString(1);
                list.add(t);
            }
        } catch (SQLException sqle) {
            log.error("Error finding tags in use", sqle);
            throw new EJBException("Aktuelle genutzte Etiketten konnten nicht gefunden werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int renameCaseTagName(String oldName, String newName) {
        return this.archiveFileTagsFacade.renameTagName(oldName, newName);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int renameCaseTagValue(String tagName, String oldValue, String newValue) {
        return this.archiveFileTagsFacade.renameTagValue(tagName, oldValue, newValue);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int deleteCaseTagsByNameAndValue(String tagName, String tagValue) {
        return this.archiveFileTagsFacade.deleteByTagNameAndTagValue(tagName, tagValue);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int deleteCaseTagsByName(String tagName) {
        return this.archiveFileTagsFacade.deleteByTagName(tagName);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int renameDocumentTagName(String oldName, String newName) {
        return this.documentTagsFacade.renameTagName(oldName, newName);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int renameDocumentTagValue(String tagName, String oldValue, String newValue) {
        return this.documentTagsFacade.renameTagValue(tagName, oldValue, newValue);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int deleteDocumentTagsByNameAndValue(String tagName, String tagValue) {
        return this.documentTagsFacade.deleteByTagNameAndTagValue(tagName, tagValue);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public int deleteDocumentTagsByName(String tagName) {
        return this.documentTagsFacade.deleteByTagName(tagName);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean[] searchEnhanced(String query, boolean withArchive, String[] tagName, String[] documentTagNames) {

        if (query == null) {
            query = "";
        }

        query = query.trim();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;

        boolean withTag = false;
        if (tagName != null && tagName.length > 0) {
            if (tagName.length == 1 && "".equals(tagName[0])) {
                withTag = false;
            } else {
                withTag = true;
            }

        }

        boolean withDocumentTag = false;
        if (documentTagNames != null && documentTagNames.length > 0) {
            if (documentTagNames.length == 1 && "".equals(documentTagNames[0])) {
                withDocumentTag = false;
            } else {
                withDocumentTag = true;
            }

        }

        if (withTag || withDocumentTag) {
            if (tagName == null || tagName.length == 0) {
                tagName = new String[]{"some-non-existing-string"};
            }

            if (documentTagNames == null || documentTagNames.length == 0) {
                documentTagNames = new String[]{"some-non-existing-string"};
            }
        }

        ArrayList<ArchiveFileBean> list = new ArrayList<>();
        try {
            con = utils.getConnection();
            String wildCard = "%" + StringUtils.germanToUpperCase(query) + "%";
            String fileNumberWildCard = normalizedFileNumberWildcard(query, wildCard);

            if (withArchive) {
                // with archive
                if (withTag || withDocumentTag) {

                    String inClauseCase = "?";
                    if (withTag) {
                        inClauseCase = "";
                        for (String t : tagName) {
                            inClauseCase = inClauseCase + ",?";
                        }
                    }
                    String inClauseDoc = "?";
                    if (withDocumentTag) {
                        inClauseDoc = "";
                        for (String t : documentTagNames) {
                            inClauseDoc = inClauseDoc + ",?";
                        }
                    }
                    inClauseCase = inClauseCase.replaceFirst(",", "");
                    inClauseDoc = inClauseDoc.replaceFirst(",", "");

                    // with archive and tag
                    //st = con.prepareStatement("select distinct(cases.id) from cases, case_tags, case_documents, document_tags where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ?) and ((case_tags.tagName in (" + inClauseCase + ") and case_tags.archiveFileKey=cases.id) or (document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id))");
                    st = con.prepareStatement("select distinct(cases.id) from cases \n"
                            + "left join case_tags on (case_tags.archiveFileKey=cases.id and case_tags.tagName in (" + inClauseCase + ")) \n"
                            + "left join case_documents on (case_documents.archiveFileKey=cases.id and case_documents.deleted=0) \n"
                            + "left join document_tags on (document_tags.documentKey=case_documents.id and document_tags.tagName in (" + inClauseDoc + ")) \n"
                            + "where not (case_tags.tagName is null and document_tags.tagName is null) and (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(cases.custom1) like ? or ucase(cases.custom2) like ? or ucase(cases.custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + ")");

                    int index = 1;
                    for (String t : tagName) {
                        st.setString(index, t);
                        index = index + 1;
                    }
                    for (String t : documentTagNames) {
                        st.setString(index, t);
                        index = index + 1;
                    }
                    st.setString(index, wildCard);
                    st.setString(index + 1, wildCard);
                    st.setString(index + 2, wildCard);
                    st.setString(index + 3, wildCard);
                    st.setString(index + 4, wildCard);
                    st.setString(index + 5, wildCard);
                    st.setString(index + 6, wildCard);
                    st.setString(index + 7, wildCard);
                    st.setString(index + 8, wildCard);
                    st.setString(index + 9, wildCard);
                    st.setString(index + 10, fileNumberWildCard);

                } else {
                    // with archive but no tag
                    st = con.prepareStatement(PS_SEARCHENHANCED_2);
                    st.setString(1, wildCard);
                    st.setString(2, wildCard);
                    st.setString(3, wildCard);
                    st.setString(4, wildCard);
                    st.setString(5, wildCard);
                    st.setString(6, wildCard);
                    st.setString(7, wildCard);
                    st.setString(8, wildCard);
                    st.setString(9, wildCard);
                    st.setString(10, wildCard);
                    st.setString(11, fileNumberWildCard);
                    st.setString(12, wildCard);
                }
            } else // without archive
            if (withTag || withDocumentTag) {

                String inClauseCase = "?";
                if (withTag) {
                    inClauseCase = "";
                    for (String t : tagName) {
                        inClauseCase = inClauseCase + ",?";
                    }
                }
                String inClauseDoc = "?";
                if (withDocumentTag) {
                    inClauseDoc = "";
                    for (String t : documentTagNames) {
                        inClauseDoc = inClauseDoc + ",?";
                    }
                }
                inClauseCase = inClauseCase.replaceFirst(",", "");
                inClauseDoc = inClauseDoc.replaceFirst(",", "");

                // without archive and with tag
                //st = con.prepareStatement("select distinct(cases.id) from cases, case_tags, case_documents, document_tags where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ?) and archived=0 and ((case_tags.tagName in (" + inClauseCase + ") and case_tags.archiveFileKey=cases.id) or (document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id))");
                st = con.prepareStatement("select distinct(cases.id) from cases \n"
                        + "left join case_tags on (case_tags.archiveFileKey=cases.id and case_tags.tagName in (" + inClauseCase + ")) \n"
                        + "left join case_documents on (case_documents.archiveFileKey=cases.id and case_documents.deleted=0) \n"
                        + "left join document_tags on (document_tags.documentKey=case_documents.id and document_tags.tagName in (" + inClauseDoc + ")) \n"
                        + "where cases.archived=0 and not (case_tags.tagName is null and document_tags.tagName is null) and (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(cases.custom1) like ? or ucase(cases.custom2) like ? or ucase(cases.custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + ")");

                int index = 1;
                for (String t : tagName) {
                    st.setString(index, t);
                    index = index + 1;
                }
                for (String t : documentTagNames) {
                    st.setString(index, t);
                    index = index + 1;
                }
                st.setString(index, wildCard);
                st.setString(index + 1, wildCard);
                st.setString(index + 2, wildCard);
                st.setString(index + 3, wildCard);
                st.setString(index + 4, wildCard);
                st.setString(index + 5, wildCard);
                st.setString(index + 6, wildCard);
                st.setString(index + 7, wildCard);
                st.setString(index + 8, wildCard);
                st.setString(index + 9, wildCard);
                st.setString(index + 10, fileNumberWildCard);
            } else {
                // without archive and no tag
                st = con.prepareStatement(PS_SEARCHENHANCED_4);
                st.setString(1, wildCard);
                st.setString(2, wildCard);
                st.setString(3, wildCard);
                st.setString(4, wildCard);
                st.setString(5, wildCard);
                st.setString(6, wildCard);
                st.setString(7, wildCard);
                st.setString(8, wildCard);
                st.setString(9, wildCard);
                st.setString(10, wildCard);
                st.setString(11, fileNumberWildCard);
                st.setString(12, wildCard);
            }

            rs = st.executeQuery();

            while (rs.next()) {
                String id = rs.getString(1);
                if (allowedCases.contains(id)) {
                    ArchiveFileBean dto = this.archiveFileFacade.find(id);
                    list.add(dto);
                }

            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (con != null) {
                    con.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return (ArchiveFileBean[]) list.toArray(new ArchiveFileBean[list.size()]);
    }

    /**
     * Builds the LIKE parameter for {@link #SQL_COND_FILENUMBER_NORMALIZED}: the upper-cased search term with the
     * same separator characters removed that are stripped from the file number in SQL ('/', '-', '.', ' ', '_').
     * If nothing remains after normalization (e.g. the search term consists of separators only), the regular
     * wildcard is returned, so the condition behaves like the plain file number match.
     */
    private static String normalizedFileNumberWildcard(String query, String fallbackWildCard) {
        if (query == null) {
            return fallbackWildCard;
        }
        String normalized = StringUtils.germanToUpperCase(query).replaceAll("[/\\-. _]", "");
        if (normalized.isEmpty()) {
            return fallbackWildCard;
        }
        return "%" + normalized + "%";
    }

    /**
     * Builds a SQL condition fragment for tag name matching with optional tag-value filtering.
     * Returns a condition like: (tagAlias.tagName IN (?, ?) OR (tagAlias.tagName = ? AND tagAlias.tag_value IN (?, ?)))
     * and populates the params list with the corresponding parameter values.
     */
    private String buildTagCondition(String tagAlias, String[] tagNames, HashMap<String, String[]> tagValues, List<String> params) {
        if (tagValues == null || tagValues.isEmpty()) {
            // No value filtering - use simple IN clause
            StringBuilder sb = new StringBuilder();
            for (String t : tagNames) {
                sb.append(",?");
                params.add(t);
            }
            return tagAlias + ".tagName IN (" + sb.toString().replaceFirst(",", "") + ")";
        }

        // Separate boolean tags from value-filtered tags
        List<String> booleanTags = new ArrayList<>();
        for (String t : tagNames) {
            if (!tagValues.containsKey(t)) {
                booleanTags.add(t);
            }
        }

        StringBuilder condition = new StringBuilder("(");
        boolean first = true;

        if (!booleanTags.isEmpty()) {
            StringBuilder inClause = new StringBuilder();
            for (String t : booleanTags) {
                inClause.append(",?");
                params.add(t);
            }
            condition.append(tagAlias).append(".tagName IN (").append(inClause.toString().replaceFirst(",", "")).append(")");
            first = false;
        }

        for (String t : tagNames) {
            if (tagValues.containsKey(t)) {
                String[] values = tagValues.get(t);
                if (values != null && values.length > 0) {
                    if (!first) condition.append(" OR ");
                    condition.append("(").append(tagAlias).append(".tagName = ?");
                    params.add(t);
                    StringBuilder valClause = new StringBuilder();
                    for (String v : values) {
                        valClause.append(",?");
                        params.add(v);
                    }
                    condition.append(" AND ").append(tagAlias).append(".tag_value IN (").append(valClause.toString().replaceFirst(",", "")).append("))");
                    first = false;
                }
            }
        }

        condition.append(")");
        return condition.toString();
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean[] searchEnhanced(String query, boolean withArchive, String[] tagName, String[] documentTagNames, HashMap<String, String[]> caseTagValues, HashMap<String, String[]> documentTagValues) {

        if (caseTagValues == null && documentTagValues == null) {
            return searchEnhanced(query, withArchive, tagName, documentTagNames);
        }

        if (query == null) {
            query = "";
        }

        query = query.trim();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;

        boolean withTag = false;
        if (tagName != null && tagName.length > 0) {
            if (!(tagName.length == 1 && "".equals(tagName[0]))) {
                withTag = true;
            }
        }

        boolean withDocumentTag = false;
        if (documentTagNames != null && documentTagNames.length > 0) {
            if (!(documentTagNames.length == 1 && "".equals(documentTagNames[0]))) {
                withDocumentTag = true;
            }
        }

        if (withTag || withDocumentTag) {
            if (tagName == null || tagName.length == 0) {
                tagName = new String[]{"some-non-existing-string"};
            }
            if (documentTagNames == null || documentTagNames.length == 0) {
                documentTagNames = new String[]{"some-non-existing-string"};
            }
        }

        ArrayList<ArchiveFileBean> list = new ArrayList<>();
        try {
            con = utils.getConnection();
            String wildCard = "%" + StringUtils.germanToUpperCase(query) + "%";
            String fileNumberWildCard = normalizedFileNumberWildcard(query, wildCard);

            if (withTag || withDocumentTag) {
                List<String> params = new ArrayList<>();
                String caseTagCond = buildTagCondition("case_tags", tagName, caseTagValues, params);
                String docTagCond = buildTagCondition("document_tags", documentTagNames, documentTagValues, params);

                String archiveFilter = withArchive ? "" : "cases.archived=0 and ";

                st = con.prepareStatement("select distinct(cases.id) from cases \n"
                        + "left join case_tags on (case_tags.archiveFileKey=cases.id and " + caseTagCond + ") \n"
                        + "left join case_documents on (case_documents.archiveFileKey=cases.id and case_documents.deleted=0) \n"
                        + "left join document_tags on (document_tags.documentKey=case_documents.id and " + docTagCond + ") \n"
                        + "where " + archiveFilter + "not (case_tags.tagName is null and document_tags.tagName is null) and (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(cases.custom1) like ? or ucase(cases.custom2) like ? or ucase(cases.custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + ")");

                int index = 1;
                for (String p : params) {
                    st.setString(index++, p);
                }
                for (int i = 0; i < 10; i++) {
                    st.setString(index++, wildCard);
                }
                st.setString(index++, fileNumberWildCard);
            } else {
                if (withArchive) {
                    st = con.prepareStatement(PS_SEARCHENHANCED_2);
                } else {
                    st = con.prepareStatement(PS_SEARCHENHANCED_4);
                }
                for (int i = 1; i <= 10; i++) {
                    st.setString(i, wildCard);
                }
                st.setString(11, fileNumberWildCard);
                st.setString(12, wildCard);
            }

            rs = st.executeQuery();
            while (rs.next()) {
                String id = rs.getString(1);
                if (allowedCases.contains(id)) {
                    ArchiveFileBean dto = this.archiveFileFacade.find(id);
                    list.add(dto);
                }
            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try { if (rs != null) rs.close(); } catch (Throwable t) { log.error(t); }
            try { if (st != null) st.close(); } catch (Throwable t) { log.error(t); }
            try { if (con != null) con.close(); } catch (Throwable t) { log.error(t); }
        }

        return (ArchiveFileBean[]) list.toArray(new ArchiveFileBean[list.size()]);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public DocumentPreview getDocumentPreview(String id, String previewType) throws Exception {

        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            log.error("Document with id " + id + " does not exist");
            throw new ResourceNotFoundException("Dokument mit ID " + id + " existiert nicht!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(db.getArchiveFileKey()));

        return this.getDocumentPreviewImpl(id, previewType);
    }

    /**
     * Returns a document preview without any permission check - callers must have checked case access before.
     */
    private DocumentPreview getDocumentPreviewImpl(String id, String previewType) throws Exception {

        ServerSettingsBean sb = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_STIRLINGPDF_ENDPOINT);
        StirlingPdfAPI pdfApi = null;
        if (sb != null && !ServerStringUtils.isEmpty(sb.getSettingValue())) {
            pdfApi = new StirlingPdfAPI(sb.getSettingValue(), 5000, 120000);
        }

        PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, pdfApi);
        return pg.getDocumentPreview(id, previewType);

    }

    @Override
    @RolesAllowed({"loginRole"})
    public Date[] getHistoryInterval(String principalId) {
        JDBCUtils utils = new JDBCUtils();
        ResultSet rs = null;
        PreparedStatement st = null;
        Date[] result = new Date[2];
        result[0] = new Date();
        result[1] = new Date();
        try (Connection con = utils.getConnection()) {

            if (principalId == null || "".equalsIgnoreCase(principalId)) {
                st = con.prepareStatement("select min(changeDate) as minDate, max(changeDate) as maxDate from case_history");
            } else {
                st = con.prepareStatement("select min(changeDate) as minDate, max(changeDate) as maxDate from case_history where principal = ?");
                st.setString(1, principalId);
            }
            rs = st.executeQuery();

            if (rs.next()) {
                Date minDateTest = rs.getTimestamp("minDate");
                if (minDateTest == null) {
                    minDateTest = new Date();
                }
                Date maxDateTest = rs.getTimestamp("maxDate");
                if (maxDateTest == null) {
                    maxDateTest = new Date();
                }

                Date minDate = new Date(minDateTest.getTime());
                Date maxDate = new Date(maxDateTest.getTime());

                result[0] = minDate;
                result[1] = maxDate;
            }
        } catch (SQLException sqle) {
            log.error("Error getting maxDate/minDate from history", sqle);
            throw new EJBException("Historie konnte nicht geladen werden", sqle);
        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return result;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileHistoryBean> getHistoryByDateInterval(Date fromDate, Date toDate, int limit) {
        return filterHistory(this.archiveFileHistoryFacade.findByDateInterval(fromDate, toDate, limit), context.getCallerPrincipal().getName());
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileHistoryBean> getHistoryByPrincipalAndDateInterval(String principal, Date fromDate, Date toDate, int limit) {
        return filterHistory(this.archiveFileHistoryFacade.findByPrincipalAndDateInterval(principal, fromDate, toDate, limit), context.getCallerPrincipal().getName());
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileHistoryBean> searchHistory(Date fromDate, Date toDate, List<String> principals, String caseQuery, String textQuery, int limit) throws Exception {
        String caller = context.getCallerPrincipal().getName();
        List<String> groupIds = SecurityUtils.getGroupIdsForUser(caller, this.securityFacade);
        return this.archiveFileHistoryFacade.search(fromDate, toDate, principals, caseQuery, textQuery, groupIds, limit);
    }

    private List<ArchiveFileHistoryBean> filterHistory(List<ArchiveFileHistoryBean> inputList, String principalId) {
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }

        if (inputList == null) {
            return inputList;
        }

        ArrayList<ArchiveFileHistoryBean> outputList = new ArrayList<>();
        for (ArchiveFileHistoryBean h : inputList) {

            if (SecurityUtils.checkGroupsForCase(userGroups, h.getArchiveFileKey(), this.caseGroupsFacade)) {
                outputList.add(h);
            }

        }
        return outputList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileBean> getLastChanged(int limit) {

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        List<ArchiveFileBean> returnList = new ArrayList<>();
        // use 5 times the limit, because we then restrict further based on permissions
        List<ArchiveFileBean> changedList = this.archiveFileFacade.findLastChangedNonArchived(5 * limit);
        for (ArchiveFileBean changedCase : changedList) {
            if (allowedCases.contains(changedCase.getId())) {
                returnList.add(changedCase);
            }
            if (returnList.size() >= limit) {
                break;
            }
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public String[] previewCaseNumbering(String pattern, int startFrom, int increment, boolean extension, String dividerMain, String dividerExt, boolean bPrefix, String prefix, boolean bSuffix, String suffix, boolean userAbbr, boolean groupAbbr) throws Exception {
        ArrayList<String> existing = new ArrayList<>();
        ArrayList<String> previews = new ArrayList<>();

        AppUserBean user = this.sysFacade.getUser(context.getCallerPrincipal().getName());
        String usr = user.getAbbreviation();
        if (usr == null || "".equalsIgnoreCase(usr)) {
            usr = "JOHN";
        }

        String grp = "GRUPPE";
        if (user.getPrimaryGroup() != null) {
            if (user.getPrimaryGroup().getAbbreviation() != null && (user.getPrimaryGroup().getAbbreviation().length() > 0)) {
                grp = user.getPrimaryGroup().getAbbreviation();
            }
        }

        String ext = CaseNumberGenerator.getExtension(extension, dividerMain, dividerExt, bPrefix, prefix, bSuffix, suffix, userAbbr, usr, groupAbbr, "GRUPPE");

        Date now = new Date();
        try {

            for (int i = 0; i < 3; i++) {
                String next = CaseNumberGenerator.getNextCaseNumber(existing, pattern, now, startFrom, increment);
                existing.add(next);
                previews.add(next + ext);
            }

            Date now2 = new Date(System.currentTimeMillis() + 24l * 60l * 60l * 1000l);
            for (int i = 0; i < 3; i++) {
                String next = CaseNumberGenerator.getNextCaseNumber(existing, pattern, now2, startFrom, increment);
                existing.add(next);
                previews.add(next + ext);
            }

            Date now3 = new Date(System.currentTimeMillis() + 24l * 60l * 60l * 1000l + 31l * 24l * 60l * 60l * 1000l);
            for (int i = 0; i < 3; i++) {
                String next = CaseNumberGenerator.getNextCaseNumber(existing, pattern, now3, startFrom, increment);
                existing.add(next);
                previews.add(next + ext);
            }

            Date now4 = new Date(now3.getTime() + 366l * 24l * 60l * 60l * 1000l);
            for (int i = 0; i < 3; i++) {
                String next = CaseNumberGenerator.getNextCaseNumber(existing, pattern, now4, startFrom, increment);
                existing.add(next);
                previews.add(next + ext);
            }

            return previews.toArray(new String[0]);

        } catch (InvalidSchemaPatternException icpe) {
            throw new Exception(icpe.getMessage());
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileBean> getAllWithMissingCalendarEntries() {
        JDBCUtils utils = new JDBCUtils();
        ArrayList<ArchiveFileBean> list = new ArrayList<>();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select id from cases where archived=0 and id not in (select archiveFileKey from case_events where done=0) order by fileNumber asc"); ResultSet rs = st.executeQuery()) {

            while (rs.next()) {
                String id = rs.getString(1);

                if (allowedCases.contains(id)) {

                    ArchiveFileBean dto = this.archiveFileFacade.find(id);
                    list.add(dto);
                }

            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Wiedervorlagensuche konnte nicht ausgeführt werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileBean> getAllWithMissingCalendarEntries(int type) throws Exception {

        if (type != ArchiveFileReviewsBean.EVENTTYPE_EVENT && type != ArchiveFileReviewsBean.EVENTTYPE_RESPITE && type != ArchiveFileReviewsBean.EVENTTYPE_FOLLOWUP) {
            throw new Exception("Ungültige Typangabe für Kalendereinträge!");
        }

        JDBCUtils utils = new JDBCUtils();
        ArrayList<ArchiveFileBean> list = new ArrayList<>();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select id from cases where archived=0 and id not in (select archiveFileKey from case_events where done=0 and eventType=?) order by fileNumber asc")) {

            st.setInt(1, type);
            ResultSet rs = st.executeQuery();
            while (rs.next()) {
                String id = rs.getString(1);

                if (allowedCases.contains(id)) {

                    ArchiveFileBean dto = this.archiveFileFacade.find(id);
                    list.add(dto);
                }

            }
            try {
                rs.close();
            } catch (Throwable t) {
                log.error("unable to close resultset: " + t.getMessage());
            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Wiedervorlagensuche konnte nicht ausgeführt werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public DataBucket loadHtmlCaseExport(List<String> caseIds) throws Exception {

        // the folder name is visible in the archive and not unique, exports of several users must not share a folder
        File exportRoot = Files.createTempDirectory("caseexport").toFile();
        String uniqueDirName = new SimpleDateFormat("yyyy-MM-dd_HHmmss").format(new Date()) + "-Aktenexport";
        String tmpDir = new File(exportRoot, uniqueDirName).getPath();
        try {
            List<String> exportedFolderNames = new ArrayList<>();
            List<ArchiveFileBean> cases = new ArrayList<>();
            for (String caseId : caseIds) {
                ArchiveFileBean dto = this.archiveFileFacade.find(caseId);
                SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), dto, this.securityFacade, this.getAllowedGroups(dto));
                cases.add(dto);
                AdvancedHtmlExport export = new AdvancedHtmlExport(tmpDir, this, this.calendarFacade);
                String path = export.export(dto, null);
                exportedFolderNames.add(new File(path).getName());
            }

            // Generate root index.html
            File indexFile = new File(tmpDir, "index.html");
            try (Writer writer = Files.newBufferedWriter(indexFile.toPath(), java.nio.charset.StandardCharsets.UTF_8)) {
                writer.write("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Aktenexport</title><style>");
                writer.write("body { font-family: sans-serif; background-color: #f4f4f4; color: #333; padding: 2em; }");
                writer.write("h1 { color: #0056b3; } ul { list-style-type: none; padding: 0; }");
                writer.write("li { background: #fff; margin: 10px 0; padding: 1em; border-radius: 5px; box-shadow: 0 2px 5px rgba(0,0,0,0.1); }");
                writer.write("a { text-decoration: none; color: #0056b3; font-weight: bold; } a:hover { text-decoration: underline; }");
                writer.write("</style></head><body>");
                writer.write("<h1>Exportierte Akten</h1><ul>");
                for (int i = 0; i < cases.size(); i++) {
                    ArchiveFileBean caseBean = cases.get(i);
                    String folderName = exportedFolderNames.get(i);
                    writer.write("<li><a href=\"" + folderName + "/index.html\" target=\"_blank\" rel=\"noopener\">" + ServerStringUtils.toHtml4(caseBean.getFileNumber() + " - " + caseBean.getName()) + "</a></li>");
                }
                writer.write("</ul></body></html>");
            }

            DataBucket bucket = DataBucketUtils.newBucket(uniqueDirName + ".zip", context.getCallerPrincipal().getName());
            String zipFile = DataBucketUtils.getLocalFile(bucket);
            AdvancedHtmlExport.zipDirectory(tmpDir, zipFile);
            File zip = new File(zipFile);
            bucket.setTotalSize(zip.length());
            DataBucketUtils.fillBucket(bucket);
            return bucket;
        } finally {
            ServerFileUtils.getInstance().deleteRecursively(exportRoot);
        }

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public DataBucket loadHtmlCaseExport(String caseId) throws Exception {
        File exportRoot = Files.createTempDirectory("caseexport").toFile();
        try {
            ArchiveFileBean dto = this.archiveFileFacade.find(caseId);
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), dto, this.securityFacade, this.getAllowedGroups(dto));
            AdvancedHtmlExport export = new AdvancedHtmlExport(exportRoot.getPath(), this, this.calendarFacade);
            String exportPath = export.export(dto, null);

            DataBucket bucket = DataBucketUtils.newBucket(caseId + ".zip", context.getCallerPrincipal().getName());
            String zipFile = DataBucketUtils.getLocalFile(bucket);
            AdvancedHtmlExport.zipDirectory(exportPath, zipFile);
            File zip = new File(zipFile);
            bucket.setTotalSize(zip.length());
            DataBucketUtils.fillBucket(bucket);
            return bucket;
        } finally {
            ServerFileUtils.getInstance().deleteRecursively(exportRoot);
        }
    }

    @Override
    //@RolesAllowed({"readArchiveFileRole"})
    public ArrayList<String> getAllArchiveFileIds() {
        JDBCUtils utils = new JDBCUtils();
        ArrayList<String> list = new ArrayList<>();
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select id from cases"); ResultSet rs = st.executeQuery()) {

            while (rs.next()) {
                String id = rs.getString(1);
                list.add(id);
            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        }

        return list;

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileBean> getManagedCasesPage(String search, Boolean archived, Collection<String> responsible, int offset, int limit) {
        return this.archiveFileFacade.findOverviewPage(groupIdsForCaller(), search, archived, responsible, offset, limit);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public long countManagedCases(String search, Boolean archived, Collection<String> responsible) {
        return this.archiveFileFacade.countOverview(groupIdsForCaller(), search, archived, responsible);
    }

    /** Group ids of the current caller, for the case visibility rule (see SecurityUtils.caseVisibilityJpql). */
    private List<String> groupIdsForCaller() {
        try {
            return SecurityUtils.getGroupIdsForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine groups for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Gruppen für Nutzer '" + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }
    }

    @Override
    public Date getLastChangedForArchiveFile(String archiveFileKey) {
        JDBCUtils utils = new JDBCUtils();
        ResultSet rs = null;
        Timestamp result = null;
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("SELECT date_changed FROM cases where id=?")) {
            st.setString(1, archiveFileKey);
            rs = st.executeQuery();

            if (rs.next()) {
                result = rs.getTimestamp(1);
            }
        } catch (SQLException sqle) {
            log.error("Error getting last changed", sqle);
            throw new EJBException("Letzte Änderung kann nicht ermittelt werden.", sqle);
        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return result;
    }

    @Override
    public ArchiveFileBean getArchiveFileUnrestricted(String archiveFileKey) {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileKey);

        CaseFolder rootFolder = aFile.getRootFolder();
        StringGenerator idGen = new StringGenerator();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName("Dokumente");
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }
        return aFile;

    }

    @Override
    public ArchiveFileHistoryBean[] getHistoryForArchiveFileUnrestricted(String archiveFileKey) throws Exception {
        return getHistoryForArchiveFileImpl(archiveFileKey, null, null);
    }

    @Override
    public Collection<ArchiveFileDocumentsBean> getDocumentsUnrestricted(String archiveFileKey) {
        return getDocumentsImpl(archiveFileKey, false, null);
    }

    @Override
    public byte[] getDocumentContentUnrestricted(String id) throws Exception {
        return getDocumentContentImpl(id, null);
    }

    @Override
    public ArchiveFileDocumentsBean getDocumentUnrestricted(String id) throws Exception {
        // Metadata (name/size/version) without the per-case ACL check — for the token-guarded WOPI host.
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            throw new ResourceNotFoundException("Dokument mit ID " + id + " existiert nicht!");
        }
        return db;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileBean> getTagged(String[] tagName, String[] docTagName, int limit) {
        JDBCUtils utils = new JDBCUtils();
        ResultSet rs = null;
        PreparedStatement st = null;
        List<ArchiveFileBean> returnList = new ArrayList<>();

        String principalId = context.getCallerPrincipal().getName();

        if (log.isInfoEnabled()) {
            if (tagName == null) {
                tagName = new String[]{"some-non-existing-string"};
            }
            if (docTagName == null) {
                docTagName = new String[]{"some-non-existing-string"};
            }
            //log.info("getTagged for " + principalId + "; caseTags="+ServerStringUtils.toString(tagName, ",") + "; docTags="+ServerStringUtils.toString(docTagName, ","));
        }

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(principalId, this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + principalId, ex);
            throw new EJBException("Akten für Nutzer " + principalId + "' konnten nicht ermittelt werden.", ex);
        }

        if (tagName == null || tagName.length == 0) {
            tagName = new String[]{"some-non-existing-string"};
        }

        if (docTagName == null || docTagName.length == 0) {
            docTagName = new String[]{"some-non-existing-string"};
        }

        try (Connection con = utils.getConnection()) {

            String inClauseCase = "";
            boolean empty = true;
            if (tagName != null && tagName.length > 0) {
                empty = false;
                for (String t : tagName) {
                    inClauseCase = inClauseCase + ",?";
                }
            }

            String inClauseDoc = "";
            if (docTagName != null && docTagName.length > 0) {
                empty = false;
                for (String t : docTagName) {
                    inClauseDoc = inClauseDoc + ",?";
                }
            }
            if (empty) {
                return new ArrayList<>();
            }

            inClauseCase = inClauseCase.replaceFirst(",", "");
            inClauseDoc = inClauseDoc.replaceFirst(",", "");

            st = con.prepareStatement("select distinct(allkeys.archiveFileKey) from (\n"
                    // any cases with relevant tags or having documents with relevan tags
                    + "    SELECT a1.id as archiveFileKey, a1.date_changed, a1.archived from cases a1      \n"
                    + "    left join case_tags a3 on a1.id = a3.archiveFileKey\n"
                    + "    left join case_documents a5 on a5.archiveFileKey=a1.id \n"
                    + "    left join document_tags a4 on a4.documentKey=a5.id \n"
                    + "    \n"
                    + "    where a1.archived=0 and a5.deleted=0 and (\n"
                    + "            (a3.tagName in (" + inClauseCase + ")) or (\n"
                    + "            (a4.tagName in (" + inClauseDoc + "))\n"
                    + "            \n"
                    + "        )) "
                    // MySQL does not support FULL OUTER JOIN
                    + "union "
                    // any cases without documents but relevant case tags
                    + "    select a1.id as archiveFileKey, a1.date_changed, a1.archived from cases a1 \n"
                    + "    left join case_tags a3 on a1.id = a3.archiveFileKey\n"
                    + "    \n"
                    + "    where a1.archived=0 and (\n"
                    + "            (a3.tagName in (" + inClauseCase + ")) ) "
                    + "order by date_changed DESC) allkeys limit 0,?");

            int index = 1;
            // first union query, case tags
            if (tagName != null && tagName.length > 0) {
                for (String t : tagName) {
                    st.setString(index, t);
                    index = index + 1;
                }
            }
            // first union query, document tags
            if (docTagName != null && docTagName.length > 0) {
                for (String t : docTagName) {
                    st.setString(index, t);
                    index = index + 1;
                }
            }
            // 2nd union query, case tags
            if (tagName != null && tagName.length > 0) {
                for (String t : tagName) {
                    st.setString(index, t);
                    index = index + 1;
                }
            }

            st.setInt(index, 5 * limit);
            rs = st.executeQuery();
            Set<String> keyCache = new HashSet<>();
            while (rs.next()) {
                String id = rs.getString(1);
                // there might be duplicate cases in the result set
                if (!keyCache.contains(id)) {
                    keyCache.add(id);
                    if (allowedCases.contains(id)) {
                        ArchiveFileBean dto = this.archiveFileFacade.find(id);
                        returnList.add(dto);
                    }

                    if (returnList.size() == limit) {
                        log.info("    hit limit of " + limit + " tagged cases for user " + principalId);
                        break;
                    }

                }
            }

            try {
                rs.close();
            } catch (Exception ex) {
                log.error(ex);
            }

        } catch (SQLException sqle) {
            log.error("Error getting archive files by specific tag", sqle);
            throw new EJBException("Markierte Akten konnten nicht ermittelt werden.", sqle);
        } finally {
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileBean> getTagged(String[] tagName, String[] docTagName, int limit, HashMap<String, String[]> caseTagValues, HashMap<String, String[]> documentTagValues) {

        if (caseTagValues == null && documentTagValues == null) {
            return getTagged(tagName, docTagName, limit);
        }

        JDBCUtils utils = new JDBCUtils();
        ResultSet rs = null;
        PreparedStatement st = null;
        List<ArchiveFileBean> returnList = new ArrayList<>();

        String principalId = context.getCallerPrincipal().getName();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(principalId, this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + principalId, ex);
            throw new EJBException("Akten für Nutzer " + principalId + "' konnten nicht ermittelt werden.", ex);
        }

        if (tagName == null || tagName.length == 0) {
            tagName = new String[]{"some-non-existing-string"};
        }
        if (docTagName == null || docTagName.length == 0) {
            docTagName = new String[]{"some-non-existing-string"};
        }

        try (Connection con = utils.getConnection()) {

            boolean empty = true;
            if (tagName.length > 0) empty = false;
            if (docTagName.length > 0) empty = false;
            if (empty) return new ArrayList<>();

            List<String> caseParams1 = new ArrayList<>();
            String caseCond1 = buildTagCondition("a3", tagName, caseTagValues, caseParams1);

            List<String> docParams1 = new ArrayList<>();
            String docCond1 = buildTagCondition("a4", docTagName, documentTagValues, docParams1);

            List<String> caseParams2 = new ArrayList<>();
            String caseCond2 = buildTagCondition("a3", tagName, caseTagValues, caseParams2);

            st = con.prepareStatement("select distinct(allkeys.archiveFileKey) from (\n"
                    + "    SELECT a1.id as archiveFileKey, a1.date_changed, a1.archived from cases a1\n"
                    + "    left join case_tags a3 on a1.id = a3.archiveFileKey\n"
                    + "    left join case_documents a5 on a5.archiveFileKey=a1.id\n"
                    + "    left join document_tags a4 on a4.documentKey=a5.id\n"
                    + "    where a1.archived=0 and a5.deleted=0 and (\n"
                    + "            (" + caseCond1 + ") or (\n"
                    + "            (" + docCond1 + ")\n"
                    + "        )) "
                    + "union "
                    + "    select a1.id as archiveFileKey, a1.date_changed, a1.archived from cases a1\n"
                    + "    left join case_tags a3 on a1.id = a3.archiveFileKey\n"
                    + "    where a1.archived=0 and (\n"
                    + "            (" + caseCond2 + ")) "
                    + "order by date_changed DESC) allkeys limit 0,?");

            int index = 1;
            for (String p : caseParams1) { st.setString(index++, p); }
            for (String p : docParams1) { st.setString(index++, p); }
            for (String p : caseParams2) { st.setString(index++, p); }
            st.setInt(index, 5 * limit);

            rs = st.executeQuery();
            Set<String> keyCache = new HashSet<>();
            while (rs.next()) {
                String id = rs.getString(1);
                if (!keyCache.contains(id)) {
                    keyCache.add(id);
                    if (allowedCases.contains(id)) {
                        ArchiveFileBean dto = this.archiveFileFacade.find(id);
                        returnList.add(dto);
                    }
                    if (returnList.size() == limit) {
                        break;
                    }
                }
            }

            try { rs.close(); } catch (Exception ex) { log.error(ex); }

        } catch (SQLException sqle) {
            log.error("Error getting archive files by specific tag", sqle);
            throw new EJBException("Markierte Akten konnten nicht ermittelt werden.", sqle);
        } finally {
            try { if (st != null) st.close(); } catch (Throwable t) { log.error(t); }
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean setDocumentDate(String id, Date date) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        if (date == null) {
            throw new Exception("Dokumentdatum darf nicht leer sein!");
        }

        db.setCreationDate(date);
        db.bumpVersion(true);
        this.archiveFileDocumentsFacade.edit(db);

        StringGenerator idGen = new StringGenerator();
        this.addCaseHistory(idGen.getID().toString(), db.getArchiveFileKey(), "Dokumentdatum geändert: " + db.getName());

        DocumentUpdatedEvent evt = new DocumentUpdatedEvent();
        evt.setDocumentId(id);
        evt.setCaseId(aId);
        evt.setDocumentName(db.getName());
        this.updatedDocumentEvent.fireAsync(evt);

        return true;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean setDocumentFavorite(String id, boolean favorite) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        if (db.isFavorite() != favorite) {
            db.setFavorite(favorite);
            db.bumpVersion(false);
            this.archiveFileDocumentsFacade.edit(db);
        }

        return true;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setDocumentMetadata(String id, Date date, String folderId, Boolean favorite) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            throw new Exception("Dokument existiert nicht!");
        }
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        boolean changed = false;
        boolean dateChanged = false;
        StringGenerator idGen = new StringGenerator();

        if (date != null) {
            db.setCreationDate(date);
            dateChanged = true;
            changed = true;
            this.addCaseHistory(idGen.getID().toString(), db.getArchiveFileKey(), "Dokumentdatum geändert: " + db.getName());
        }

        if (folderId != null) {
            CaseFolder target = this.caseFolderFacade.find(folderId);
            if (target == null) {
                throw new Exception("Ordner existiert nicht!");
            }
            CaseFolder rootFolder = db.getArchiveFileKey().getRootFolder();
            if (!containsFolder(rootFolder, folderId)) {
                throw new Exception("Akte " + db.getArchiveFileKey().getFileNumber() + " enthält keinen Ordner mit ID " + folderId);
            }
            db.setFolder(target);
            changed = true;
            this.addCaseHistory(idGen.getID().toString(), db.getArchiveFileKey(), "Dokument " + db.getName() + " in den Ordner " + target.getName() + " verschoben");
        }

        if (favorite != null && db.isFavorite() != favorite) {
            db.setFavorite(favorite);
            changed = true;
        }

        if (changed) {
            db.bumpVersion(dateChanged);
            this.archiveFileDocumentsFacade.edit(db);

            DocumentUpdatedEvent evt = new DocumentUpdatedEvent();
            evt.setDocumentId(id);
            evt.setCaseId(aId);
            evt.setDocumentName(db.getName());
            this.updatedDocumentEvent.fireAsync(evt);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public HashMap<String, ArrayList<String>> searchTagsEnhanced(String query, boolean withArchive, String[] tagNames, String[] documentTagNames) {

        if (query == null) {
            query = "";
        }

        query = query.trim();

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;

        boolean withTag = false;
        if (tagNames != null && tagNames.length > 0) {
            if (tagNames.length == 1 && "".equals(tagNames[0])) {
                withTag = false;
            } else {
                withTag = true;
            }

        }

        boolean withDocumentTag = false;
        if (documentTagNames != null && documentTagNames.length > 0) {
            if (documentTagNames.length == 1 && "".equals(documentTagNames[0])) {
                withDocumentTag = false;
            } else {
                withDocumentTag = true;
            }

        }

        if (withTag || withDocumentTag) {
            if (tagNames == null || tagNames.length == 0) {
                tagNames = new String[]{"some-non-existing-string"};
            }

            if (documentTagNames == null || documentTagNames.length == 0) {
                documentTagNames = new String[]{"some-non-existing-string"};
            }
        }

        boolean threeColumns = false;
        HashMap<String, ArrayList<String>> list = new HashMap<>();
        try {
            con = utils.getConnection();
            String wildCard = "%" + StringUtils.germanToUpperCase(query) + "%";
            String fileNumberWildCard = normalizedFileNumberWildcard(query, wildCard);

            if (withArchive) {
                // with archive
                if (withTag || withDocumentTag) {

                    String inClauseCase = "?";
                    if (withTag) {
                        inClauseCase = "";
                        for (String t : tagNames) {
                            inClauseCase = inClauseCase + ",?";
                        }
                    }
                    String inClauseDoc = "?";
                    if (withDocumentTag) {
                        inClauseDoc = "";
                        for (String t : documentTagNames) {
                            inClauseDoc = inClauseDoc + ",?";
                        }
                    }
                    inClauseCase = inClauseCase.replaceFirst(",", "");
                    inClauseDoc = inClauseDoc.replaceFirst(",", "");

                    // with archive and tag
                    //st = con.prepareStatement("select distinct case_tags.archiveFileKey, case_tags.tagName, document_tags.tagName from case_tags, case_documents, document_tags where case_tags.archiveFileKey in (" + "select cases.id from cases where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ?) and ((case_tags.tagName in (" + inClauseCase + ") and case_tags.archiveFileKey=cases.id) or (document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0)))");
                    st = con.prepareStatement("select cid, tagname from (\n"
                            + "select case_tags.archiveFileKey cid, IF(case_tags.tag_value IS NOT NULL, CONCAT(case_tags.tagName, ': ', case_tags.tag_value), case_tags.tagName) tagname from case_tags\n"
                            + "union \n"
                            + "select cases.id cid, IF(document_tags.tag_value IS NOT NULL, CONCAT(document_tags.tagName, ': ', document_tags.tag_value), document_tags.tagName) tagname from cases, document_tags, case_documents where document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                            + ") alltags1\n"
                            + "where cid in (\n"
                            + "    select distinct (cid) from (\n"
                            + "select case_tags.archiveFileKey cid, case_tags.tagName tagname from case_tags where (case_tags.tagName in (" + inClauseCase + "))\n"
                            + "union \n"
                            + "select cases.id cid, document_tags.tagName tagname from cases, document_tags, case_documents where document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                            + ") alltags2\n"
                            + "where cid in (select cases.id from cases where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + "))\n"
                            + ")");
                    int index = 1;
                    for (String t : documentTagNames) {
                        st.setString(index, t);
                        index = index + 1;
                    }
                    for (String t : tagNames) {
                        st.setString(index, t);
                        index = index + 1;
                    }
                    for (String t : documentTagNames) {
                        st.setString(index, t);
                        index = index + 1;
                    }
                    st.setString(index, wildCard);
                    st.setString(index + 1, wildCard);
                    st.setString(index + 2, wildCard);
                    st.setString(index + 3, wildCard);
                    st.setString(index + 4, wildCard);
                    st.setString(index + 5, wildCard);
                    st.setString(index + 6, wildCard);
                    st.setString(index + 7, wildCard);
                    st.setString(index + 8, wildCard);
                    st.setString(index + 9, wildCard);
                    st.setString(index + 10, fileNumberWildCard);
                } else {
                    // with archive but no tag
                    threeColumns = true;
                    st = con.prepareStatement("select archiveFileKey, IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName), IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName) from case_tags where archiveFileKey in (" + PS_SEARCHENHANCED_2 + ")");
                    st.setString(1, wildCard);
                    st.setString(2, wildCard);
                    st.setString(3, wildCard);
                    st.setString(4, wildCard);
                    st.setString(5, wildCard);
                    st.setString(6, wildCard);
                    st.setString(7, wildCard);
                    st.setString(8, wildCard);
                    st.setString(9, wildCard);
                    st.setString(10, wildCard);
                    st.setString(11, fileNumberWildCard);
                    st.setString(12, wildCard);
                }
            } else // without archive
            if (withTag || withDocumentTag) {
                String inClauseCase = "?";
                if (withTag) {
                    inClauseCase = "";
                    for (String t : tagNames) {
                        inClauseCase = inClauseCase + ",?";
                    }
                }
                String inClauseDoc = "?";
                if (withDocumentTag) {
                    inClauseDoc = "";
                    for (String t : documentTagNames) {
                        inClauseDoc = inClauseDoc + ",?";
                    }
                }
                inClauseCase = inClauseCase.replaceFirst(",", "");
                inClauseDoc = inClauseDoc.replaceFirst(",", "");
                // without archive and with tag
                //st = con.prepareStatement("select distinct case_tags.archiveFileKey, case_tags.tagName, document_tags.tagName from case_tags, case_documents, document_tags where case_tags.archiveFileKey in (" + "select cases.id from cases, case_tags where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ?) and archived=0 and ((case_tags.tagName in (" + inClauseCase + ") and case_tags.archiveFileKey=cases.id) or (document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id)))");
                //st = con.prepareStatement("select distinct case_tags.archiveFileKey, case_tags.tagName, document_tags.tagName from case_tags, case_documents, document_tags where case_tags.archiveFileKey in (" + "select cases.id from cases where (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ?) and archived=0 and ((case_tags.tagName in (" + inClauseCase + ") and case_tags.archiveFileKey=cases.id) or (document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id)))");
                st = con.prepareStatement("select cid, tagname from (\n"
                        + "select case_tags.archiveFileKey cid, IF(case_tags.tag_value IS NOT NULL, CONCAT(case_tags.tagName, ': ', case_tags.tag_value), case_tags.tagName) tagname from case_tags\n"
                        + "union \n"
                        + "select cases.id cid, IF(document_tags.tag_value IS NOT NULL, CONCAT(document_tags.tagName, ': ', document_tags.tag_value), document_tags.tagName) tagname from cases, document_tags, case_documents where document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                        + ") alltags1\n"
                        + "where cid in (\n"
                        + "    select distinct (cid) from (\n"
                        + "select case_tags.archiveFileKey cid, case_tags.tagName tagname from case_tags where (case_tags.tagName in (" + inClauseCase + "))\n"
                        + "union \n"
                        + "select cases.id cid, document_tags.tagName tagname from cases, document_tags, case_documents where document_tags.tagName in (" + inClauseDoc + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                        + ") alltags2\n"
                        + "where cid in (select cases.id from cases where archived=0 and (ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + "))\n"
                        + ")");
                int index = 1;
                for (String t : documentTagNames) {
                    st.setString(index, t);
                    index = index + 1;
                }
                for (String t : tagNames) {
                    st.setString(index, t);
                    index = index + 1;
                }
                for (String t : documentTagNames) {
                    st.setString(index, t);
                    index = index + 1;
                }
                st.setString(index, wildCard);
                st.setString(index + 1, wildCard);
                st.setString(index + 2, wildCard);
                st.setString(index + 3, wildCard);
                st.setString(index + 4, wildCard);
                st.setString(index + 5, wildCard);
                st.setString(index + 6, wildCard);
                st.setString(index + 7, wildCard);
                st.setString(index + 8, wildCard);
                st.setString(index + 9, wildCard);
                st.setString(index + 10, fileNumberWildCard);
            } else {
                threeColumns = true;
                // without archive and no tag
                st = con.prepareStatement("select archiveFileKey, IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName), IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName) from case_tags where archiveFileKey in (" + PS_SEARCHENHANCED_4 + ")");
                st.setString(1, wildCard);
                st.setString(2, wildCard);
                st.setString(3, wildCard);
                st.setString(4, wildCard);
                st.setString(5, wildCard);
                st.setString(6, wildCard);
                st.setString(7, wildCard);
                st.setString(8, wildCard);
                st.setString(9, wildCard);
                st.setString(10, wildCard);
                st.setString(11, fileNumberWildCard);
                st.setString(12, wildCard);
            }

            rs = st.executeQuery();

            while (rs.next()) {
                String id = rs.getString(1);
                String tagName = rs.getString(2);
                if (!list.containsKey(id)) {
                    list.put(id, new ArrayList<>());
                }
                ArrayList<String> tagList = list.get(id);
                if (!tagList.contains(tagName)) {
                    tagList.add(tagName);
                }

                if (threeColumns) {
                    String docTagName = rs.getString(3);
                    if (!tagList.contains(docTagName)) {
                        tagList.add(docTagName);
                    }
                }

            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try {
                rs.close();
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                st.close();
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                con.close();
            } catch (Throwable t) {
                log.error(t);
            }
        }

        return list;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public HashMap<String, ArrayList<String>> searchTagsEnhanced(String query, boolean withArchive, String[] tagNames, String[] documentTagNames, HashMap<String, String[]> caseTagValues, HashMap<String, String[]> documentTagValues) {

        if (caseTagValues == null && documentTagValues == null) {
            return searchTagsEnhanced(query, withArchive, tagNames, documentTagNames);
        }

        if (query == null) {
            query = "";
        }
        query = query.trim();

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;

        boolean withTag = false;
        if (tagNames != null && tagNames.length > 0) {
            if (!(tagNames.length == 1 && "".equals(tagNames[0]))) {
                withTag = true;
            }
        }

        boolean withDocumentTag = false;
        if (documentTagNames != null && documentTagNames.length > 0) {
            if (!(documentTagNames.length == 1 && "".equals(documentTagNames[0]))) {
                withDocumentTag = true;
            }
        }

        if (withTag || withDocumentTag) {
            if (tagNames == null || tagNames.length == 0) {
                tagNames = new String[]{"some-non-existing-string"};
            }
            if (documentTagNames == null || documentTagNames.length == 0) {
                documentTagNames = new String[]{"some-non-existing-string"};
            }
        }

        boolean threeColumns = false;
        HashMap<String, ArrayList<String>> list = new HashMap<>();
        try {
            con = utils.getConnection();
            String wildCard = "%" + StringUtils.germanToUpperCase(query) + "%";
            String fileNumberWildCard = normalizedFileNumberWildcard(query, wildCard);

            if (withTag || withDocumentTag) {
                // Build tag conditions with value filtering
                List<String> outerCaseParams = new ArrayList<>();
                String outerCaseCond = buildTagCondition("case_tags", tagNames, caseTagValues, outerCaseParams);

                List<String> outerDocParams = new ArrayList<>();
                String outerDocCond = buildTagCondition("document_tags", documentTagNames, documentTagValues, outerDocParams);

                // Inner queries for filtering (use simple IN clause, no value filtering)
                List<String> innerCaseParams = new ArrayList<>();
                StringBuilder innerCaseIn = new StringBuilder();
                for (String t : tagNames) {
                    innerCaseIn.append(",?");
                    innerCaseParams.add(t);
                }
                String innerCaseInClause = innerCaseIn.toString().replaceFirst(",", "");

                List<String> innerDocParams1 = new ArrayList<>();
                StringBuilder innerDocIn1 = new StringBuilder();
                for (String t : documentTagNames) {
                    innerDocIn1.append(",?");
                    innerDocParams1.add(t);
                }
                String innerDocInClause = innerDocIn1.toString().replaceFirst(",", "");

                String archiveFilter = withArchive ? "" : "archived=0 and ";

                st = con.prepareStatement("select cid, tagname from (\n"
                        + "select case_tags.archiveFileKey cid, IF(case_tags.tag_value IS NOT NULL, CONCAT(case_tags.tagName, ': ', case_tags.tag_value), case_tags.tagName) tagname from case_tags where " + outerCaseCond + "\n"
                        + "union \n"
                        + "select cases.id cid, IF(document_tags.tag_value IS NOT NULL, CONCAT(document_tags.tagName, ': ', document_tags.tag_value), document_tags.tagName) tagname from cases, document_tags, case_documents where " + outerDocCond + " and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                        + ") alltags1\n"
                        + "where cid in (\n"
                        + "    select distinct (cid) from (\n"
                        + "select case_tags.archiveFileKey cid, case_tags.tagName tagname from case_tags where (case_tags.tagName in (" + innerCaseInClause + "))\n"
                        + "union \n"
                        + "select cases.id cid, document_tags.tagName tagname from cases, document_tags, case_documents where document_tags.tagName in (" + innerDocInClause + ") and document_tags.documentKey=case_documents.id and case_documents.archiveFileKey=cases.id and case_documents.deleted=0\n"
                        + ") alltags2\n"
                        + "where cid in (select cases.id from cases where " + archiveFilter + "(ucase(cases.name) like ? or ucase(fileNumber) like ? or ucase(filenumberext) like ? or ucase(reason) like ? or ucase(custom1) like ? or ucase(custom2) like ? or ucase(custom3) like ? or ucase(subjectField) like ? or ucase(lawyer) like ? or ucase(assistant) like ? or " + SQL_COND_FILENUMBER_NORMALIZED + "))\n"
                        + ")");

                int index = 1;
                for (String p : outerCaseParams) { st.setString(index++, p); }
                for (String p : outerDocParams) { st.setString(index++, p); }
                for (String p : innerCaseParams) { st.setString(index++, p); }
                for (String p : innerDocParams1) { st.setString(index++, p); }
                for (int i = 0; i < 10; i++) { st.setString(index++, wildCard); }
                st.setString(index++, fileNumberWildCard);
            } else {
                threeColumns = true;
                String archivePs = withArchive ? PS_SEARCHENHANCED_2 : PS_SEARCHENHANCED_4;
                st = con.prepareStatement("select archiveFileKey, IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName), IF(tag_value IS NOT NULL, CONCAT(tagName, ': ', tag_value), tagName) from case_tags where archiveFileKey in (" + archivePs + ")");
                for (int i = 1; i <= 10; i++) { st.setString(i, wildCard); }
                st.setString(11, fileNumberWildCard);
                st.setString(12, wildCard);
            }

            rs = st.executeQuery();
            while (rs.next()) {
                String id = rs.getString(1);
                String tagName = rs.getString(2);
                if (!list.containsKey(id)) {
                    list.put(id, new ArrayList<>());
                }
                ArrayList<String> tagList = list.get(id);
                if (!tagList.contains(tagName)) {
                    tagList.add(tagName);
                }
                if (threeColumns) {
                    String docTagName = rs.getString(3);
                    if (!tagList.contains(docTagName)) {
                        tagList.add(docTagName);
                    }
                }
            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        } finally {
            try { if (rs != null) rs.close(); } catch (Throwable t) { log.error(t); }
            try { if (st != null) st.close(); } catch (Throwable t) { log.error(t); }
            try { if (con != null) con.close(); } catch (Throwable t) { log.error(t); }
        }

        return list;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean addDocumentFromTemplate(String archiveFileId, String fileName, String letterHead, String templateFolder, String templateName, HashMap<String, Object> placeHolderValues, String dictateSign, String externalId) throws Exception {

        if (fileName == null || "".equals(fileName)) {
            throw new Exception("Dokumentname darf nicht leer sein!");
        }

        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileId);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        List<ArchiveFileFormsBean> formTypesForCase = this.formsFacade.getFormsForCase(archiveFileId);
        ArrayList<String> formsPrefixes = new ArrayList<>();
        if (formTypesForCase != null) {
            for (ArchiveFileFormsBean form : formTypesForCase) {
                formsPrefixes.add(form.getPlaceHolder());
            }
        }

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        // template folder and name come from the caller - they must not lead out of the template directory
        // the folder path is built by the client, with the separators of its operating system
        String src = localBaseDir + "templates" + ServerFileUtils.normalizeSeparators(templateFolder) + System.getProperty("file.separator") + ServerFileUtils.requireSimpleName(templateName);
        ServerFileUtils.requireWithin(localBaseDir + "templates", src);
        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aFile.getId() + System.getProperty("file.separator");

        String ext = "";
        try {
            ext = templateName.substring(templateName.lastIndexOf('.'));
        } catch (Throwable t) {
            log.warn("Template without file extension: " + templateName);
        }
        fileName = fileName + ext;

        ArchiveFileDocumentsBean existingDoc = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, fileName);
        if (existingDoc != null) {
            throw new Exception("Dokument " + fileName + " existiert bereits in der Akte oder deren Papierkorb - bitte einen anderen Namen wählen!");
        }

        String docId = idGen.getID().toString();
        this.migrateDocument(dst, docId, fileName);

        String dstId = dst + docId;

        if (new File(dstId).exists()) {
            throw new Exception("Dokument " + fileName + " existiert bereits in der Akte oder deren Papierkorb - bitte einen anderen Namen wählen!");
        }

        if (ServerStringUtils.isEmpty(letterHead)) {
            // new document equals the body template
            ServerFileUtils.copyFile(src, dstId);
        } else if (letterHead.toLowerCase().endsWith(".png") || letterHead.toLowerCase().endsWith(".jpg") || letterHead.toLowerCase().endsWith(".jpeg")) {
            ServerFileUtils.copyFile(src, dstId);
            String srcHead = localBaseDir + "letterheads" + System.getProperty("file.separator") + ServerFileUtils.requireSimpleName(letterHead);
            if (!(new File(srcHead).exists())) {
                throw new Exception("Briefkopf " + letterHead + " existiert nicht!");
            }
            // migrate body template into head template
            LibreOfficeAccess.applyHeaderGraphic(srcHead, dstId, templateName);
        } else {
            // new document equals the head template
            String srcHead = localBaseDir + "letterheads" + System.getProperty("file.separator") + ServerFileUtils.requireSimpleName(letterHead);
            ServerFileUtils.copyFile(srcHead, dstId);
            if (!(new File(srcHead).exists())) {
                throw new Exception("Briefkopf " + letterHead + " existiert nicht!");
            }
            // migrate body template into head template
            LibreOfficeAccess.applyHeaderDocument(dstId, src);
        }

        try {
            LibreOfficeAccess.setPlaceHolders(archiveFileId, dstId, fileName, placeHolderValues, formsPrefixes);
        } catch (Exception ex) {
            log.error("could not set placeholders in file " + dstId, ex);
        }

        ArchiveFileDocumentsBean db = new ArchiveFileDocumentsBean();

        db.setId(docId);
        db.setExternalId(externalId);
        db.setVersion(1);
        db.setDictateSign(dictateSign);
        db.setArchiveFileKey(aFile);
        Date created = new Date();
        db.setCreationDate(created);
        db.setChangeDate(created);
        db.setName(fileName);
        db.setFolder(aFile.getRootFolder());
        if (new File(dstId).exists()) {
            db.setSize(new File(dstId).length());
        } else {
            db.setSize(-1);
        }
        db.setFavorite(false);
        db.setDeleted(false);
        db.setDeletedBy(null);
        db.setDeletionDate(null);
        this.archiveFileDocumentsFacade.create(db);

        this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument hinzugefügt: " + fileName);

        this.applyAutomatedDocumentTags(db);

        DocumentPreview txtPreview = new DocumentPreview("");
        try {
            // TEXT preview synchron (fuer Suchindex)
            PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
            txtPreview = pg.createPreview(aFile.getId(), docId, db.getName(), DocumentPreview.TYPE_TEXT);

            // PDF preview asynchron
            if (DocumentPreview.supportsPdfPreview(fileName)) {
                PdfPreviewGenerationRequest pdfRequest = new PdfPreviewGenerationRequest(
                        aFile.getId(), docId, db.getName(), false
                );
                this.pdfPreviewEvent.fireAsync(pdfRequest);
            }
        } catch (Throwable t) {
            log.error("Error creating document preview", t);
        }

        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_ADD);
            req.setArchiveFileId(archiveFileId);
            req.setArchiveFileName(aFile.getName());
            req.setArchiveFileNumber(aFile.getFileNumber());
            req.setFileName(fileName);
            req.setId(docId);
            req.setText(txtPreview.getText());

            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request ADD", t);
        }

        DocumentCreatedEvent evt = new DocumentCreatedEvent();
        evt.setDocumentId(docId);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(fileName);
        this.newDocumentEvent.fireAsync(evt);

        return this.archiveFileDocumentsFacade.find(docId);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean addDocumentFromTemplate(String archiveFileId, String fileName, String letterHead, GenericNode templateFolder, String templateName, HashMap<String, Object> placeHolderValues, String dictateSign, String externalId) throws Exception {
        return this.addDocumentFromTemplate(archiveFileId, fileName, letterHead, TreeNodeUtils.buildNodePath(templateFolder), templateName, placeHolderValues, dictateSign, externalId);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<AddressBean> getAddressesForCase(String archiveFileKey) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileKey);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        List resultList = this.archiveFileAddressesFacade.findByArchiveFileKey(aFile);

        ArrayList addressList = new ArrayList();
        for (Object client : resultList) {
            addressList.add(((ArchiveFileAddressesBean) client).getAddressKey());

        }
        return addressList;
    }

    private String getSortString(ArchiveFileAddressesBean afab) {
        // 1 for clients, 2 for opponents, 3 for others
        DecimalFormat df = new DecimalFormat("0000");
        String sortString = "";
        if (afab != null) {
            if (afab.getReferenceType() != null) {
                sortString = sortString + df.format(afab.getReferenceType().getSequenceNumber());
            }
            sortString = sortString + afab.getAddressKey().toDisplayName();
        }
        return sortString;
    }

    private List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseImpl(String archiveFileKey, boolean includeCases) {
        ArchiveFileBean aFile = this.archiveFileFacade.find(archiveFileKey);
        List<ArchiveFileAddressesBean> resultList = this.archiveFileAddressesFacade.findByArchiveFileKey(aFile);
        if (resultList != null) {
            if (!resultList.isEmpty()) {
                try {
                    Collections.sort(resultList, (Object o1, Object o2) -> {
                        if (o1 != null && o2 != null) {
                            if (o1 instanceof ArchiveFileAddressesBean && o2 instanceof ArchiveFileAddressesBean) {
                                return getSortString((ArchiveFileAddressesBean) o1).compareTo(getSortString((ArchiveFileAddressesBean) o2));
                            }
                        }
                        return -1;
                    });
                } catch (Throwable t) {
                    // log, but do not fail
                    // return unsorted
                    log.error("Error sorting involvement details", t);
                }
            }
        }

        if (!includeCases) {
            // can be a porentially large graph because all the cases are contained as well
            // exclude cases upon a clients request
            List<ArchiveFileAddressesBean> shallowList = new ArrayList<>();
            for (ArchiveFileAddressesBean aab : resultList) {
                shallowList.add(aab.cloneWithoutCase());
            }
            return shallowList;
        } else {
            return resultList;
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCase(String archiveFileKey) {
        return this.getInvolvementDetailsForCaseImpl(archiveFileKey, true);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCase(String archiveFileKey, boolean includeCases) {
        return this.getInvolvementDetailsForCaseImpl(archiveFileKey, includeCases);
    }

    @Override
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseUnrestricted(String archiveFileKey) {
        return this.getInvolvementDetailsForCaseImpl(archiveFileKey, true);
    }

    @Override
    public List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseUnrestricted(String archiveFileKey, boolean includeCases) {
        return this.getInvolvementDetailsForCaseImpl(archiveFileKey, includeCases);
    }

    @Override
    @RolesAllowed({"adminRole"})
    public boolean udpateFileNumber(String from, String to) throws Exception {

        ArchiveFileBean afbCheck = this.getArchiveFileByFileNumber(to);
        if (afbCheck != null) {
            throw new Exception("Es gibt bereits eine Akte mit Zeichen " + to);
        }

        ArchiveFileBean afb = this.getArchiveFileByFileNumber(from);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), afb, this.securityFacade, this.getAllowedGroups(afb));
        if (afb == null) {
            return false;
        }

        if (to == null) {
            return false;
        }

        if (to.trim().length() == 0) {
            return false;
        }

        afb.setFileNumberMain(to);
        this.archiveFileFacade.edit(afb);

        StringGenerator idGen = new StringGenerator();
        this.addCaseHistory(idGen.getID().toString(), afb, "Aktenzeichen geändert: " + from + " --> " + to);

        CaseUpdatedEvent evt = new CaseUpdatedEvent();
        evt.setCaseId(afb.getId());
        this.updatedCaseEvent.fireAsync(evt);

        return true;
    }

    @Override
    public boolean doesDocumentExistUnrestricted(String caseId, String documentName) {
        return this.doesDocumentExistImpl(caseId, documentName);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean doesDocumentExist(String caseId, String documentName) {
        return this.doesDocumentExistImpl(caseId, documentName);
    }

    private boolean doesDocumentExistImpl(String caseId, String documentName) {
        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);

        List resultList = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, false);
        for (Object d : resultList) {
            if (d instanceof ArchiveFileDocumentsBean) {
                ArchiveFileDocumentsBean doc = (ArchiveFileDocumentsBean) d;
                if (doc.getName() != null) {
                    if (doc.getName().equalsIgnoreCase(documentName)) {
                        return true;
                    }
                }
            }
        }

        // need to check bin also
        resultList = this.archiveFileDocumentsFacade.findByArchiveFileKey(aFile, true);
        for (Object d : resultList) {
            if (d instanceof ArchiveFileDocumentsBean) {
                ArchiveFileDocumentsBean doc = (ArchiveFileDocumentsBean) d;
                if (doc.getName() != null) {
                    if (doc.getName().equalsIgnoreCase(documentName)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean doesDocumentExist(String id) {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            return false;
        }
        String aId = db.getArchiveFileKey().getId();

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aId + System.getProperty("file.separator");

        this.migrateDocument(dst, id, db.getName());

        String dstId = dst + db.getId();
        File fDstId = new File(dstId);
        return fDstId.exists();
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileDocumentsBean> getTaggedDocuments(java.lang.String[] docTagName, int limit) {
        return getTaggedDocuments(docTagName, limit, null);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileDocumentsBean> getTaggedDocuments(java.lang.String[] docTagName, int limit, HashMap<String, String[]> documentTagValues) {
        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;
        List<ArchiveFileDocumentsBean> returnList = new ArrayList<>();

        String principalId = context.getCallerPrincipal().getName();

        if (docTagName == null || docTagName.length == 0) {
            return returnList;
        }

        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }

        try {
            con = utils.getConnection();

            List<String> params = new ArrayList<>();
            String docTagCond = buildTagCondition("a4", docTagName, documentTagValues, params);

            st = con.prepareStatement("select docid, date_set from (select a5.id as docid, a4.date_set from "
                    + "    (SELECT id, date_changed, archived from cases) a1, "
                    + "    document_tags a4, case_documents a5 "
                    + "    where a1.archived=0 and a5.deleted=0 and (((" + docTagCond + ") and a4.documentKey=a5.id and a5.archiveFileKey=a1.id)) order by a4.date_set DESC) allkeys order by date_set desc limit 0,?");

            int index = 1;
            for (String p : params) {
                st.setString(index, p);
                index = index + 1;
            }

            st.setInt(index, limit);
            rs = st.executeQuery();
            Set<String> keyCache = new HashSet<>();
            while (rs.next()) {
                String id = rs.getString(1);
                // there might be duplicate cases in the result set
                if (!keyCache.contains(id)) {
                    keyCache.add(id);
                    ArchiveFileDocumentsBean docb = this.archiveFileDocumentsFacade.find(id);

                    if (!docb.isDeleted() && SecurityUtils.checkGroupsForCase(userGroups, docb.getArchiveFileKey(), this.caseGroupsFacade)) {
                        returnList.add(docb);
                    }
                }
            }

            try {
                rs.close();
            } catch (Exception ex) {
                log.error(ex);
            }

        } catch (SQLException sqle) {
            log.error("Error getting documents by specific tag", sqle);
            throw new EJBException("Markierte Dokumente konnten nicht ermittelt werden.", sqle);
        } finally {
            try {
                st.close();
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                con.close();
            } catch (Throwable t) {
                log.error(t);
            }
        }

        if (returnList.size() > (limit - 1)) {
            log.info("    hit limit of " + limit + " tagged documents for user " + principalId);
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Hashtable<String, ArrayList<String>> getDocumentTagsForCase(String caseId) {
        JDBCUtils utils = new JDBCUtils();
        ResultSet rs = null;
        Hashtable<String, ArrayList<String>> returnList = new Hashtable<>();

        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement("select docs.id, IF(tags.tag_value IS NOT NULL, CONCAT(tags.tagName, ': ', tags.tag_value), tags.tagName) from case_documents docs, document_tags tags where docs.archiveFileKey=? and docs.deleted=0 and docs.id=tags.documentKey and docs.id in (select documentKey from document_tags)");) {

            st.setString(1, caseId);
            rs = st.executeQuery();
            while (rs.next()) {
                String id = rs.getString(1);
                ArrayList<String> tags;
                if (returnList.containsKey(id)) {
                    tags = returnList.get(id);
                } else {
                    tags = new ArrayList<>();
                    returnList.put(id, tags);
                }

                tags.add(rs.getString(2));
            }

            try {
                rs.close();
            } catch (Exception ex) {
                log.error(ex);
            }

        } catch (SQLException sqle) {
            log.error("Error getting documents tags", sqle);
            throw new EJBException("Markierte Dokumente konnten nicht ermittelt werden.", sqle);
        }

        return returnList;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void renameTag(String fromName, String toName) throws Exception {

        StringGenerator idGen = new StringGenerator();

        List<ArchiveFileTagsBean> tags = this.archiveFileTagsFacade.findByTagName(fromName);
        for (ArchiveFileTagsBean t : tags) {
            t.setTagName(toName);
            this.archiveFileTagsFacade.edit(t);

            this.addCaseHistory(idGen.getID().toString(), t.getArchiveFileKey(), "Etikett geändert: " + fromName + " -> " + toName);

            CaseTagChangedEvent evt = new CaseTagChangedEvent();
            evt.setCaseId(t.getArchiveFileKey().getId());
            evt.setActive(false);
            evt.setTagName(fromName);
            this.caseTagChangedEvent.fireAsync(evt);

            CaseTagChangedEvent evt2 = new CaseTagChangedEvent();
            evt2.setCaseId(t.getArchiveFileKey().getId());
            evt2.setActive(true);
            evt2.setTagName(toName);
            this.caseTagChangedEvent.fireAsync(evt2);
        }

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void renameDocumentTag(String fromName, String toName) throws Exception {
        StringGenerator idGen = new StringGenerator();

        List<DocumentTagsBean> tags = this.documentTagsFacade.findByTagName(fromName);
        for (DocumentTagsBean t : tags) {
            t.setTagName(toName);
            this.documentTagsFacade.edit(t);

            this.addCaseHistory(idGen.getID().toString(), t.getDocumentKey().getArchiveFileKey(), "Etikett für Dokument " + t.getDocumentKey().getName() + " geändert: " + fromName + " -> " + toName);

            DocumentTagChangedEvent evt = new DocumentTagChangedEvent();
            evt.setCaseId(t.getDocumentKey().getArchiveFileKey().getId());
            evt.setDocumentId(t.getDocumentKey().getId());
            evt.setActive(false);
            evt.setTagName(fromName);
            this.docTagChangedEvent.fireAsync(evt);

            DocumentTagChangedEvent evt2 = new DocumentTagChangedEvent();
            evt2.setCaseId(t.getDocumentKey().getArchiveFileKey().getId());
            evt.setDocumentId(t.getDocumentKey().getId());
            evt2.setActive(true);
            evt2.setTagName(toName);
            this.docTagChangedEvent.fireAsync(evt2);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileDocumentsBean getDocument(String id) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            log.error("Document with id " + id + " does not exist");
            throw new ResourceNotFoundException("Dokument mit ID " + id + " existiert nicht!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(db.getArchiveFileKey()));
        return db;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileAddressesBean addAddressToCase(ArchiveFileAddressesBean address) throws Exception {
        if (address.getArchiveFileKey() == null) {
            throw new Exception("Akteninformationen erforderlich, um Beteiligten hinzuzufügen");
        }

        if (address.getAddressKey() == null) {
            throw new Exception("Adressinformationen erforderlich, um Beteiligten hinzuzufügen");
        }

        StringGenerator idGen = new StringGenerator();
        String id = idGen.getID().toString();
        address.setId(id);

        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), address.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(address.getArchiveFileKey()));

        this.archiveFileAddressesFacade.create(address);
        this.addCaseHistory(idGen.getID().toString(), address.getArchiveFileKey(), "Beteiligte(n) hinzugefügt: " + address.getAddressKey().toDisplayName() + " (" + address.getReferenceTypeAsString() + ")");

        address = this.archiveFileAddressesFacade.find(id);

        CaseUpdatedEvent evt = new CaseUpdatedEvent();
        evt.setCaseId(address.getArchiveFileKey().getId());
        this.updatedCaseEvent.fireAsync(evt);

        return address;

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileAddressesBean updateParty(String caseId, ArchiveFileAddressesBean party) throws Exception {
        StringGenerator idGen = new StringGenerator();
        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        ArchiveFileAddressesBean oldParty = this.archiveFileAddressesFacade.find(party.getId());
        String name = "?";
        if (oldParty.getAddressKey() != null) {
            name = oldParty.getAddressKey().toDisplayName();
        }

        oldParty.setContact(party.getContact());
        oldParty.setCustom1(party.getCustom1());
        oldParty.setCustom2(party.getCustom2());
        oldParty.setCustom3(party.getCustom3());
        oldParty.setReference(party.getReference());
        oldParty.setReferenceType(party.getReferenceType());

        this.archiveFileAddressesFacade.edit(oldParty);

        this.addCaseHistory(idGen.getID().toString(), aFile, "Beteiligtendaten für " + name + " geändert");

        CaseUpdatedEvent evt = new CaseUpdatedEvent();
        evt.setCaseId(aFile.getId());
        this.updatedCaseEvent.fireAsync(evt);

        return this.archiveFileAddressesFacade.find(oldParty.getId());
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeParty(String id) throws Exception {

        StringGenerator idGen = new StringGenerator();
        ArchiveFileAddressesBean db = this.archiveFileAddressesFacade.find(id);
        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        this.addCaseHistory(idGen.getID().toString(), aFile, "Beteiligte(r) gelöscht: " + db.getAddressKey().toDisplayName());

        this.archiveFileAddressesFacade.remove(db);

        CaseUpdatedEvent evt = new CaseUpdatedEvent();
        evt.setCaseId(aFile.getId());
        this.updatedCaseEvent.fireAsync(evt);

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileGroupsBean> getAllowedGroups(String caseId) {
        ArchiveFileBean archiveFile = this.archiveFileFacade.find(caseId);
        return this.getAllowedGroups(archiveFile);

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileGroupsBean> getAllowedGroups(ArchiveFileBean archiveFile) {
        if (archiveFile == null) {
            return new ArrayList<>();
        }
        return this.caseGroupsFacade.findByCase(archiveFile);

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateAllowedGroups(String caseId, Collection<Group> allowedGroups) throws Exception {

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        if (aFile == null) {
            log.error("Case " + caseId + " not found - updating allowed groups failed.");
            throw new Exception("Akte nicht vorhanden!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        List<ArchiveFileGroupsBean> currentGroups = this.caseGroupsFacade.findByCase(aFile);
        for (ArchiveFileGroupsBean g : currentGroups) {
            this.caseGroupsFacade.remove(g);
        }

        for (Group g : allowedGroups) {
            ArchiveFileGroupsBean newGroup = new ArchiveFileGroupsBean();
            newGroup.setArchiveFileKey(aFile);
            newGroup.setAllowedGroup(g);
            newGroup.setId(new StringGenerator().getID().toString());
            this.caseGroupsFacade.create(newGroup);
        }

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public String getFileNumber(String id) {
        ArchiveFileBean aFile = this.archiveFileFacade.find(id);
        if (aFile == null) {
            log.error("Case " + id + " not found- returning empty file number");
            return null;
        }
        return aFile.getFileNumber();
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<DocumentFolderTemplate> getAllFolderTemplates() {
        return this.folderTemplateFacade.findAll();
    }

    @Override
    @RolesAllowed({"loginRole"})
    public void addFolderTemplate(DocumentFolderTemplate template) throws Exception {
        Object o = this.folderTemplateFacade.findByName(template.getName());
        if (o != null) {
            throw new Exception("Ordnerstruktur mit diesem Namen existiert bereits. Bitte einen anderen Namen wählen.");
        }

        StringGenerator idGen = new StringGenerator();

        // create root folder
        DocumentFolder folder = new DocumentFolder();
        folder.setId(idGen.getID().toString());
        folder.setName("Dokumente");
        folder.setParentId(null);
        this.folderFacade.create(folder);

        template.setId(idGen.getID().toString());
        template.setRootFolder(folder);
        this.folderTemplateFacade.create(template);

    }

    @Override
    @RolesAllowed({"loginRole"})
    public void removeFolderTemplate(String name) {
        DocumentFolderTemplate t = this.folderTemplateFacade.findByName(name);
        if (t != null) {
            this.folderTemplateFacade.remove(t);
        }

    }

    @Override
    @RolesAllowed({"loginRole"})
    public void updateFolderTemplate(DocumentFolderTemplate template) {
        DocumentFolderTemplate t = this.folderTemplateFacade.find(template.getId());
        if (t != null) {
            t.setName(template.getName());
            this.folderTemplateFacade.edit(t);
        }
    }

    @Override
    @RolesAllowed({"loginRole"})
    public DocumentFolderTemplate getFolderTemplate(String name) {
        return this.folderTemplateFacade.findByName(name);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public DocumentFolder addFolderToTemplate(String templateName, DocumentFolder folder) throws Exception {

        DocumentFolderTemplate t = this.folderTemplateFacade.findByName(templateName);
        if (t == null) {
            throw new Exception("Ordnerstruktur " + templateName + " existiert nicht!");
        }

        if (folder == null) {
            throw new Exception("Ordner kann nicht erstellt werden (leer)!");
        }

        if (folder.getName() == null || "".equals(folder.getName().trim())) {
            throw new Exception("Ordnername darf nicht leer sein!");
        }

        if (folder.getParentId() == null || "".equals(folder.getParentId())) {
            throw new Exception("Übergeordneter Ordner darf nicht leer sein!");
        }

        DocumentFolder parent = this.folderFacade.find(folder.getParentId());
        if (parent == null) {
            throw new Exception("Übergeordneter Ordner kann nicht gefunden werden!");
        }

        StringGenerator idGen = new StringGenerator();
        folder.setId(idGen.getID().toString());
        this.folderFacade.create(folder);
        return folder;

    }

    @Override
    @RolesAllowed({"loginRole"})
    public void removeFolderFromTemplate(String folderId) throws Exception {

        if (folderId == null || "".equals(folderId)) {
            throw new Exception("Ordner-ID darf nicht leer sein!");
        }

        DocumentFolder df = this.folderFacade.find(folderId);
        if (df == null) {
            throw new Exception("Ordner kann nicht gefunden werden!");
        }

        this.folderFacade.remove(df);

    }

    @Override
    @RolesAllowed({"loginRole"})
    public DocumentFolder renameFolderInTemplate(String folderId, String newName) throws Exception {

        if (folderId == null || "".equals(folderId)) {
            throw new Exception("Ordner-ID darf nicht leer sein!");
        }

        DocumentFolder df = this.folderFacade.find(folderId);
        if (df == null) {
            throw new Exception("Ordner kann nicht gefunden werden!");
        }

        df.setName(newName);
        this.folderFacade.edit(df);
        return df;

    }

    @Override
    @RolesAllowed({"loginRole"})
    public void cloneFolderTemplate(String sourceTemplateName, String targetTemplateName) throws Exception {
        DocumentFolderTemplate source = this.getFolderTemplate(sourceTemplateName);
        DocumentFolderTemplate target = new DocumentFolderTemplate();
        target.setName(targetTemplateName);
        this.addFolderTemplate(target);
        target = this.getFolderTemplate(targetTemplateName);
        DocumentFolder sourceRoot = source.getRootFolder();
        DocumentFolder targetRoot = target.getRootFolder();
        this.cloneFolderTemplateRecursive(targetTemplateName, sourceRoot, targetRoot);
    }

    private void cloneFolderTemplateRecursive(String targetTemplateName, DocumentFolder from, DocumentFolder to) throws Exception {
        for (DocumentFolder child : from.getChildren()) {
            DocumentFolder newChild = new DocumentFolder();
            newChild.setName(child.getName());
            newChild.setParentId(to.getId());
            this.addFolderToTemplate(targetTemplateName, newChild);
            this.cloneFolderTemplateRecursive(targetTemplateName, child, newChild);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseFolder createCaseFolder(String parentId, String name) throws Exception {

        List<CaseFolder> neighbours = this.caseFolderFacade.findByParentId(parentId);
        for (CaseFolder n : neighbours) {
            if (name.equalsIgnoreCase(n.getName())) {
                throw new Exception("Es existiert bereits ein Ordner mit diesem Namen!");
            }
        }
        if (name == null || "".equals(name)) {
            throw new Exception("Ordnername darf nicht leer sein!");
        }

        CaseFolder cf = new CaseFolder();
        cf.setParentId(parentId);
        cf.setName(name);
        String id = new StringGenerator().getID().toString();
        cf.setId(id);
        this.caseFolderFacade.create(cf);
        return this.caseFolderFacade.find(id);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseFolder updateCaseFolder(CaseFolder folder) throws Exception {
        CaseFolder cf = this.caseFolderFacade.find(folder.getId());
        if (cf != null) {
            List<CaseFolder> neighbours = this.caseFolderFacade.findByParentId(folder.getParentId());
            for (CaseFolder n : neighbours) {
                if (folder.getName().equalsIgnoreCase(n.getName()) && !(folder.getId().equals(n.getId()))) {
                    throw new Exception("Es existiert bereits ein Ordner mit diesem Namen!");
                }
            }
            if (folder.getName() == null || "".equals(folder.getName())) {
                throw new Exception("Ordnername darf nicht leer sein!");
            }

            cf.setName(folder.getName());
            this.caseFolderFacade.edit(cf);
            return this.caseFolderFacade.find(folder.getId());
        } else {
            throw new Exception("Ordner kann nicht gefunden werden!");
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void deleteCaseFolder(String folderId) throws Exception {
        CaseFolder cf = this.caseFolderFacade.find(folderId);
        if (cf != null) {
            this.recursiveDocumentDeletion(cf);
            this.caseFolderFacade.remove(cf);
        } else {
            throw new Exception("Ordner kann nicht gefunden werden!");
        }

    }

    private void recursiveDocumentDeletion(CaseFolder f) throws Exception {
        if (f == null) {
            return;
        }

        ArchiveFileServiceLocal afs = this.context.getBusinessObject(ArchiveFileServiceLocal.class);
        List<ArchiveFileDocumentsBean> folderDocs = this.archiveFileDocumentsFacade.findByFolder(f);
        if (folderDocs != null) {
            for (ArchiveFileDocumentsBean d : folderDocs) {
                afs.removeDocumentInNewTx(d.getId());
            }
        }

        if (f.getChildren() != null) {
            for (CaseFolder child : f.getChildren()) {
                this.recursiveDocumentDeletion(child);
            }
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void moveDocumentsToFolder(Collection<String> documentIds, String folderId) throws Exception {
        CaseFolder target = this.caseFolderFacade.find(folderId);
        if (target == null) {
            log.error("There is no folder with ID " + folderId);
            throw new Exception("Ordner existiert nicht!");
        }

        // check if folder and documents are in same case
        String caseId = null;
        ArrayList<ArchiveFileDocumentsBean> documents = new ArrayList<>();
        for (String docId : documentIds) {
            ArchiveFileDocumentsBean doc = this.archiveFileDocumentsFacade.find(docId);
            if (doc == null) {
                log.error("There is no document with ID " + folderId);
                throw new Exception("Dokument existiert nicht!");
            }
            documents.add(doc);
            if (caseId == null) {
                caseId = doc.getArchiveFileKey().getId();
            } else {
                if (!(doc.getArchiveFileKey().getId().equals(caseId))) {
                    throw new Exception("Alle zu verschiebenden Dokumente müssen zur selben Akte gehören!");
                }
            }
        }

        ArchiveFileBean afb = this.archiveFileFacade.find(caseId);
        if (afb == null) {
            log.error("There is no case with ID " + caseId);
            throw new Exception("Akte existiert nicht!");
        }

        CaseFolder rootFolder = afb.getRootFolder();
        if (!containsFolder(rootFolder, folderId)) {
            log.error("Case " + afb.getId() + " " + afb.getFileNumber() + " does not contain a folder with id " + folderId);
            throw new Exception("Akte " + afb.getFileNumber() + " enthält keinen Ordner mit ID " + folderId);
        }

        StringGenerator idGen = new StringGenerator();
        for (ArchiveFileDocumentsBean doc : documents) {
            doc.setFolder(target);
            doc.bumpVersion(false);
            this.archiveFileDocumentsFacade.edit(doc);
            this.addCaseHistory(idGen.getID().toString(), afb, "Dokument " + doc.getName() + " in den Ordner " + target.getName() + " verschoben");
        }

    }

    private boolean containsFolder(CaseFolder f, String folderId) {
        if (f.getId().equals(folderId)) {
            return true;
        }
        if (f.getChildren() != null) {
            for (CaseFolder c : f.getChildren()) {
                boolean childContainsFolder = containsFolder(c, folderId);
                if (childContainsFolder) {
                    return true;
                }

            }
        }
        return false;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseFolder applyFolderTemplate(String caseId, String templateName) throws Exception {
        DocumentFolderTemplate tpl = this.folderTemplateFacade.findByName(templateName);
        if (tpl == null) {
            throw new Exception("Ordnervorlage " + templateName + " existiert nicht!");
        }

        ArchiveFileBean aFile = this.getArchiveFile(caseId);
        if (aFile == null) {
            throw new Exception("Akte " + caseId + " existiert nicht!");
        }

        CaseFolder rootFolder = aFile.getRootFolder();
        StringGenerator idGen = new StringGenerator();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName(tpl.getRootFolder().getName());
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }

        DocumentFolder tplRoot = tpl.getRootFolder();
        rootFolder.setName(tplRoot.getName());
        this.caseFolderFacade.edit(rootFolder);

        this.applyFolderTemplate(rootFolder, tplRoot, idGen);

        return this.caseFolderFacade.find(rootFolder.getId());
    }

    private void applyFolderTemplate(CaseFolder cf, DocumentFolder tf, StringGenerator idGen) {
        for (DocumentFolder from : tf.getChildren()) {
            if (!cf.hasChild(from.getName())) {
                CaseFolder newChild = new CaseFolder();
                newChild.setId(idGen.getID().toString());
                newChild.setName(from.getName());
                newChild.setParentId(cf.getId());
                this.caseFolderFacade.create(newChild);
                if (cf.getChildren() == null) {
                    cf.setChildren(new ArrayList<>());
                }
                cf.getChildren().add(newChild);
            }
            for (CaseFolder child : cf.getChildren()) {
                if (child.getName().equalsIgnoreCase(from.getName())) {
                    applyFolderTemplate(child, from, idGen);
                    break;
                }
            }
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseFolder applyFolderTemplateById(String caseId, String templateId) throws Exception {
        DocumentFolderTemplate tpl = this.folderTemplateFacade.find(templateId);
        if (tpl == null) {
            throw new Exception("Ordnervorlage mit ID " + templateId + " existiert nicht!");
        }

        ArchiveFileBean aFile = this.getArchiveFile(caseId);
        if (aFile == null) {
            throw new Exception("Akte " + caseId + " existiert nicht!");
        }

        CaseFolder rootFolder = aFile.getRootFolder();
        StringGenerator idGen = new StringGenerator();
        if (rootFolder == null) {
            rootFolder = new CaseFolder();
            rootFolder.setId(idGen.getID().toString());
            rootFolder.setName(tpl.getRootFolder().getName());
            rootFolder.setParentId(null);
            this.caseFolderFacade.create(rootFolder);
            aFile.setRootFolder(rootFolder);
            this.archiveFileFacade.edit(aFile);
        }

        DocumentFolder tplRoot = tpl.getRootFolder();
        rootFolder.setName(tplRoot.getName());
        this.caseFolderFacade.edit(rootFolder);

        this.applyFolderTemplate(rootFolder, tplRoot, idGen);

        return this.caseFolderFacade.find(rootFolder.getId());
    }

    @Override
    @RolesAllowed({"loginRole"})
    public DocumentFolderTemplate getFolderTemplateById(String id) {
        return this.folderTemplateFacade.find(id);
    }

    /**
     * Returns a list of folder representing a hierarchy. First element in the
     * list is the root folder.
     *
     * @param folderId
     * @return
     */
    @Override
    public List<CaseFolder> getFolderHierarchyUnrestricted(String folderId) {
        return getFolderHierarchyImpl(folderId);
    }

    /**
     * Returns a list of folder representing a hierarchy. First element in the
     * list is the root folder.
     *
     * @param folderId
     * @return
     */
    @Override
    @RolesAllowed({"loginRole"})
    public List<CaseFolder> getFolderHierarchy(String folderId) {
        return getFolderHierarchyImpl(folderId);
    }

    private List<CaseFolder> getFolderHierarchyImpl(String folderId) {
        List<CaseFolder> hierarchy = new ArrayList<>();
        if (folderId == null) {
            return hierarchy;
        }

        CaseFolder cf = this.caseFolderFacade.find(folderId);
        if (cf != null) {
            hierarchy.add(cf);
            while (!cf.isRoot()) {
                cf = this.caseFolderFacade.find(cf.getParentId());
                hierarchy.add(cf);

            }
        }
        Collections.reverse(hierarchy);
        return hierarchy;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<ArchiveFileDocumentsBean> getDocumentsBin() {
        Collection<ArchiveFileDocumentsBean> deleted = this.archiveFileDocumentsFacade.findDeleted();
        ArrayList<ArchiveFileDocumentsBean> deletedAllowed = new ArrayList<>();

        String principalId = context.getCallerPrincipal().getName();
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }

        for (ArchiveFileDocumentsBean doc : deleted) {
            if (SecurityUtils.checkGroupsForCase(userGroups, doc.getArchiveFileKey(), this.caseGroupsFacade)) {
                deletedAllowed.add(doc);
            }
        }

        return deletedAllowed;
    }

    private void removeDocumentFromBinImpl(String docId, boolean authCheck, boolean createHistoryEntry) throws Exception {
        StringGenerator idGen = new StringGenerator();
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
        ArchiveFileBean aFile = db.getArchiveFileKey();

        if (authCheck) {
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        }

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aFile.getId() + System.getProperty("file.separator");

        String dstById = dst + db.getId();
        File dbFile = new File(dstById);
        if (dbFile.exists()) {
            boolean deleted = dbFile.delete();
            if (!deleted) {
                // could not delete document, but still let's continue with removal
                log.error("Dokument " + dstById + " konnte nicht gelöscht werden!");
            }
        } else {
            String dstByName = dst + db.getName();
            dbFile = new File(dstByName);
            // legacy files were stored under their name - a name with path elements cannot be one of them
            if (ServerFileUtils.isSimpleName(db.getName()) && dbFile.exists()) {
                boolean deleted = dbFile.delete();
                if (!deleted) {
                    // could not delete document, but still let's continue with removal
                    log.error("Dokument " + dstByName + " konnte nicht gelöscht werden!");
                }
            } else {
                log.warn("Dokument " + dstByName + " existiert nicht und kann nicht gelöscht werden!");
            }

        }

        if (createHistoryEntry) {
            this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument aus dem Papierkorb gelöscht: " + db.getName());
        }

        // scheduled prompts that target this document are deleted with it
        this.aiScheduleService.removeSchedulesForDocument(docId);
        this.archiveFileDocumentsFacade.remove(db);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeDocumentFromBin(String docId) throws Exception {
        this.removeDocumentFromBinImpl(docId, true, true);
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean restoreDocumentFromBin(String docId) throws Exception {
        StringGenerator idGen = new StringGenerator();
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        db.setDeleted(false);
        db.setDeletedBy(null);
        db.setDeletionDate(null);
        db.bumpVersion(true);
        this.archiveFileDocumentsFacade.edit(db);

        // links kept while the document was in the bin become visible again
        this.calendarFacade.documentVisibilityChanged(java.util.Collections.singletonList(docId));

        this.addCaseHistory(idGen.getID().toString(), aFile, "Dokument aus dem Papierkorb wiederhergestellt: " + db.getName());

        DocumentPreview txtPreview = new DocumentPreview("");
        try {
            if (DocumentPreview.supportsPdfPreview(db.getName())) {

                ServerSettingsBean sb = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_STIRLINGPDF_ENDPOINT);
                StirlingPdfAPI pdfApi = null;
                if (sb != null && !ServerStringUtils.isEmpty(sb.getSettingValue())) {
                    pdfApi = new StirlingPdfAPI(sb.getSettingValue(), 5000, 120000);
                }

                PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, pdfApi);
                txtPreview = pg.createPreview(aFile.getId(), docId, db.getName(), DocumentPreview.TYPE_TEXT);
                DocumentPreview pdfPreview = pg.createPreview(aFile.getId(), docId, db.getName(), DocumentPreview.TYPE_PDF);
            } else {
                PreviewGenerator pg = new PreviewGenerator(this.archiveFileDocumentsFacade, null);
                txtPreview = pg.createPreview(aFile.getId(), docId, db.getName(), DocumentPreview.TYPE_TEXT);
            }
        } catch (Throwable t) {
            log.error("Error creating document preview", t);
        }

        try {
            SearchIndexRequest req = new SearchIndexRequest(SearchIndexRequest.ACTION_ADD);
            req.setArchiveFileId(aFile.getId());
            req.setArchiveFileName(aFile.getName());
            req.setArchiveFileNumber(aFile.getFileNumber());
            req.setFileName(db.getName());
            req.setId(docId);
            req.setText(txtPreview.getText());

            this.publishSearchIndexRequest(req);
        } catch (Throwable t) {
            log.error("Error publishing search index request ADD", t);
        }

        DocumentCreatedEvent evt = new DocumentCreatedEvent();
        evt.setDocumentId(docId);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(db.getName());
        this.newDocumentEvent.fireAsync(evt);

        return true;
    }

    @Override
    public void purgeDocumentBin() throws Exception {

        int retentionDays = 7;
        ServerSettingsBean retentionDaysValue = settingsFacade.find("jlawyer.server.documents.bin.retentiondays");

        if (retentionDaysValue != null) {
            String retentionDaysString = "7";
            try {
                retentionDaysString = retentionDaysValue.getSettingValue();
                if (retentionDaysString != null) {
                    retentionDays = Integer.parseInt(retentionDaysString);
                }
            } catch (Throwable t) {
                log.error("Value jlawyer.server.documents.bin.retentiondays is not a valid integer: " + retentionDaysString);
            }
        }

        // a retention of 0 or less disables automatic purging - without this guard, 0 would purge the whole bin
        if (retentionDays <= 0) {
            log.info("automatic purging of the documents bin is disabled (retention days: " + retentionDays + ")");
            return;
        }

        Collection<ArchiveFileDocumentsBean> deleted = this.archiveFileDocumentsFacade.findDeleted();
        long retentionMillis = (long) retentionDays * 24l * 60l * 60l * 1000l;
        long now = System.currentTimeMillis();
        for (ArchiveFileDocumentsBean doc : deleted) {
            Date delDate = doc.getDeletionDate();
            if (delDate != null) {
                long deletionDate = delDate.getTime();
                if ((now - deletionDate) > retentionMillis) {
                    this.removeDocumentFromBinImpl(doc.getId(), false, false);
                }
            } else {
                log.error("document in bin has no deletion date: " + doc.getId());
            }

        }

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Collection<Keyword> extractKeywordsFromDocument(String docId) throws Exception {

        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
        if (db == null) {
            log.error("Document with id " + docId + " does not exist");
            throw new Exception("Dokument mit ID " + docId + " existiert nicht!");
        }
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(db.getArchiveFileKey()));

        DocumentPreview preview = this.getDocumentPreviewImpl(docId, DocumentPreview.TYPE_TEXT);
        if (preview == null || ServerStringUtils.isEmpty(preview.getText())) {
            return new ArrayList<>();
        }

        return this.extractKeywordsFromText(preview.getText());
    }

    @Override
    @RolesAllowed({"loginRole"})
    public Collection<Keyword> extractKeywordsFromText(String text) throws Exception {

        ArrayList<Keyword> result = new ArrayList<>();
        ArrayList<String> numbers = new ArrayList<>();
        Iterator<PhoneNumberMatch> existsPhone = PhoneNumberUtil.getInstance().findNumbers(text, "DE").iterator();
        while (existsPhone.hasNext()) {
            PhoneNumberMatch match = existsPhone.next();
            String number = "+" + match.number().getCountryCode() + match.number().getNationalNumber();
            if (!numbers.contains(number)) {
                numbers.add(number);
                result.add(new Keyword(number, Keyword.TYPE_PHONENR));
            }
        }

        return result;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setCaseFolderSettings(String folderId, CaseFolderSettings folderSettings) throws Exception {
        CaseFolder folder = this.caseFolderFacade.find(folderId);
        if (folder == null) {
            log.error("case folder with id " + folderId + " could not be found");
            throw new Exception("Ordner nicht gefunden - Einstellungen werden nicht gespeichert.");
        }

        CaseFolderSettings currentSettings = this.caseFolderSettingsFacade.findByFolderAndPrincipal(folder, context.getCallerPrincipal().getName());

        if (currentSettings == null && folderSettings.isHidden()) {
            // not blacklisted - create blacklist entry
            StringGenerator idGen = new StringGenerator();
            folderSettings.setId(idGen.getID().toString());
            folderSettings.setPrincipal(context.getCallerPrincipal().getName());
            folderSettings.setFolder(folder);
            this.caseFolderSettingsFacade.create(folderSettings);
        } else if (currentSettings != null && !(folderSettings.isHidden())) {
            // blacklisted, but should not be
            this.caseFolderSettingsFacade.remove(currentSettings);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public HashMap<String, CaseFolderSettings> getCaseFolderSettings(List<String> folderIds) throws Exception {
        HashMap<String, CaseFolderSettings> result = new HashMap<>();
        for (String folderId : folderIds) {
            CaseFolder f = this.caseFolderFacade.find(folderId);
            if (f != null) {
                CaseFolderSettings fs = this.caseFolderSettingsFacade.findByFolderAndPrincipal(f, context.getCallerPrincipal().getName());
                if (fs != null) {
                    result.put(folderId, fs);
                }
            } else {
                log.warn("Folder does not exist, returning no settings for it" + folderId);
            }

        }

        return result;

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public void enableCaseSync(List<String> caseIds, String principalId, boolean enabled) throws Exception {
        AppUserBean au = this.userFacade.find(principalId);
        if (au == null) {
            throw new Exception("Nutzer '" + principalId + "' nicht vorhanden!");
        }

        StringGenerator idGen = new StringGenerator();
        for (String cId : caseIds) {
            ArchiveFileBean afb = this.archiveFileFacade.find(cId);
            if (afb == null) {
                log.warn("Case " + cId + " does not exist - skip setting sync settings");
                continue;
            }
            CaseSyncSettings syncSet = this.caseSyncFacade.findByCaseAndUser(afb, au);
            if (enabled) {
                if (syncSet == null) {
                    syncSet = new CaseSyncSettings();
                    syncSet.setId(idGen.getID().toString());
                    syncSet.setArchiveFileKey(afb);
                    syncSet.setUser(au);
                    this.caseSyncFacade.create(syncSet);
                }
            } else {
                if (syncSet != null) {
                    this.caseSyncFacade.remove(syncSet);
                }
            }
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<CaseSyncSettings> getCaseSyncs(String caseId) {
        ArchiveFileBean afb = this.archiveFileFacade.find(caseId);
        if (afb == null) {
            return new ArrayList<>();
        }

        return this.caseSyncsForCaller(this.caseSyncFacade.findByCase(afb));
    }

    /**
     * Copies sync settings, with the users the way the caller may see them. The managed entities are
     * not changed.
     */
    private List<CaseSyncSettings> caseSyncsForCaller(List<CaseSyncSettings> syncs) {
        List<CaseSyncSettings> resultList = new ArrayList<>(syncs.size());
        for (CaseSyncSettings s : syncs) {
            CaseSyncSettings copy = new CaseSyncSettings(s.getId());
            copy.setArchiveFileKey(s.getArchiveFileKey());
            copy.setUser(SecurityUtils.userForCaller(s.getUser(), this.context));
            resultList.add(copy);
        }
        return resultList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<CaseSyncSettings> getCaseSyncsForUser(String principalId) throws Exception {
        AppUserBean au = this.userFacade.find(principalId);
        if (au == null) {
            return new ArrayList<>();
        }

        return this.caseSyncsForCaller(this.caseSyncFacade.findByUser(au));
    }

    private void migrateDocument(String dir, String docId, String docName) {

        if (new File(dir + docId).exists()) {
            return;
        }
        if (!ServerFileUtils.isSimpleName(docName)) {
            // legacy files were stored under their name - a name with path elements cannot be one of them
            return;
        }

        File dstDir = new File(dir);
        dstDir.mkdirs();

        File oldFile = new File(dir + docName);
        if (oldFile.exists()) {
            File toFile = new File(dir + docId);
            if (!oldFile.renameTo(toFile)) {
                log.error("Could not rename file " + oldFile.getAbsolutePath() + " to " + toFile.getAbsolutePath());
            }
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public DataBucket getDocumentContentBucket(String id) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        if (db == null) {
            log.error("Document with id " + id + " does not exist");
            throw new ResourceNotFoundException("Dokument mit ID " + id + " existiert nicht!");
        }
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        String localBaseDir = System.getProperty("jlawyer.server.basedirectory");
        localBaseDir = localBaseDir.trim();
        if (!localBaseDir.endsWith(System.getProperty("file.separator"))) {
            localBaseDir = localBaseDir + System.getProperty("file.separator");
        }

        String dst = localBaseDir + "archivefiles" + System.getProperty("file.separator") + aId + System.getProperty("file.separator");

        this.migrateDocument(dst, db.getId(), db.getName());

        String dstId = dst + db.getId();

        File dstFile = new File(dstId);
        if (!(dstFile.exists())) {
            throw new Exception("Dokument " + db.getName() + " existiert nicht!");
        }

        DataBucket bucket = DataBucketUtils.newBucket(db.getName(), context.getCallerPrincipal().getName());
        String bucketFile = DataBucketUtils.getLocalFile(bucket);

        Path srcPath = Paths.get(dstId);
        Path bucketPath = Paths.get(bucketFile);
        Files.copy(srcPath, bucketPath, StandardCopyOption.REPLACE_EXISTING);

        bucket.setTotalSize(new File(bucketFile).length());
        DataBucketUtils.fillBucket(bucket);

        return bucket;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean setDocumentHighlights(String id, int highlight1, int highlight2) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        String aId = db.getArchiveFileKey().getId();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), db.getArchiveFileKey(), this.securityFacade, this.getAllowedGroups(aId));

        if (db.getHighlight1() != highlight1 || db.getHighlight2() != highlight2) {
            db.setHighlight1(highlight1);
            db.setHighlight2(highlight2);
            db.bumpVersion(false);
            this.archiveFileDocumentsFacade.edit(db);
        }

        return true;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Invoice addInvoice(String caseId, InvoicePool invoicePool, InvoiceType invoiceType, String currency) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            InvoiceType iType = this.invoicesTypesFacade.find(invoiceType.getId());
            if (iType == null) {
                log.error("Could not find invoice type with id " + invoiceType.getId());
                throw new Exception("Ungültiger Rechnungstyp");
            }

            InvoicePool pool = this.invoicesPoolsFacade.find(invoicePool.getId());
            if (pool == null) {
                log.error("Could not find invoice pool with id " + invoicePool.getId());
                throw new Exception("Ungültiger Rechnungsnummernkreis");
            }

            StringGenerator idGen = new StringGenerator();

            Invoice i = new Invoice();
            i.setArchiveFileKey(aFile);
            i.setContact(null);
            i.setCreationDate(new Date());
            i.setDescription("");
            i.setSmallBusiness(pool.isSmallBusiness());
            i.setInvoiceType(iType);
            i.setTotal(BigDecimal.ZERO);
            i.setTotalGross(BigDecimal.ZERO);
            i.setCurrency(currency);
            i.setLastPoolId(pool.getId());
            i.setPaymentType(Invoice.PAYMENTTYPE_BANKTRANSFER);

            Date paymentDate = new Date();
            LocalDateTime localDateTime = paymentDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            localDateTime = localDateTime.plusDays(pool.getPaymentTerm());
            paymentDate = Date.from(localDateTime.atZone(ZoneId.systemDefault()).toInstant());
            i.setDueDate(paymentDate);

            i.setId(idGen.getID().toString());
            i.setInvoiceNumber(this.invoiceService.nextInvoiceNumber(pool));
            i.setName(aFile.getReason());
            if (aFile.getDateCreated() != null) {
                i.setPeriodFrom(aFile.getDateCreated());
            } else {
                i.setPeriodFrom(new Date());
            }
            i.setPeriodTo(new Date());
            i.setStatus(Invoice.STATUS_NEW);

            // check for conflicting invoice numbers
            Invoice conflictingInvoice = this.invoicesFacade.findByInvoiceNumber(i.getInvoiceNumber());
            if (conflictingInvoice != null) {
                throw new Exception("Es gibt bereits einen Beleg mit der Nummer '" + i.getInvoiceNumber() + "' - bitte die Einstellungen des Nummernkreises '" + pool.getDisplayName() + "' prüfen!");
            }

            this.invoicesFacade.create(i);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Beleg erstellt (" + i.getInvoiceNumber() + ", " + i.getInvoiceType().getDisplayName() + ")");

            return this.invoicesFacade.find(i.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public InvoicePosition addInvoicePosition(String invoiceId, InvoicePosition position) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            StringGenerator idGen = new StringGenerator();
            position.setId(idGen.getID().toString());
            position.setInvoice(invoice);

            this.invoicePositionsFacade.create(position);
            this.updateInvoiceTotal(invoiceId);
            return this.invoicePositionsFacade.find(position.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public InvoicePosition updateInvoicePosition(String invoiceId, InvoicePosition position) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            InvoicePosition updatePos = this.invoicePositionsFacade.find(position.getId());
            updatePos.setDescription(position.getDescription());
            updatePos.setName(position.getName());
            updatePos.setPosition(position.getPosition());
            updatePos.setTaxRate(position.getTaxRate());
            updatePos.setTotal(position.getTotal());
            updatePos.setUnitPrice(position.getUnitPrice());
            updatePos.setUnits(position.getUnits());
            this.invoicePositionsFacade.edit(updatePos);
            this.updateInvoiceTotal(invoiceId);
            return this.invoicePositionsFacade.find(updatePos.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeInvoicePosition(String invoiceId, InvoicePosition position) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            InvoicePosition removePos = this.invoicePositionsFacade.find(position.getId());
            this.invoicePositionsFacade.remove(removePos);
            // timesheet positions are linked to the invoice, not to individual invoice positions
            // - once the last position is gone, there is nothing left that bills them
            if (this.invoicePositionsFacade.findByInvoice(invoice).isEmpty()) {
                this.unlinkTimesheetPositions(invoice);
            }
            this.updateInvoiceTotal(invoiceId);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    private void unlinkTimesheetPositions(Invoice invoice) {
        for (TimesheetPosition tp : this.timesheetPositionsFacade.findByInvoice(invoice)) {
            tp.setInvoice(null);
            this.timesheetPositionsFacade.edit(tp);
        }
    }

    private void updateInvoiceTotal(String invoiceId) throws Exception {
        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        List<InvoicePosition> positions = this.invoicePositionsFacade.findByInvoice(invoice);
        if (positions == null) {
            positions = new ArrayList<>();
        }

        BigDecimal newTotalNet = BigDecimal.ZERO;
        BigDecimal newTotalGross = BigDecimal.ZERO;
        Map<BigDecimal, BigDecimal> taxRateToNetSum = new HashMap<>();

        for (InvoicePosition p : positions) {
            BigDecimal net = p.getTotal().setScale(2, RoundingMode.HALF_UP);
            newTotalNet = newTotalNet.add(net);

            BigDecimal taxRate = p.getTaxRate();

            // Kumulierung der Netto-Beträge pro Steuersatz
            taxRateToNetSum.put(
                    taxRate,
                    taxRateToNetSum.getOrDefault(taxRate, BigDecimal.ZERO).add(net)
            );
        }

        // Bruttosumme berechnen - ohne ausgewiesene USt (smallBusiness=false) entspricht sie wie im Belegdialog der Nettosumme
        if (invoice.isSmallBusiness()) {
            for (Map.Entry<BigDecimal, BigDecimal> entry : taxRateToNetSum.entrySet()) {
                BigDecimal taxRate = entry.getKey();
                BigDecimal netSum = entry.getValue();
                BigDecimal taxFactor = taxRate.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
                BigDecimal grossPart = netSum.multiply(BigDecimal.ONE.add(taxFactor)).setScale(2, RoundingMode.HALF_UP);
                newTotalGross = newTotalGross.add(grossPart);
            }
        } else {
            newTotalGross = newTotalNet;
        }

        // Gesamtsummen setzen (mit kaufmännischer Rundung)
        invoice.setTotal(newTotalNet.setScale(2, RoundingMode.HALF_UP));
        invoice.setTotalGross(newTotalGross.setScale(2, RoundingMode.HALF_UP));
        this.invoicesFacade.edit(invoice);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<InvoicePosition> getInvoicePositions(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            return this.invoicePositionsFacade.findByInvoice(invoice);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Invoice> getInvoicesForDocument(String docId) throws Exception {
        // this call will also check if caller is allowed for this case
        ArchiveFileDocumentsBean doc = this.getDocument(docId);

        return this.invoicesFacade.findByInvoiceDocument(doc);

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileDocumentsBean getInvoiceDocument(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            return invoice.getInvoiceDocument();
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }


    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Invoice updateInvoice(String caseId, Invoice invoice) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            Invoice updatedInvoice = this.invoicesFacade.find(invoice.getId());
            updatedInvoice.setContact(invoice.getContact());
            updatedInvoice.setDescription(invoice.getDescription());
            updatedInvoice.setCreationDate(invoice.getCreationDate());
            updatedInvoice.setDueDate(invoice.getDueDate());
            updatedInvoice.setInvoiceNumber(invoice.getInvoiceNumber());
            updatedInvoice.setName(invoice.getName());
            updatedInvoice.setPeriodFrom(invoice.getPeriodFrom());
            updatedInvoice.setPeriodTo(invoice.getPeriodTo());
            updatedInvoice.setStatus(invoice.getStatus());
            updatedInvoice.setSmallBusiness(invoice.isSmallBusiness());
            updatedInvoice.setCurrency(invoice.getCurrency());
            updatedInvoice.setSender(invoice.getSender());
            updatedInvoice.setPaymentType(invoice.getPaymentType());
            updatedInvoice.setBuyerOrderReference(invoice.getBuyerOrderReference());

            this.invoicesFacade.edit(updatedInvoice);
            this.updateInvoiceTotal(invoice.getId());

            // invoices may have no type yet, the type is assigned afterwards via updateInvoiceType
            String typeName = updatedInvoice.getInvoiceType() != null ? updatedInvoice.getInvoiceType().getDisplayName() : "ohne Belegart";
            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Beleg geändert (" + updatedInvoice.getInvoiceNumber() + ", " + updatedInvoice.getStatusString() + ", " + typeName + ")");

            return this.invoicesFacade.find(updatedInvoice.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Payment updatePayment(String caseId, Payment payment) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            this.enforcePaymentFieldLengths(payment);
            if (!Payment.isTotalValidForStatus(payment.getStatus(), payment.getTotal())) {
                throw new Exception(Payment.MSG_ZERO_TOTAL);
            }

            Payment updatedPayment = this.paymentsFacade.find(payment.getId());
            updatedPayment.setContact(payment.getContact());
            updatedPayment.setDescription(payment.getDescription());
            updatedPayment.setCreationDate(payment.getCreationDate());
            updatedPayment.setTargetDate(payment.getTargetDate());
            updatedPayment.setPaymentNumber(payment.getPaymentNumber());
            updatedPayment.setName(payment.getName());
            updatedPayment.setStatus(payment.getStatus());
            updatedPayment.setCurrency(payment.getCurrency());
            updatedPayment.setSender(payment.getSender());
            updatedPayment.setPaymentType(payment.getPaymentType());
            updatedPayment.setReason(payment.getReason());
            updatedPayment.setTotal(payment.getTotal());

            this.paymentsFacade.edit(updatedPayment);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zahlung geändert (" + updatedPayment.getPaymentNumber() + ", " + updatedPayment.getStatusString() + ", " + updatedPayment.getPaymentType() + ")");

            return this.paymentsFacade.find(updatedPayment.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeAllInvoicePositions(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            for (InvoicePosition pos : this.invoicePositionsFacade.findByInvoice(invoice)) {
                this.invoicePositionsFacade.remove(pos);
            }
            this.unlinkTimesheetPositions(invoice);
            this.updateInvoiceTotal(invoiceId);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Invoice updateInvoiceType(String caseId, Invoice invoice, InvoicePool invoicePool, InvoiceType invoiceType) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            Invoice existingInvoice = this.invoicesFacade.find(invoice.getId());
            boolean poolChange = (existingInvoice.getLastPoolId() != null && invoicePool == null)
                    || (existingInvoice.getLastPoolId() == null && invoiceType != null)
                    || (existingInvoice.getLastPoolId() != null && invoicePool != null && !(existingInvoice.getLastPoolId().equals(invoicePool.getId())));
            boolean typeChange = (existingInvoice.getInvoiceType() != null && invoiceType == null)
                    || (existingInvoice.getInvoiceType() == null && invoiceType != null)
                    || (existingInvoice.getInvoiceType() != null && invoiceType != null && !(existingInvoice.getInvoiceType().getId().equals(invoiceType.getId())));
            if (poolChange || typeChange) {
                // types have changed
                if (poolChange) {
                    InvoicePool pool = null;
                    if (invoicePool != null) {
                        pool = this.invoicesPoolsFacade.find(invoicePool.getId());
                    }
                    if (pool == null) {
                        if (invoicePool != null) {
                            log.error("Could not find invoice pool with id " + invoicePool.getId());
                        } else {
                            log.error("Could not find invoice pool for invoice with id " + invoice.getId());
                        }
                        throw new Exception("Ungültiger Rechnungsnummernkreis");
                    }

                    String newInvoiceNumber = this.invoiceService.nextInvoiceNumber(pool);
                    // check for conflicting invoice numbers before the invoice is modified
                    Invoice conflictingInvoice = this.invoicesFacade.findByInvoiceNumber(newInvoiceNumber);
                    if (conflictingInvoice != null && !conflictingInvoice.getId().equals(existingInvoice.getId())) {
                        throw new Exception("Es gibt bereits einen Beleg mit der Nummer '" + newInvoiceNumber + "' - bitte die Einstellungen des Nummernkreises '" + pool.getDisplayName() + "' prüfen!");
                    }

                    existingInvoice.setInvoiceNumber(newInvoiceNumber);
                    existingInvoice.setSmallBusiness(pool.isSmallBusiness());
                    existingInvoice.setLastPoolId(pool.getId());
                }
                if (typeChange) {
                    if (invoiceType != null) {
                        existingInvoice.setInvoiceType(this.invoicesTypesFacade.find(invoiceType.getId()));
                    } else {
                        existingInvoice.setInvoiceType(null);
                    }
                }

                this.invoicesFacade.edit(existingInvoice);
                if (poolChange) {
                    // the pool determines whether VAT is shown, which changes the gross total
                    this.updateInvoiceTotal(existingInvoice.getId());
                }
                this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Belegart oder Nummernkreis geändert (" + existingInvoice.getInvoiceNumber() + ", " + existingInvoice.getInvoiceType().getDisplayName() + ")");
            }

            return this.invoicesFacade.find(existingInvoice.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readAddressRole"})
    public List<Invoice> getInvoicesForAddress(String addressId, boolean turnOverOnly) throws Exception {
        String principalId = context.getCallerPrincipal().getName();
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }

        AddressBean adr = this.addressFacade.find(addressId);
        if (adr == null) {
            throw new Exception("Adresse " + addressId + " kann nicht gefunden werden");
        }

        List<Invoice> invoices = this.invoicesFacade.findByAddress(adr);
        List<Invoice> result = new ArrayList<>();
        for (Invoice inv : invoices) {
            ArchiveFileBean aFile = inv.getArchiveFileKey();

            boolean allowed = false;
            if (aFile != null) {
                if (principalId != null) {
                    if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                        allowed = true;
                    }
                } else {
                    allowed = true;
                }
            } else {
                allowed = true;
            }

            if (!allowed) {
                continue;
            }

            if (turnOverOnly && !inv.getInvoiceType().isTurnOver()) {
                continue;
            }

            result.add(inv);
        }
        return result;

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeInvoice(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            this.invoicesFacade.remove(invoice);
            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Beleg gelöscht (" + invoice.getInvoiceNumber() + ", " + invoice.getInvoiceType().getDisplayName() + ")");
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void linkInvoiceDocument(String documentId, String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileDocumentsBean document = this.archiveFileDocumentsFacade.find(documentId);
        if (document == null) {
            log.error("Document " + documentId + " can not be found and not linked to invoice " + invoiceId);
            throw new Exception("Dokument kann nicht gefunden werden!");
        }

        ArchiveFileBean aFile = document.getArchiveFileKey();
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            Invoice updatedInvoice = this.invoicesFacade.find(invoiceId);

            // check for existing linked document
            if (updatedInvoice.getInvoiceDocument() != null) {
                this.removeDocument(updatedInvoice.getInvoiceDocument().getId());
            }

            updatedInvoice.setInvoiceDocument(document);
            this.invoicesFacade.edit(updatedInvoice);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Invoice copyInvoice(String invoiceId, String toCaseId, InvoicePool invoicePool, boolean asCredit) throws Exception {
        return copyInvoice(invoiceId, toCaseId, invoicePool, asCredit, true, null, null, null);
    }
    
    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Invoice copyInvoice(String invoiceId, String toCaseId, InvoicePool invoicePool, boolean asCredit, boolean markAsCopy, Date periodFrom, Date periodTo, Date due) throws Exception {

        Invoice oldInvoice = this.invoicesFacade.find(invoiceId);
        if (oldInvoice == null) {
            throw new Exception("Rechnung " + invoiceId + " existiert nicht.");
        }

        // the caller must be allowed to see the source case, not only the target case
        ArchiveFileBean sourceCase = oldInvoice.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), sourceCase, this.securityFacade, this.getAllowedGroups(sourceCase));

        if(invoicePool==null) {
            invoicePool=this.invoicesPoolsFacade.find(oldInvoice.getLastPoolId());
        }
        if(toCaseId==null) {
            toCaseId=oldInvoice.getArchiveFileKey().getId();
        }

        Invoice newInvoice = this.addInvoice(toCaseId, invoicePool, oldInvoice.getInvoiceType(), oldInvoice.getCurrency());
        
        if(oldInvoice.getArchiveFileKey().getId().equals(toCaseId)) {
            newInvoice.setContact(oldInvoice.getContact());
            newInvoice.setPaymentType(oldInvoice.getPaymentType());
        } else {
            newInvoice.setContact(null);
            newInvoice.setPaymentType(Invoice.PAYMENTTYPE_BANKTRANSFER);
        }
        
        newInvoice.setBuyerOrderReference(oldInvoice.getBuyerOrderReference());
        newInvoice.setCreationDate(new Date());
        newInvoice.setCurrency(oldInvoice.getCurrency());
        newInvoice.setDescription(oldInvoice.getDescription());

        if(due == null) {
            Date paymentDate = new Date();
            LocalDateTime localDateTime = paymentDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            localDateTime = localDateTime.plusDays(invoicePool.getPaymentTerm());
            paymentDate = Date.from(localDateTime.atZone(ZoneId.systemDefault()).toInstant());
            newInvoice.setDueDate(paymentDate);
        } else {
            newInvoice.setDueDate(due);
        }

        if(markAsCopy)
            newInvoice.setName("Kopie von '" + oldInvoice.getName() + "'");
        else
            newInvoice.setName(oldInvoice.getName());
        
        if(periodFrom==null)
            newInvoice.setPeriodFrom(oldInvoice.getPeriodFrom());
        else
            newInvoice.setPeriodFrom(periodFrom);
        
        if(periodTo==null)
            newInvoice.setPeriodTo(oldInvoice.getPeriodTo());
        else
            newInvoice.setPeriodTo(periodTo);
            
        newInvoice.setStatus(Invoice.STATUS_NEW);
        if (oldInvoice.getTotal() != null && oldInvoice.getTotalGross() != null && asCredit) {
            newInvoice.setTotal(oldInvoice.getTotal().negate());
            newInvoice.setTotalGross(oldInvoice.getTotalGross().negate());
        } else {
            newInvoice.setTotal(oldInvoice.getTotal());
            newInvoice.setTotalGross(oldInvoice.getTotalGross());
        }

        this.updateInvoice(toCaseId, newInvoice);

        List<InvoicePosition> positions = this.invoicePositionsFacade.findByInvoice(oldInvoice);
        for (InvoicePosition pos : positions) {
            InvoicePosition clone = new InvoicePosition();
            clone.setDescription(pos.getDescription());
            clone.setInvoice(newInvoice);
            clone.setName(pos.getName());
            clone.setPosition(pos.getPosition());
            clone.setTaxRate(pos.getTaxRate());
            clone.setUnits(pos.getUnits());
            clone.setUnitPrice(pos.getUnitPrice());
            
            if (pos.getUnitPrice() != null && pos.getTotal() != null && asCredit) {
                clone.setUnits(pos.getUnits().negate());
                clone.setTotal(pos.getTotal().negate());
            } else {
                clone.setTotal(pos.getTotal());
            }
            
            this.addInvoicePosition(newInvoice.getId(), clone);
        }

        return this.invoicesFacade.find(newInvoice.getId());
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Timesheet addTimesheet(String caseId, Timesheet timesheet) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        if (ServerStringUtils.isEmpty(timesheet.getName())) {
            throw new Exception("Projektname darf nicht leer sein!");
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            StringGenerator idGen = new StringGenerator();
            timesheet.setId(idGen.getID().toString());
            timesheet.setArchiveFileKey(aFile);
            timesheet.setPercentageDone(0f);

            this.timesheetFacade.create(timesheet);

            List<TimesheetPositionTemplate> allTpls = this.timesheetPositionTemplateFacade.findAll();
            for (TimesheetPositionTemplate tpl : allTpls) {
                TimesheetAllowedPositionTpl allowedTpl = new TimesheetAllowedPositionTpl();
                allowedTpl.setId(idGen.getID().toString());
                allowedTpl.setPositionTemplateId(tpl.getId());
                allowedTpl.setTimesheetId(timesheet.getId());
                this.timesheetAllowedTemplatesFacade.create(allowedTpl);
            }

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zeiterfassungsprojekt erstellt (" + timesheet.getName() + ")");

            return this.timesheetFacade.find(timesheet.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    private float getTimesheetPercentageDone(Timesheet ts) {
        if (!ts.isLimited()) {
            return 0f;
        }

        // avoid div by zero
        if (ts.getLimit().compareTo(BigDecimal.ZERO) == 0) {
            return 0f;
        }

        List<TimesheetPosition> positions = this.timesheetPositionsFacade.findByTimesheet(ts);
        BigDecimal currentTotal = BigDecimal.ZERO;
        for (TimesheetPosition p : positions) {
            currentTotal = currentTotal.add(p.calculateTotal(ts.getInterval()));
        }
        return currentTotal.divide(ts.getLimit(), 2, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100f)).floatValue();

    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Timesheet updateTimesheet(String caseId, Timesheet timesheet) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        if (ServerStringUtils.isEmpty(timesheet.getName())) {
            throw new Exception("Projektname darf nicht leer sein!");
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            Timesheet updatedTimesheet = this.timesheetFacade.find(timesheet.getId());
            updatedTimesheet.setDescription(timesheet.getDescription());
            updatedTimesheet.setInterval(timesheet.getInterval());
            updatedTimesheet.setLimit(timesheet.getLimit());
            updatedTimesheet.setLimited(timesheet.isLimited());
            updatedTimesheet.setName(timesheet.getName());
            updatedTimesheet.setStatus(timesheet.getStatus());

            if (timesheet.isLimited()) {
                float pctDone = getTimesheetPercentageDone(timesheet);
                updatedTimesheet.setPercentageDone(pctDone);
            } else {
                updatedTimesheet.setPercentageDone(0f);
            }

            this.timesheetFacade.edit(updatedTimesheet);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zeiterfassungsprojekt geändert (" + updatedTimesheet.getName() + ")");

            return this.timesheetFacade.find(updatedTimesheet.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeTimesheet(String timesheetId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            this.timesheetFacade.remove(timesheet);
            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zeiterfassungsprojekt gelöscht (" + timesheet.getName() + ")");
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public Timesheet getTimesheet(String timesheetId) throws Exception {
        Timesheet sheet = this.timesheetFacade.find(timesheetId);
        if (sheet != null) {
            this.checkTimesheetAccess(sheet);
        }
        return sheet;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Timesheet> getTimesheets(String caseId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            return this.timesheetFacade.findByArchiveFileKey(aFile);
        } else {
            return new ArrayList<>();
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<TimesheetPosition> getTimesheetPositions(String timesheetId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            return this.timesheetPositionsFacade.findByTimesheet(timesheet);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<TimesheetPosition> getOpenTimesheetPositions(String principal) throws Exception {
        this.checkOwnPrincipal(principal);
        return this.timesheetPositionsFacade.findOpenByPrincipal(principal);

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Timesheet> getOpenTimesheets(String caseId) throws Exception {
        List<Timesheet> allOpen = this.timesheetFacade.findByStatus(Timesheet.STATUS_OPEN);
        List<Timesheet> allOpenAllowed = new ArrayList<>();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        for (Timesheet ts : allOpen) {
            ArchiveFileBean ab = ts.getArchiveFileKey();
            if (allowedCases.contains(ab.getId())) {
                if (caseId == null || ab.getId().equals(caseId)) {
                    allOpenAllowed.add(ts);
                }
            }
        }
        return allOpenAllowed;

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Timesheet> getOpenTimesheets() throws Exception {
        List<Timesheet> allOpen = this.timesheetFacade.findByStatus(Timesheet.STATUS_OPEN);
        List<Timesheet> allOpenAllowed = new ArrayList<>();

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        for (Timesheet ts : allOpen) {
            ArchiveFileBean ab = ts.getArchiveFileKey();
            if (allowedCases.contains(ab.getId())) {
                allOpenAllowed.add(ts);
            }
        }
        return allOpenAllowed;

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<TimesheetPosition> getLastTimesheetPositions(String caseId, String principal) throws Exception {
        this.checkOwnPrincipal(principal);
        // returns the timesheet positions last used by the user
        //   any open position
        //   latest closed position for timesheets that have no open position (provide access to last used log)
        //   project must be in status "open"
        //   position must have been logged by the given user
        //   case must be accessible by the caller (and match caseId, if given)

        Set<String> allowedCases = null;
        try {
            allowedCases = SecurityUtils.getAllowedCasesForUser(context.getCallerPrincipal().getName(), this.securityFacade);
        } catch (Exception ex) {
            log.error("Unable to determine allowed cases for user " + context.getCallerPrincipal().getName(), ex);
            throw new EJBException("Akten für Nutzer " + context.getCallerPrincipal().getName() + "' konnten nicht ermittelt werden.", ex);
        }

        JDBCUtils utils = new JDBCUtils();
        Connection con = null;
        ResultSet rs = null;
        PreparedStatement st = null;
        ArrayList<TimesheetPosition> list = new ArrayList<>();
        try {
            con = utils.getConnection();
            // get all timesheet positions where time_stopped is null (timer is currently active) or the position is the last one used for this timesheet
            st = con.prepareStatement("SELECT p.id, p.timesheet_id, p.time_stopped\n"
                    + "FROM timesheet_positions p\n"
                    + "JOIN timesheets t ON p.timesheet_id = t.id\n"
                    + "WHERE t.status = 10\n"
                    + "  AND p.principal = ?\n"
                    + (caseId != null ? "  AND t.case_id = ?\n" : "")
                    + "  AND (\n"
                    + "       p.time_stopped IS NULL\n"
                    + "       OR p.time_stopped = (\n"
                    + "            SELECT MAX(p2.time_stopped)\n"
                    + "            FROM timesheet_positions p2\n"
                    + "            WHERE p2.timesheet_id = p.timesheet_id\n"
                    + "              AND p2.principal = p.principal\n"
                    + "       )\n"
                    + "  )\n"
                    + "ORDER BY p.time_stopped IS NOT NULL, p.time_stopped DESC, p.time_started DESC");
            st.setString(1, principal);
            if (caseId != null) {
                st.setString(2, caseId);
            }
            rs = st.executeQuery();

            while (rs.next()) {
                String id = rs.getString(1);

                TimesheetPosition dto = this.timesheetPositionsFacade.find(id);
                // skip positions of cases the caller may no longer access, e.g. after a change of group permissions
                if (dto != null && dto.getTimesheet() != null && dto.getTimesheet().getArchiveFileKey() != null
                        && allowedCases.contains(dto.getTimesheet().getArchiveFileKey().getId())) {
                    list.add(dto);
                }

            }
        } catch (SQLException sqle) {
            log.error("Error finding last timesheet positions", sqle);
            throw new EJBException("Zuletzt genutzte Zeiterfassungspositionen konnten nicht mermittelt werden.", sqle);
        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (st != null) {
                    st.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
            try {
                if (con != null) {
                    con.close();
                }
            } catch (Throwable t) {
                log.error(t);
            }
        }

        List<TimesheetPosition> returnList = new ArrayList<>();
        List<String> timesheetIds = new ArrayList<>();

        // first pass: collect all open
        for (TimesheetPosition p : list) {
            if (p.getStopped() == null && (caseId == null || caseId.equals(p.getTimesheet().getArchiveFileKey().getId()))) {
                returnList.add(p);
                timesheetIds.add(p.getTimesheet().getId());
            }

        }

        // second pass: collect all latest for timesheets without an open position
        for (TimesheetPosition p : list) {
            if (!timesheetIds.contains(p.getTimesheet().getId()) && (caseId == null || caseId.equals(p.getTimesheet().getArchiveFileKey().getId()))) {
                returnList.add(p);
                timesheetIds.add(p.getTimesheet().getId());
            }

        }

        return returnList;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public TimesheetPosition timesheetPositionStart(String timesheetId, TimesheetPosition position) throws Exception {
        Timesheet sheet = this.timesheetFacade.find(timesheetId);
        if (sheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }
        this.checkTimesheetAccess(sheet);

        // Time can be logged for another user: honour an explicitly provided principal, otherwise
        // fall back to the authenticated caller (the desktop client always sends its own principal).
        String effectivePrincipal = (position.getPrincipal() != null && !position.getPrincipal().trim().isEmpty())
                ? position.getPrincipal()
                : context.getCallerPrincipal().getName();

        if (position.getId() == null) {

            List openForUserInTimesheet = this.timesheetPositionsFacade.findOpenByPrincipalAndTimesheet(effectivePrincipal, sheet);
            if (!openForUserInTimesheet.isEmpty()) {
                throw new Exception("In einem Zeiterfassungsprojekt kann immer nur eine offene Position für einen Nutzer existieren!");
            }

            // new position
            StringGenerator idGen = new StringGenerator();
            String id = idGen.getID().toString();
            position.setId(id);

            Date rawStart = new Date();
            Calendar cal = Calendar.getInstance();
            cal.setTime(rawStart);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            Date start = cal.getTime();

            position.setStarted(start);
            position.setStopped(null);
            position.setPrincipal(effectivePrincipal);
            position.setTimesheet(sheet);

            // newly added position cannot be part of an invoice
            position.setInvoice(null);

            this.timesheetPositionsFacade.create(position);
            return this.timesheetPositionsFacade.find(id);
        } else {
            // stop existing position
            TimesheetPosition existing = this.timesheetPositionsFacade.find(position.getId());
            if (existing == null) {
                throw new Exception(MSG_MISSING_TIMESHEETPOS);
            }

            if (existing.getStopped() == null) {
                if (existing.getStarted() == null) {
                    existing.setStarted(new Date());
                }

                Date rawStop = new Date();
                Calendar cal = Calendar.getInstance();
                cal.setTime(rawStop);
                if (cal.get(Calendar.SECOND) > 0 || cal.get(Calendar.MILLISECOND) > 0) {
                    // Add 1 minute
                    cal.add(Calendar.MINUTE, 1);
                }
                // Set seconds and milliseconds to zero
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                Date stop = cal.getTime();

                existing.setStopped(stop);
                existing.setDescription(position.getDescription());
                existing.setName(position.getName());
                existing.setTaxRate(position.getTaxRate());
                existing.setTimesheet(sheet);
                existing.setUnitPrice(position.getUnitPrice());
                existing.setTotal(existing.calculateTotal(sheet.getInterval()));
                this.timesheetPositionsFacade.edit(existing);

                if (sheet.isLimited()) {
                    float pctDone = getTimesheetPercentageDone(sheet);
                    sheet.setPercentageDone(pctDone);
                } else {
                    sheet.setPercentageDone(0f);
                }
                this.timesheetFacade.edit(sheet);
            }

            // start new one with same parameters
            TimesheetPosition newPos = new TimesheetPosition();
            StringGenerator idGen = new StringGenerator();
            String id = idGen.getID().toString();
            newPos.setPrincipal(effectivePrincipal);
            newPos.setDescription(position.getDescription());
            newPos.setName(position.getName());

            Date rawStart = new Date();
            Calendar cal = Calendar.getInstance();
            cal.setTime(rawStart);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            Date start = cal.getTime();
            newPos.setStarted(start);
            newPos.setStopped(null);
            newPos.setTaxRate(position.getTaxRate());
            newPos.setTimesheet(sheet);
            newPos.setUnitPrice(position.getUnitPrice());
            newPos.setTotal(BigDecimal.ZERO);
            newPos.setId(id);
            this.timesheetPositionsFacade.create(newPos);
            return this.timesheetPositionsFacade.find(id);

        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public TimesheetPosition timesheetPositionStop(String timesheetId, TimesheetPosition position) throws Exception {
        Timesheet sheet = this.timesheetFacade.find(timesheetId);
        if (sheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }
        this.checkTimesheetAccess(sheet);

        if (position.getId() == null) {
            throw new Exception(MSG_MISSING_TIMESHEETPOS);
        } else {
            // stop existing position
            TimesheetPosition existing = this.findPositionOfTimesheet(position.getId(), timesheetId);
            if (existing.getStarted() == null) {
                throw new Exception("Zeiterfassungsposition wurde nie gestartet, kann nicht beendet werden!");
            }

            if (existing.getStopped() != null) {
                throw new Exception("Zeiterfassungsposition ist bereits beendet!");
            }

            Date rawStop = new Date();
            Calendar cal = Calendar.getInstance();
            cal.setTime(rawStop);
            if (cal.get(Calendar.SECOND) > 0 || cal.get(Calendar.MILLISECOND) > 0) {
                // Add 1 minute
                cal.add(Calendar.MINUTE, 1);
            }
            // Set seconds and milliseconds to zero
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            Date stop = cal.getTime();
            existing.setStopped(stop);
            existing.setDescription(position.getDescription());
            existing.setName(position.getName());
            existing.setTaxRate(position.getTaxRate());
            existing.setTimesheet(sheet);
            existing.setUnitPrice(position.getUnitPrice());
            existing.setTotal(existing.calculateTotal(sheet.getInterval()));
            this.timesheetPositionsFacade.edit(existing);

            if (sheet.isLimited()) {
                float pctDone = getTimesheetPercentageDone(sheet);
                sheet.setPercentageDone(pctDone);
                this.timesheetFacade.edit(sheet);
            }

            return this.timesheetPositionsFacade.find(position.getId());

        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public TimesheetPosition timesheetPositionSave(String timesheetId, TimesheetPosition position) throws Exception {
        Timesheet sheet = this.timesheetFacade.find(timesheetId);
        if (sheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }
        this.checkTimesheetAccess(sheet);

        if (position.getId() == null) {
            throw new Exception("Zeiterfassungsposition muss erst gestartet werden!");

        } else {
            // stop existing position
            TimesheetPosition existing = this.findPositionOfTimesheet(position.getId(), timesheetId);
            if (existing == null) {
                throw new Exception(MSG_MISSING_TIMESHEETPOS);
            }

            // only updates metadata, not the actual timestamps (which is done via start and stop methods)
            existing.setDescription(position.getDescription());
            existing.setName(position.getName());
            existing.setTaxRate(position.getTaxRate());
            existing.setUnitPrice(position.getUnitPrice());
            existing.setStarted(position.getStarted());
            existing.setStopped(position.getStopped());
            // Time can be reassigned to another user: honour an explicitly provided principal.
            if (position.getPrincipal() != null && !position.getPrincipal().trim().isEmpty()) {
                existing.setPrincipal(position.getPrincipal());
            }
            existing.setTotal(existing.calculateTotal(sheet.getInterval()));
            this.timesheetPositionsFacade.edit(existing);

            if (sheet.isLimited()) {
                float pctDone = getTimesheetPercentageDone(sheet);
                sheet.setPercentageDone(pctDone);
                this.timesheetFacade.edit(sheet);
            }

            return this.timesheetPositionsFacade.find(position.getId());

        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public int hasOpenTimesheetPositions(String principal) throws Exception {
        List positions = this.getOpenTimesheetPositions(principal);
        if (positions != null) {
            return positions.size();
        } else {
            return 0;
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeTimesheetPosition(String timesheetId, TimesheetPosition position) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            TimesheetPosition removePos = this.findPositionOfTimesheet(position.getId(), timesheetId);
            this.timesheetPositionsFacade.remove(removePos);

            if (timesheet.isLimited()) {
                float pctDone = getTimesheetPercentageDone(timesheet);
                timesheet.setPercentageDone(pctDone);
                this.timesheetFacade.edit(timesheet);
            }

        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateTimesheetPositions(String timesheetId, List<TimesheetPosition> positions) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            for (TimesheetPosition p : positions) {
                TimesheetPosition updatePos = this.findPositionOfTimesheet(p.getId(), timesheetId);
                updatePos.setDescription(p.getDescription());
                updatePos.setName(p.getName());
                updatePos.setStarted(p.getStarted());
                updatePos.setStopped(p.getStopped());
                updatePos.setTaxRate(p.getTaxRate());
                updatePos.setTotal(p.getTotal());
                updatePos.setUnitPrice(p.getUnitPrice());
                updatePos.setPrincipal(p.getPrincipal());

                this.timesheetPositionsFacade.edit(updatePos);
            }

            if (timesheet.isLimited()) {
                float pctDone = getTimesheetPercentageDone(timesheet);
                timesheet.setPercentageDone(pctDone);
                this.timesheetFacade.edit(timesheet);
            }
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeAllTimesheetPositions(String timesheetId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            for (TimesheetPosition pos : this.timesheetPositionsFacade.findByTimesheet(timesheet)) {
                this.timesheetPositionsFacade.remove(pos);
            }
            if (timesheet.isLimited()) {
                timesheet.setPercentageDone(0f);
                this.timesheetFacade.edit(timesheet);
            }
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public boolean transferTimesheetPositions(List<String> positionIds, String newTimesheetId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(newTimesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        for (String positionId : positionIds) {
            TimesheetPosition updatePos = this.timesheetPositionsFacade.find(positionId);
            if (updatePos != null && updatePos.getTimesheet() != null) {
                this.checkTimesheetAccess(updatePos.getTimesheet());
            }
            if (updatePos.getInvoice() != null) {
                throw new Exception("Mindestens eine Buchung ist aktuell einer Rechnung zugeordnet. Bitte Rechnung (oder deren Position(en)) löschen.");
            }
        }

        if (allowed) {

            for (String positionId : positionIds) {
                TimesheetPosition updatePos = this.timesheetPositionsFacade.find(positionId);
                updatePos.setTimesheet(timesheet);
                this.timesheetPositionsFacade.edit(updatePos);
            }
            return true;
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public TimesheetPosition updateTimesheetPositionBilling(String timesheetId, TimesheetPosition position, String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Timesheet timesheet = this.timesheetFacade.find(timesheetId);
        if (timesheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(timesheet.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            TimesheetPosition updatePos = this.findPositionOfTimesheet(position.getId(), timesheetId);
            updatePos.setDescription(position.getDescription());
            if (invoiceId == null) {
                updatePos.setInvoice(null);
            } else {
                updatePos.setInvoice(this.invoicesFacade.find(invoiceId));
            }

            this.timesheetPositionsFacade.edit(updatePos);
            return this.timesheetPositionsFacade.find(updatePos.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<TimesheetPosition> getTimesheetPositionsForInvoice(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception(MSG_MISSING_INVOICE);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(invoice.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            return this.timesheetPositionsFacade.findByInvoice(invoice);
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public TimesheetPosition timesheetPositionAdd(String timesheetId, TimesheetPosition position) throws Exception {
        Timesheet sheet = this.timesheetFacade.find(timesheetId);
        if (sheet == null) {
            throw new Exception(MSG_MISSING_TIMESHEET);
        }
        this.checkTimesheetAccess(sheet);

        // only updates metadata, not the actual timestamps (which is done via start and stop methods)
        position.setId(new StringGenerator().getID().toString());
        position.setDescription(position.getDescription());
        position.setName(position.getName());
        position.setTaxRate(position.getTaxRate());
        position.setUnitPrice(position.getUnitPrice());
        position.setStarted(position.getStarted());
        position.setStopped(position.getStopped());
        position.setTotal(position.calculateTotal(sheet.getInterval()));
        position.setTimesheet(sheet);

        // newly added position cannot be part of an invoice
        position.setInvoice(null);

        this.timesheetPositionsFacade.create(position);

        if (sheet.isLimited()) {
            float pctDone = getTimesheetPercentageDone(sheet);
            sheet.setPercentageDone(pctDone);
            this.timesheetFacade.edit(sheet);
        }

        return this.timesheetPositionsFacade.find(position.getId());

    }

    @Override
    public ArrayList<String> getAllArchiveFileNumbersUnrestricted(boolean activeCasesOnly) throws Exception {
        JDBCUtils utils = new JDBCUtils();
        ArrayList<String> list = new ArrayList<>();
        String sql = "select fileNumber from cases ORDER BY LENGTH(fileNumber) DESC";
        if (activeCasesOnly) {
            sql = "select fileNumber from cases where archived=0 ORDER BY LENGTH(fileNumber) DESC";
        }
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement(sql); ResultSet rs = st.executeQuery()) {

            while (rs.next()) {
                String fileNumber = rs.getString(1);
                list.add(fileNumber);
            }
        } catch (SQLException sqle) {
            log.error("Error finding archive files", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public ArrayList<String> getAllArchiveFileNumbers(boolean activeCasesOnly) throws Exception {
        return this.getAllArchiveFileNumbersUnrestricted(activeCasesOnly);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public ArrayList<String> getAllReferencedFileNumbers(int minChars, boolean activeCasesOnly) throws Exception {
        JDBCUtils utils = new JDBCUtils();
        ArrayList<String> list = new ArrayList<>();
        String sql = "select distinct(reference) from case_contacts where reference is not null and length(reference) >= " + minChars;
        if (activeCasesOnly) {
            sql = "select distinct(reference) from case_contacts where reference is not null and length(reference) >= " + minChars + " and archiveFileKey in (select id from cases where archived=0)";
        }
        try (Connection con = utils.getConnection(); PreparedStatement st = con.prepareStatement(sql); ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                String fileNumber = rs.getString(1);
                list.add(fileNumber);
            }
        } catch (SQLException sqle) {
            log.error("Error finding foreign reference numbers", sqle);
            throw new EJBException("Aktensuche konnte nicht ausgeführt werden.", sqle);
        }

        return list;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public List<String> getCaseIdsSyncedForUser(String principalId) throws Exception {
        AppUserBean au = this.userFacade.find(principalId);
        if (au == null) {
            return new ArrayList<>();
        }

        List<String> resultList = new ArrayList<>();
        List<CaseSyncSettings> syncList = this.caseSyncFacade.findByUser(au);
        for (CaseSyncSettings s : syncList) {
            ArchiveFileBean afb = s.getArchiveFileKey();
            resultList.add(afb.getId());
        }
        return resultList;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileBean getCaseByExternalId(String extId) throws Exception {
        ArchiveFileBean aFile = this.archiveFileFacade.findByExternalId(extId);
        if (aFile != null) {
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        }
        return aFile;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public ArchiveFileDocumentsBean getDocumentByExternalId(String extId) throws Exception {
        ArchiveFileDocumentsBean doc = this.archiveFileDocumentsFacade.findByExternalId(extId);
        if (doc != null) {
            ArchiveFileBean aFile = doc.getArchiveFileKey();
            SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));
        }
        return doc;
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void updateDocumentExternalId(String id, String externalId) throws Exception {

        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(id);
        ArchiveFileBean aFile = db.getArchiveFileKey();
        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        db.setExternalId(externalId);
        db.bumpVersion(true);
        this.archiveFileDocumentsFacade.edit(db);

        DocumentUpdatedEvent evt = new DocumentUpdatedEvent();
        evt.setDocumentId(id);
        evt.setCaseId(aFile.getId());
        evt.setDocumentName(db.getName());
        this.updatedDocumentEvent.fireAsync(evt);

    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public CaseAccountEntry getAccountEntry(String entryId) throws Exception {
        CaseAccountEntry entry = this.accountEntries.find(entryId);
        if (entry == null) {
            return null;
        }
        if (!this.isCaseAccessible(entry.getArchiveFileKey())) {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
        return entry;
    }

    /**
     * @param aFile a case, may be null
     * @return true if the caller is allowed to access the case (or there is no case)
     */
    private boolean isCaseAccessible(ArchiveFileBean aFile) {
        String principalId = context.getCallerPrincipal().getName();
        if (aFile == null || principalId == null) {
            return true;
        }
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(principalId);
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + principalId, t);
        }
        return SecurityUtils.checkGroupsForCase(userGroups, this.archiveFileFacade.find(aFile.getId()), this.caseGroupsFacade);
    }

    /**
     * Throws if the caller is not allowed to access the case of the given timesheet.
     */
    private void checkTimesheetAccess(Timesheet sheet) throws Exception {
        if (!this.isCaseAccessible(sheet.getArchiveFileKey())) {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    /**
     * @param positionId ID of a timesheet position
     * @param timesheetId the timesheet the position must belong to
     * @return the position, or null if it does not exist
     * @throws Exception if the position belongs to another timesheet
     */
    private TimesheetPosition findPositionOfTimesheet(String positionId, String timesheetId) throws Exception {
        if (positionId == null) {
            return null;
        }
        TimesheetPosition pos = this.timesheetPositionsFacade.find(positionId);
        if (pos != null && (pos.getTimesheet() == null || !pos.getTimesheet().getId().equals(timesheetId))) {
            log.warn("timesheet position " + positionId + " does not belong to timesheet " + timesheetId);
            throw new Exception(MSG_MISSING_TIMESHEETPOS);
        }
        return pos;
    }

    /**
     * Throws if the given principal is not the caller (administrators may query other users).
     */
    private void checkOwnPrincipal(String principal) throws Exception {
        String caller = context.getCallerPrincipal().getName();
        if (principal != null && principal.equals(caller)) {
            return;
        }
        if (context.isCallerInRole("adminRole")) {
            return;
        }
        log.warn("user " + caller + " requested timesheet positions of " + principal);
        throw new Exception("Keine Berechtigung für die Zeiterfassung anderer Nutzer");
    }

    @Override
    public List<CaseAccountEntry> getAccountEntriesUnrestricted(String caseId) throws Exception {
        return getAccountEntriesImpl(caseId);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<CaseAccountEntry> getAccountEntries(String caseId) throws Exception {
        return getAccountEntriesImpl(caseId);
    }

    private List<CaseAccountEntry> getAccountEntriesImpl(String caseId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            return this.accountEntries.findByArchiveFileKey(aFile);
        } else {
            return new ArrayList<>();
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseAccountEntry addAccountEntry(String caseId, CaseAccountEntry accountEntry) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            StringGenerator idGen = new StringGenerator();
            accountEntry.setId(idGen.getID().toString());
            accountEntry.setArchiveFileKey(aFile);

            this.accountEntries.create(accountEntry);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Buchung Aktenkonto hinzugefügt (" + accountEntry.getDescription() + ")");

            return this.accountEntries.find(accountEntry.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public CaseAccountEntry updateAccountEntry(String caseId, CaseAccountEntry accountEntry) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {

            CaseAccountEntry updatedEntry = this.accountEntries.find(accountEntry.getId());
            if (updatedEntry == null) {
                throw new Exception("Eintrag im Aktenkonto kann nicht gefunden werden");
            }
            if (updatedEntry.getArchiveFileKey() == null || !updatedEntry.getArchiveFileKey().getId().equals(caseId)) {
                log.warn("user " + principalId + " tried to update account entry " + updatedEntry.getId() + " via case " + caseId);
                throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
            }
            if (accountEntry.getInvoice() != null) {
                Invoice linkedInvoice = this.invoicesFacade.find(accountEntry.getInvoice().getId());
                if (linkedInvoice == null || !this.isCaseAccessible(linkedInvoice.getArchiveFileKey())) {
                    throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
                }
            }
            updatedEntry.setContact(accountEntry.getContact());
            updatedEntry.setEntryDate(accountEntry.getEntryDate());
            updatedEntry.setDescription(accountEntry.getDescription());
            updatedEntry.setEarnings(accountEntry.getEarnings());
            updatedEntry.setEscrowIn(accountEntry.getEscrowIn());
            updatedEntry.setEscrowOut(accountEntry.getEscrowOut());
            updatedEntry.setExpendituresIn(accountEntry.getExpendituresIn());
            updatedEntry.setExpendituresOut(accountEntry.getExpendituresOut());
            updatedEntry.setInvoice(accountEntry.getInvoice());
            updatedEntry.setSpendings(accountEntry.getSpendings());

            this.accountEntries.edit(updatedEntry);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Buchung Aktenkonto geändert (" + updatedEntry.getDescription() + ")");

            return this.accountEntries.find(updatedEntry.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeAccountEntry(String entryId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        CaseAccountEntry entry = this.accountEntries.find(entryId);
        if (entry == null) {
            throw new Exception("Eintrag im Aktenkonto kann nicht gefunden werden");
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(entry.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            this.accountEntries.remove(entry);
            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Buchung Aktenkonto gelöscht (" + entry.getDescription() + ")");
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<CaseAccountEntry> getAccountEntriesForInvoice(String invoiceId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Invoice invoice = this.invoicesFacade.find(invoiceId);
        if (invoice == null) {
            throw new Exception("Der Beleg kann nicht gefunden werden!");
        }

        ArchiveFileBean aFile = invoice.getArchiveFileKey();
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            return this.accountEntries.findByInvoice(invoice);
        } else {
            return new ArrayList<>();
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void setDocumentLock(String docId, boolean locked, boolean force) throws Exception {

        if (docId == null) {
            log.warn("Client requested to lock a document with a NULL id");
            return;
        }

        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
        if (db == null) {
            log.warn("Client requested to lock document with id " + docId + ", but there is no such document");
            return;
        }

        if (db.isLocked() && !context.getCallerPrincipal().getName().equals(db.getLockedBy()) && !force) {
            throw new Exception(db.getName() + " ist bereits gesperrt durch Nutzer '" + db.getLockedBy() + "'");
        }

        ArchiveFileBean aFile = db.getArchiveFileKey();

        SecurityUtils.checkGroupsForCase(context.getCallerPrincipal().getName(), aFile, this.securityFacade, this.getAllowedGroups(aFile));

        if (locked) {

            // check if locking is enabled for this file type
            ServerSettingsBean s = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_DOCUMENTS_LOCK_FILETYPES);
            String extensionList = null;
            if (s != null) {
                extensionList = s.getSettingValue();
            }
            if (extensionList == null || "".equals(extensionList)) {
                extensionList = "doc,docx,xls,xlsx,fodp,fodt,odp,ods,odt,ppt,pptx";
            }
            extensionList = extensionList.toLowerCase();

            String[] lockExtensions = ServerStringUtils.toArray(extensionList, ",");
            boolean doLock = false;
            String docFileName = db.getName().toLowerCase();
            for (String lockExt : lockExtensions) {
                if (docFileName.endsWith("." + lockExt)) {
                    doLock = true;
                    break;
                }
            }

            if (doLock) {
                db.setLockedDate(new Date());
                db.setLockedBy(context.getCallerPrincipal().getName());
                this.archiveFileDocumentsFacade.edit(db);
            }
        } else {
            db.setLockedDate(null);
            db.setLockedBy(null);
            this.archiveFileDocumentsFacade.edit(db);
        }

    }

    @Override
    @RolesAllowed({"loginRole"})
    public boolean isDocumentLocked(String docId) throws Exception {
        ArchiveFileDocumentsBean db = this.archiveFileDocumentsFacade.find(docId);
        if (db == null) {
            log.warn("There is no document with ID " + docId + " - assuming unlocked.");
            return false;
        }
        return db.isLocked();
    }

    @Override
    @RolesAllowed({"loginRole"})
    public int unlockDocuments() throws Exception {
        List<ArchiveFileDocumentsBean> lockedDocs = this.archiveFileDocumentsFacade.findLocked();
        int numberOfLocked = 0;
        if (lockedDocs != null) {
            numberOfLocked = lockedDocs.size();
            for (ArchiveFileDocumentsBean doc : lockedDocs) {
                log.info("unlocking document " + doc.getId());
                this.setDocumentLock(doc.getId(), false, true);
            }
        }
        return numberOfLocked;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<Payment> getPayments(String caseId) {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            return this.paymentsFacade.findByArchiveFileKey(aFile);
        } else {
            return new ArrayList<>();
        }
    }

    /**
     * shortens the free text fields of a payment to the length of their database columns
     *
     * @param payment payment to be adjusted in place
     */
    private void enforcePaymentFieldLengths(Payment payment) {
        if (payment == null) {
            return;
        }

        String name = ServerStringUtils.limitLength(payment.getName(), MAXLEN_PAYMENT_NAME);
        if (name != null && !name.equals(payment.getName())) {
            log.warn("truncating name of payment " + payment.getId() + " to " + MAXLEN_PAYMENT_NAME + " characters");
            payment.setName(name);
        }

        String description = ServerStringUtils.limitLength(payment.getDescription(), MAXLEN_PAYMENT_DESCRIPTION);
        if (description != null && !description.equals(payment.getDescription())) {
            log.warn("truncating description of payment " + payment.getId() + " to " + MAXLEN_PAYMENT_DESCRIPTION + " characters");
            payment.setDescription(description);
        }

        String reason = ServerStringUtils.limitLength(payment.getReason(), MAXLEN_PAYMENT_REASON);
        if (reason != null && !reason.equals(payment.getReason())) {
            log.warn("truncating reason of payment " + payment.getId() + " to " + MAXLEN_PAYMENT_REASON + " characters");
            payment.setReason(reason);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Payment addPayment(String caseId, Payment payment) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        ArchiveFileBean aFile = this.archiveFileFacade.find(caseId);
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            StringGenerator idGen = new StringGenerator();

            // use file number as identifier, remove special characters because it may cause issues in banking
            //String paymentNumberPrefix=ServerFileUtils.sanitizeFileName(aFile.getFileNumber()) + "-" + new SimpleDateFormat("yyyyMMdd").format(new Date())+"-";
            String paymentNumberPrefix = "Z" + ServerStringUtils.sanitizeForSepaReference(aFile.getFileNumber()) + "-";
            int i = 0;
            boolean paymentNumberExists = true;
            String paymentNumber = null;
            DecimalFormat df = new DecimalFormat("000");
            while (paymentNumberExists) {
                i = i + 1;
                paymentNumber = paymentNumberPrefix + df.format(i);
                Payment existingPayment = this.paymentsFacade.findByPaymentNumber(paymentNumber);
                if (existingPayment == null) {
                    break;
                }
            }

            payment.setPaymentNumber(paymentNumber);
            payment.setId(idGen.getID().toString());
            payment.setCreationDate(new Date());
            payment.setArchiveFileKey(aFile);
            this.enforcePaymentFieldLengths(payment);
            if (!Payment.isTotalValidForStatus(payment.getStatus(), payment.getTotal())) {
                throw new Exception(Payment.MSG_ZERO_TOTAL);
            }

            // check for conflicting invoice numbers
            Payment conflictingPayment = this.paymentsFacade.findByPaymentNumber(payment.getPaymentNumber());
            if (conflictingPayment != null) {
                throw new Exception("Es gibt bereits eine Zahlung mit der Nummer '" + payment.getPaymentNumber() + "!");
            }

            this.paymentsFacade.create(payment);

            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zahlung erstellt (" + payment.getPaymentNumber() + ")");

            return this.paymentsFacade.find(payment.getId());
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public void removePayment(String paymentId) throws Exception {
        String principalId = context.getCallerPrincipal().getName();

        Payment payment = this.paymentsFacade.find(paymentId);
        if (payment == null) {
            throw new Exception(MSG_MISSING_PAYMENT);
        }

        ArchiveFileBean aFile = this.archiveFileFacade.find(payment.getArchiveFileKey().getId());
        boolean allowed = false;
        if (principalId != null) {
            List<Group> userGroups = new ArrayList<>();
            try {
                userGroups = this.securityFacade.getGroupsForUser(principalId);
            } catch (Throwable t) {
                log.error("Unable to determine groups for user " + principalId, t);
            }
            if (SecurityUtils.checkGroupsForCase(userGroups, aFile, this.caseGroupsFacade)) {
                allowed = true;
            }
        } else {
            allowed = true;
        }

        if (allowed) {
            this.paymentsFacade.remove(payment);
            this.addCaseHistory(new StringGenerator().getID().toString(), aFile, "Zahlung gelöscht (" + payment.getPaymentNumber() + ")");
        } else {
            throw new CaseAccessDeniedException(MSG_MISSINGPRIVILEGE_CASE);
        }
    }

    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public Payment copyPayment(String paymentId, String toCaseId) throws Exception {
        Payment oldPayment = this.paymentsFacade.find(paymentId);

        Payment newPayment = new Payment();
        newPayment.setArchiveFileKey(oldPayment.getArchiveFileKey());
        newPayment.setContact(oldPayment.getContact());
        newPayment.setCreationDate(new Date());
        newPayment.setCurrency(oldPayment.getCurrency());
        newPayment.setDescription(oldPayment.getDescription());
        newPayment.setId(null);
        newPayment.setName("Kopie von '" + oldPayment.getName() + "'");
        newPayment.setPaymentNumber(null);
        newPayment.setPaymentType(oldPayment.getPaymentType());
        newPayment.setReason(oldPayment.getReason());
        newPayment.setSender(oldPayment.getSender());
        newPayment.setStatus(Payment.STATUS_NEW);
        newPayment.setTargetDate(oldPayment.getTargetDate());
        newPayment.setTotal(oldPayment.getTotal());
        newPayment = this.addPayment(toCaseId, newPayment);
        if (newPayment.getTargetDate() != null) {
            if (newPayment.getTargetDate().getTime() < newPayment.getCreationDate().getTime()) {
                newPayment.setTargetDate(new Date());
            }
        }
        this.updatePayment(toCaseId, newPayment);

        return this.paymentsFacade.find(newPayment.getId());
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"readArchiveFileRole"})
    public List<ClaimLedger> getClaimLedgers(String caseId) {
        return this.claimLedgerService.getClaimLedgers(caseId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public ClaimLedger addClaimLedger(String caseId, ClaimLedger ledger) throws Exception {
        return this.claimLedgerService.addClaimLedger(caseId, ledger);
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public List<ArchiveFileAddressesBean> getArchiveFileAddressesByReference(String reference) throws Exception {
        List<Group> userGroups = new ArrayList<>();
        try {
            userGroups = this.securityFacade.getGroupsForUser(context.getCallerPrincipal().getName());
        } catch (Throwable t) {
            log.error("Unable to determine groups for user " + context.getCallerPrincipal().getName(), t);
        }

        List<ArchiveFileAddressesBean> l = this.archiveFileAddressesFacade.findByReference(reference);
        ArrayList<ArchiveFileAddressesBean> l2 = new ArrayList<>();
        for (ArchiveFileAddressesBean aab : l) {

            if (SecurityUtils.checkGroupsForCase(userGroups, aab.getArchiveFileKey(), this.caseGroupsFacade)) {
                l2.add(aab);
            }

        }

        return l2;
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public ClaimLedger updateClaimLedger(String caseId, ClaimLedger claimLedger) throws Exception {
        return this.claimLedgerService.updateClaimLedger(caseId, claimLedger);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeClaimLedger(String ledgerId) throws Exception {
        this.claimLedgerService.removeClaimLedger(ledgerId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"readArchiveFileRole"})
    public List<ClaimComponent> getClaimComponents(String ledgerId) throws Exception {
        return this.claimLedgerService.getClaimComponents(ledgerId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"readArchiveFileRole"})
    public List<ClaimLedgerEntry> getClaimLedgerEntries(String ledgerId) throws Exception {
        return this.claimLedgerService.getClaimLedgerEntries(ledgerId);
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<BaseInterest> getBaseInterestRates() throws Exception {
        List<BaseInterest> rates = this.baseInterestFacade.findAll();
        // Sort by validFrom descending (newest first)
        rates.sort((a, b) -> b.getValidFrom().compareTo(a.getValidFrom()));
        return rates;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public void updateBaseInterestRates() throws Exception {
        String xmlUrl = "https://www.j-lawyer.org/downloads/baseinterestrates.xml";

        try {
            // Download XML file
            java.net.URL url = new java.net.URL(xmlUrl);
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);

            int responseCode = connection.getResponseCode();
            if (responseCode != 200) {
                throw new Exception("Failed to download base interest rates. HTTP response code: " + responseCode);
            }

            // Parse XML
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            // Disable access to external entities to prevent XXE attacks
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            org.w3c.dom.Document doc = builder.parse(connection.getInputStream());
            doc.getDocumentElement().normalize();

            // Get all rate elements
            org.w3c.dom.NodeList rateNodes = doc.getElementsByTagName("rate");

            if (rateNodes.getLength() == 0) {
                throw new Exception("No base interest rates found in XML file");
            }

            // Delete all existing entries
            this.baseInterestFacade.removeAll();

            // Parse and insert new entries
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");

            int processedCount = 0;
            for (int i = 0; i < rateNodes.getLength(); i++) {
                org.w3c.dom.Node rateNode = rateNodes.item(i);

                if (rateNode.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                    org.w3c.dom.Element rateElement = (org.w3c.dom.Element) rateNode;

                    // Get child elements with null checks
                    org.w3c.dom.NodeList idNodes = rateElement.getElementsByTagName("id");
                    org.w3c.dom.NodeList validFromNodes = rateElement.getElementsByTagName("validFrom");
                    org.w3c.dom.NodeList valueNodes = rateElement.getElementsByTagName("value");
                    org.w3c.dom.NodeList sourceNodes = rateElement.getElementsByTagName("source");

                    if (idNodes.getLength() == 0 || validFromNodes.getLength() == 0 ||
                        valueNodes.getLength() == 0 || sourceNodes.getLength() == 0) {
                        throw new Exception("Incomplete rate entry at index " + i + " in XML file");
                    }

                    String id = idNodes.item(0).getTextContent().trim();
                    String validFromStr = validFromNodes.item(0).getTextContent().trim();
                    String rateStr = valueNodes.item(0).getTextContent().trim();
                    String source = sourceNodes.item(0).getTextContent().trim();

                    Date validFrom = dateFormat.parse(validFromStr);
                    BigDecimal rate = new BigDecimal(rateStr);

                    BaseInterest baseInterest = new BaseInterest(id, validFrom, rate);
                    baseInterest.setSource(source);

                    this.baseInterestFacade.create(baseInterest);
                    processedCount++;
                }
            }

            if (processedCount == 0) {
                throw new Exception("No valid base interest rate entries were processed from XML file");
            }

            connection.disconnect();

        } catch (java.net.MalformedURLException e) {
            throw new Exception("Invalid URL for base interest rates: " + xmlUrl, e);
        } catch (java.net.SocketTimeoutException e) {
            throw new Exception("Timeout while downloading base interest rates from " + xmlUrl, e);
        } catch (java.io.IOException e) {
            throw new Exception("Failed to download base interest rates from " + xmlUrl, e);
        } catch (javax.xml.parsers.ParserConfigurationException e) {
            throw new Exception("XML parser configuration error", e);
        } catch (org.xml.sax.SAXException e) {
            throw new Exception("Failed to parse base interest rates XML", e);
        } catch (java.text.ParseException e) {
            throw new Exception("Failed to parse date in base interest rates XML", e);
        }
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public ClaimComponent addClaimComponent(ClaimComponent component, List<InterestRule> interestRules, String ledgerId) throws Exception {
        return this.claimLedgerService.addClaimComponent(component, interestRules, ledgerId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public ClaimComponent updateClaimComponent(ClaimComponent component, List<InterestRule> interestRules) throws Exception {
        return this.claimLedgerService.updateClaimComponent(component, interestRules);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeClaimComponent(String componentId) throws Exception {
        this.claimLedgerService.removeClaimComponent(componentId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"readArchiveFileRole"})
    public List<InterestRule> getClaimComponentInterestRules(String componentId) throws Exception {
        return this.claimLedgerService.getClaimComponentInterestRules(componentId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public List<ClaimLedgerEntry> addClaimLedgerEntry(ClaimLedgerEntry entry, String ledgerId) throws Exception {
        return this.claimLedgerService.addClaimLedgerEntry(entry, ledgerId);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public ClaimLedgerEntry updateClaimLedgerEntry(ClaimLedgerEntry entry) throws Exception {
        return this.claimLedgerService.updateClaimLedgerEntry(entry);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public List<ClaimLedgerEntry> createPaymentSplit(PaymentSplitProposal proposal) throws Exception {
        return this.claimLedgerService.createPaymentSplit(proposal);
    }

    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"writeArchiveFileRole"})
    public void removeClaimLedgerEntry(String entryId) throws Exception {
        this.claimLedgerService.removeClaimLedgerEntry(entryId);
    }



    /**
     * @deprecated The ledger operations now live in {@link ClaimLedgerServiceRemote}. This
     * method delegates and is kept so existing clients keep working.
     */
    @Override
    @Deprecated
    @RolesAllowed({"readArchiveFileRole"})
    public ClaimLedgerTotals calculateClaimLedgerTotals(String ledgerId, Date forDate) throws Exception {
        return this.claimLedgerService.calculateClaimLedgerTotals(ledgerId, forDate);
    }







    /**
     * Hilfsklasse für Zeiträume
     */

}
