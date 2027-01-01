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

import com.jdimension.jlawyer.pojo.PartiesTriplet;
import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.AppRoleBean;
import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.DocumentNameTemplate;
import com.jdimension.jlawyer.persistence.DocumentTagRule;
import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.persistence.MappingTable;
import com.jdimension.jlawyer.persistence.ContactRelationType;
import com.jdimension.jlawyer.persistence.PartyTypeBean;
import com.jdimension.jlawyer.persistence.ServerSettingsBean;
import com.jdimension.jlawyer.server.services.MonitoringSnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Properties;
import javax.ejb.Local;
import org.jlawyer.data.tree.GenericNode;
import org.jlawyer.plugins.calculation.GenericCalculationTable;

/**
 *
 * @author jens
 */
@Local
public interface SystemManagementLocal {
    
    public static final int TEMPLATE_TYPE_BODY=10;
    public static final int TEMPLATE_TYPE_HEAD=20;
    
    public String getServerVersion();

    /**
     * Sends a status notification mail to the monitoring recipient configured in the
     * server settings (jlawyer.server.monitor.*). Does nothing if notifications are
     * disabled or the SMTP configuration is incomplete.
     * <p>
     * Intentionally not secured and not exposed remotely: it is called by
     * IterativeBackupTask, which runs without a security context.
     *
     * @param subject mail subject
     * @param body plain text mail body
     */
    public void statusMail(String subject, String body);

    public MonitoringSnapshot getMonitoringSnapshot();

    /**
     * Returns the server JVM's system properties. Already implemented on the remote interface;
     * exposed on the local interface for the system-report REST endpoint. Requires {@code adminRole}.
     *
     * @return the system properties
     */
    Properties getSystemProperties();

    /**
     * Returns the last {@code numberOfLines} lines of the server log. Already implemented on the
     * remote interface; exposed on the local interface for the system-report REST endpoint. Requires
     * {@code adminRole}.
     *
     * @param numberOfLines how many trailing log lines to return
     * @return the log tail
     * @throws Exception on read failure
     */
    String getServerLogs(int numberOfLines) throws Exception;

    /**
     * Sends a test e-mail via the given SMTP settings. Already implemented on the remote interface;
     * exposed on the local interface so the system-mailbox REST endpoint can offer a "test" action.
     *
     * @param smtpHost SMTP server host
     * @param smtpPort SMTP port (-1 for the protocol default)
     * @param smtpUser login user
     * @param smtpPwd login password (clear text)
     * @param smtpSsl whether to use SSL
     * @param smtpStartTls whether to use StartTLS
     * @param mailAddress the recipient to send the test message to
     * @param isMsExchange whether the server is MS Exchange (OAuth)
     * @param authToken OAuth token (only for MS Exchange; may be null)
     * @param customProps additional mail properties (may be empty)
     * @throws Exception if sending fails
     */
    void testSendMail(String smtpHost, int smtpPort, String smtpUser, String smtpPwd, boolean smtpSsl, boolean smtpStartTls, String mailAddress, boolean isMsExchange, String authToken, Properties customProps) throws Exception;

    String getServerIpV4() throws Exception;

    List<PartyTypeBean> getPartyTypes();

    /**
     * Returns all party types in sequence order without any security check.
     * Intended for server-internal callers that run without a security context
     * (e.g. MailboxScannerTask).
     *
     * @return all party types, ordered by sequence number
     */
    List<PartyTypeBean> getPartyTypesUnrestricted();

    PartyTypeBean getPartyType(String id);

    void clearCurrentBackup();

    PartyTypeBean addPartyType(PartyTypeBean partyType) throws Exception;

    PartyTypeBean updatePartyType(PartyTypeBean partyType) throws Exception;

    void removePartyType(PartyTypeBean partyType) throws Exception;

    List<ContactRelationType> getContactRelationTypes();

    List<ContactRelationType> getActiveContactRelationTypes();

    ContactRelationType addContactRelationType(ContactRelationType relationType) throws Exception;

    ContactRelationType updateContactRelationType(ContactRelationType relationType) throws Exception;

    void removeContactRelationType(ContactRelationType relationType) throws Exception;

