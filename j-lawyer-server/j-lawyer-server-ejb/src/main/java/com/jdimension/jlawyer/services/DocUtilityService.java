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

import com.jdimension.jlawyer.documents.FileTypes;
import com.jdimension.jlawyer.documents.LibreOfficeAccess;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.ServerSettingsBean;
import com.jdimension.jlawyer.persistence.ServerSettingsBeanFacadeLocal;
import com.jdimension.jlawyer.server.services.settings.ServerSettingsKeys;
import com.jdimension.jlawyer.server.utils.ServerStringUtils;
import com.jdimension.jlawyer.stirlingpdf.StirlingPdfAPI;
import java.util.ArrayList;
import javax.annotation.security.RolesAllowed;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import org.apache.log4j.Logger;

/**
 *
 * @author jens
 */
@Stateless
public class DocUtilityService implements DocUtilityServiceRemote, DocUtilityServiceLocal {

    private static final Logger log = Logger.getLogger(DocUtilityService.class.getName());

    @EJB
    private ArchiveFileServiceLocal archiveFileService;
    @EJB
    private ServerSettingsBeanFacadeLocal settingsFacade;

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    @Override
    @RolesAllowed({"writeArchiveFileRole"})
    public ArchiveFileDocumentsBean convertToPdf(String docId) throws Exception {
        ArchiveFileDocumentsBean doc = this.archiveFileService.getDocument(docId);
        String docName = doc.getName().toLowerCase();
        boolean supportedFileFormat = false;
        String currentExt = "";
        for (String ft : FileTypes.LO_OFFICEFILETYPES) {
            if (docName.endsWith(ft.toLowerCase())) {
                supportedFileFormat = true;
                currentExt = ft;
                break;
            }
        }
        if (!supportedFileFormat) {
            throw new Exception("PDF conversion: file format is not supported, input file was " + doc.getName());
        }
        
        ServerSettingsBean sb=this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_STIRLINGPDF_ENDPOINT);
        if(sb==null || ServerStringUtils.isEmpty(sb.getSettingValue())) {
            throw new Exception("Stirling PDF API endpoint not configured.");
        }

        byte[] docContent = this.archiveFileService.getDocumentContent(docId);

        StirlingPdfAPI api = new StirlingPdfAPI(sb.getSettingValue().trim(), 5000, 120000);
        byte[] pdfBytes = api.convertToPdf(doc.getName(), docContent);

        String newName = doc.getName().substring(0, doc.getName().length() - currentExt.length()) + ".pdf";
        if (newName.length() == 0) {
            newName = doc.getId() + ".pdf";
        }

        int i = 2;
        while (this.archiveFileService.doesDocumentExist(doc.getArchiveFileKey().getId(), newName)) {
            newName = "(" + i + ") " + newName;
            i = i + 1;
        }

        ArchiveFileDocumentsBean newDoc = this.archiveFileService.addDocument(doc.getArchiveFileKey().getId(), newName, pdfBytes, doc.getDictateSign(), null);

        newDoc.setSize(pdfBytes.length);

        if (doc.getFolder() != null) {
            newDoc.setFolder(doc.getFolder());
            ArrayList<String> documentIds = new ArrayList<>();
            documentIds.add(newDoc.getId());
            this.archiveFileService.moveDocumentsToFolder(documentIds, doc.getFolder().getId());
        }

        return newDoc;
    }

    @Override
    @RolesAllowed({"readArchiveFileRole"})
    public byte[] getAsPdf(String docId) throws Exception {
        ArchiveFileDocumentsBean doc = this.archiveFileService.getDocument(docId);
        String name = doc.getName().toLowerCase();
        if (name.endsWith(".pdf")) {
            return this.archiveFileService.getDocumentContent(docId);
        }
        if (FileTypes.LO_OFFICEFILETYPES.stream().noneMatch(ft -> name.endsWith(ft.toLowerCase()))) {
            throw new InvalidRequestException(doc.getName() + " kann nicht in ein PDF umgewandelt werden");
        }
        ServerSettingsBean sb = this.settingsFacade.find(ServerSettingsKeys.SERVERCONF_STIRLINGPDF_ENDPOINT);
        if (sb == null || ServerStringUtils.isEmpty(sb.getSettingValue())) {
            throw new InvalidRequestException(doc.getName() + " ist kein PDF und StirlingPDF ist nicht eingerichtet");
        }
        return new StirlingPdfAPI(sb.getSettingValue().trim(), 5000, 120000).convertToPdf(doc.getName(), this.archiveFileService.getDocumentContent(docId));
    }

}