    AppUserBean getUser(String principalId);
    AppUserBean getUserUnrestricted(String principalId);
    
    List<AppUserBean> getUsers();
    
    AppUserBean createUser(AppUserBean user, List<AppRoleBean> roles) throws Exception;

    AppUserBean updateUser(AppUserBean user, List<AppRoleBean> roles) throws Exception;

    List<AppRoleBean> getRoles(String principalId);

    List<MappingTable> getMappingTables();

    MappingTable addMappingTable(MappingTable table) throws Exception;
    
    List<String> getAllOptionGroups();
    
    AppOptionGroupBean createOptionGroup(AppOptionGroupBean dto);
    
    void removeOptionGroup(String id);
    
    AppOptionGroupBean[] getOptionGroup(String optionGroup);

    /**
     * Retrieves multiple option groups in a single call for improved performance.
     * This method reduces network roundtrips by batching multiple getOptionGroup() calls into one.
     *
     * @param optionGroups List of option group names to retrieve
     * @return Map where keys are option group names and values are arrays of AppOptionGroupBean for each group
     */
    HashMap<String, AppOptionGroupBean[]> getOptionGroups(List<String> optionGroups);

    HashMap<String, AppOptionGroupBean[]> getOptionGroupsByPrefix(String prefix);

    GenericNode getAllTemplatesTree(int templateType) throws Exception;

    String getTemplatesBaseDir(int templateType) throws Exception;

    List<String> getTemplatesByPath(int templateType, String folder) throws Exception;

    // Template and letterhead administration. Already implemented for the remote interface; exposed
    // on the local interface so that the REST endpoints can manage templates as well.
    boolean addTemplate(int templateType, GenericNode folder, String fileName, byte[] data) throws Exception;
    boolean addTemplateFromTemplate(int templateType, GenericNode folder, String fileName, String basedOnTemplateFileName) throws Exception;
    boolean addFromMasterTemplate(int templateType, String fileName, String basedOnFileName, GenericNode folder) throws Exception;
    boolean deleteTemplate(int templateType, GenericNode folder, String fileName) throws Exception;
    void renameTemplate(int templateType, GenericNode folder, String fromName, String toName) throws Exception;
    byte[] getTemplateData(int templateType, GenericNode folder, String fileName) throws Exception;
    void setTemplateData(int templateType, GenericNode folder, String fileName, byte[] content) throws Exception;
    DocumentPreview getTemplatePreview(int templateType, GenericNode folder, String fileName) throws Exception;
    boolean addTemplateFolder(int templateType, GenericNode parent, String folderName) throws Exception;
    boolean renameTemplateFolder(int templateType, GenericNode parent, String oldFolderName, String newFolderName) throws Exception;
    boolean deleteTemplateFolder(int templateType, GenericNode parent, String folderName) throws Exception;
    
    List<String> getPlaceHoldersForTemplate(int templateType, String templatePath, String templateName, String caseId) throws Exception;
    
    HashMap<String,Object> getPlaceHolderValues(HashMap<String,Object> placeHolders, ArchiveFileBean aFile, List<PartiesTriplet> selectedParties, String dictateSign, GenericCalculationTable calculationTable, HashMap<String,String> formsPlaceHolderValues, AppUserBean caseLawyer, AppUserBean caseAssistant, AppUserBean author, Invoice invoice, AppUserBean invoiceSender, GenericCalculationTable invoiceTable, GenericCalculationTable timesheetsTable, GenericCalculationTable timesheetSummaryTable, byte[] giroCode, String ingoText) throws Exception;
    HashMap<String,Object> getPlaceHolderValuesUnrestricted(HashMap<String,Object> placeHolders, ArchiveFileBean aFile, List<PartiesTriplet> selectedParties, String dictateSign, GenericCalculationTable calculationTable, HashMap<String,String> formsPlaceHolderValues, AppUserBean caseLawyer, AppUserBean caseAssistant, AppUserBean author, Invoice invoice, AppUserBean invoiceSender, GenericCalculationTable invoiceTable, GenericCalculationTable timesheetsTable, GenericCalculationTable timesheetSummaryTable, byte[] giroCode, String ingoText) throws Exception;
    
    DocumentNameTemplate getDefaultDocumentNameTemplate() throws Exception;

    List<DocumentNameTemplate> getDocumentNameTemplates() throws Exception;

    DocumentNameTemplate getDocumentNameTemplate(String templateId) throws Exception;

    DocumentNameTemplate addDocumentNameTemplate(DocumentNameTemplate template) throws Exception;

    DocumentNameTemplate updateDocumentNameTemplate(DocumentNameTemplate template) throws Exception;

    void removeDocumentNameTemplate(DocumentNameTemplate template) throws Exception;

    List<String> previewDocumentNamesForTemplate(DocumentNameTemplate template, String fileName) throws Exception;

    List<DocumentTagRule> getAllDocumentTagRules();

    /**
     * Returns a single server setting by its key, or {@code null} if it is not set. The caller must
     * have the read role defined for the key (see ServerSettingsAccessCatalog); secrets are
     * returned with an empty value.
     *
     * @param key the setting key
     * @return the setting, or {@code null}
     */
    ServerSettingsBean getSetting(String key);

    /**
     * Creates or updates a single server setting. The caller must have the write role defined for
     * the key (see ServerSettingsAccessCatalog).
     *
     * @param key the setting key
     * @param value the value to store
     * @return {@code true} on success
     */
    boolean setSetting(String key, String value);

    /**
     * Whether a non-empty value is stored for a setting - also for secrets. The caller must have
     * the read role defined for the key.
     *
     * @param key the setting key
     * @return true if a non-empty value is stored
     */
    boolean hasSetting(String key);

    /**
     * Returns a setting including the value of secrets, without any permission check. Local only,
     * for server-side callers that checked the caller's role themselves (e.g. testing a stored SMTP
     * password from a sysAdmin-only REST endpoint).
     *
     * @param key the setting key
     * @return the setting, or {@code null}
     */
    ServerSettingsBean getSettingUnrestricted(String key);

    /**
     * Creates or updates a setting without any permission check. Local only, for server-side
     * callers that checked the caller's role themselves.
     *
     * @param key the setting key
     * @param value the value to store
     * @return {@code true} on success
     */
    boolean setSettingUnrestricted(String key, String value);

    /**
     * Changes the password of the currently authenticated caller. Already implemented for the remote
     * interface; exposed on the local interface so the self-service profile REST endpoint can let a
     * logged-in (non-admin) user change their own password. Requires only {@code loginRole} and
     * operates on the caller principal — never another user.
     *
     * @param newPassword the new clear-text password (hashed before it is persisted)
     * @return {@code true} on success
     * @throws Exception if the caller cannot be resolved or persisting fails
     */
    boolean updatePassword(String newPassword) throws Exception;

    /**
     * Returns the per-user settings ({@link java.util.Properties}) of the given user. Already
     * implemented for the remote interface; exposed on the local interface so the self-service
     * profile REST endpoint can read the caller's own settings (notifications, default case groups,
     * …). Only {@link AppUserBean#getPrincipalId()} of the argument is used to look up the record. Only
     * possible for the own account, otherwise an EJBAccessException is thrown.
     *
     * @param user the user whose settings to read (only the principal id is used)
     * @return the stored settings (empty when none are set)
     */
    Properties getUserSettings(AppUserBean user);

    /**
     * Replaces the per-user settings of the given user. Already implemented for the remote interface;
     * exposed on the local interface so the self-service profile REST endpoint can persist the
     * caller's own settings. Only {@link AppUserBean#getPrincipalId()} of the argument is used to
     * locate the record. Only possible for the own account, otherwise an EJBAccessException is thrown.
     *
     * @param user the user whose settings to write (only the principal id is used)
     * @param settings the settings to store
     */
    void setUserSettings(AppUserBean user, Properties settings);

    // used by the server-side AI tools (DocumentTools)
    List<String> getTemplatesInFolder(int templateType, GenericNode folder) throws Exception;

    List<String> getPlaceHoldersForTemplate(int templateType, GenericNode folder, String templateName, java.util.Collection<String> formsPlaceHolders) throws Exception;

}
