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
package com.jdimension.jlawyer.client.editors.files;

import com.jdimension.jlawyer.client.editors.documents.CachingDocumentLoader;
import com.jdimension.jlawyer.client.processing.ProgressIndicator;
import com.jdimension.jlawyer.client.processing.ProgressableAction;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.pdf.PdfSplitUtils;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.services.ArchiveFileServiceRemote;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.ui.folders.CaseFolderPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.apache.log4j.Logger;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Splits PDF documents of a case after the given page numbers in the background and saves every part as a new
 * document of the case, showing the progress in a {@link ProgressIndicator}.
 */
public class SplitDocumentsAction extends ProgressableAction {

    private static final Logger log = Logger.getLogger(SplitDocumentsAction.class.getName());

    private final ArchiveFileBean caseDto;
    private final CaseFolderPanel caseFolderPanel;
    private final List<ArchiveFileDocumentsBean> docs;
    private final List<Integer> splitPages;

    /**
     * @param i the progress indicator
     * @param caseDto the case the documents belong to
     * @param caseFolderPanel the document view of the case, the parts are added to it
     * @param docs the PDF documents to split
     * @param splitPages the page numbers after which to split, 1 to pageCount - 1
     */
    public SplitDocumentsAction(ProgressIndicator i, ArchiveFileBean caseDto, CaseFolderPanel caseFolderPanel, List<ArchiveFileDocumentsBean> docs, List<Integer> splitPages) {
        super(i, false);
        this.caseDto = caseDto;
        this.caseFolderPanel = caseFolderPanel;
        this.docs = docs;
        this.splitPages = splitPages;
    }

    @Override
    public int getMax() {
        // loading the documents, the real maximum is set once the number of parts is known
        return this.docs.size();
    }

    @Override
    public int getMin() {
        return 0;
    }

    @Override
    public String getErrorMessageAndHints(String rootCause) {
        return "Fehler beim Splitten des Dokuments: " + rootCause;
    }

    @Override
    public boolean execute() throws Exception {
        try {
            // check all documents first, so that nothing is created if a page number does not fit one of them
            List<byte[]> contents = new ArrayList<>();
            List<List<int[]>> partRanges = new ArrayList<>();
            int partCount = 0;
            for (ArchiveFileDocumentsBean doc : this.docs) {
                if (this.isCancelled()) {
                    return false;
                }
                this.progress("Lade " + doc.getName() + "...");
                byte[] content = CachingDocumentLoader.getInstance().getDocument(doc.getId());
                int pageCount;
                try (PDDocument document = PDDocument.load(content)) {
                    pageCount = document.getNumberOfPages();
                }
                for (int page : this.splitPages) {
                    if (page <= 0 || page >= pageCount) {
                        showMessage("Ungültige Seitenzahl: " + page + ". Das Dokument " + doc.getName() + " hat " + pageCount + " Seiten.", "Fehler", JOptionPane.ERROR_MESSAGE);
                        return false;
                    }
                }
                // doppelte Seitenzahlen ergeben keinen leeren Teil
                List<int[]> ranges = PdfSplitUtils.toPartRanges(this.splitPages, pageCount);
                contents.add(content);
                partRanges.add(ranges);
                partCount += ranges.size();
            }

            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            ArchiveFileServiceRemote remote = locator.lookupArchiveFileServiceRemote();

            // creating and saving every part
            int max = this.docs.size() + partCount * 2;
            boolean maxSet = false;
            for (int d = 0; d < this.docs.size(); d++) {
                ArchiveFileDocumentsBean doc = this.docs.get(d);
                List<int[]> ranges = partRanges.get(d);
                String baseName = doc.getName();
                if (baseName.toLowerCase().endsWith(".pdf")) {
                    baseName = baseName.substring(0, baseName.length() - 4);
                }

                for (int i = 0; i < ranges.size(); i++) {
                    if (this.isCancelled()) {
                        return false;
                    }
                    String status = "Erstelle Teil " + (i + 1) + " von " + ranges.size() + ": " + doc.getName() + "...";
                    if (maxSet) {
                        this.progress(status);
                    } else {
                        this.progress(status, max);
                        maxSet = true;
                    }
                    // jeder Teil nur mit seinen eigenen Seiten, ohne Verweise auf Seiten außerhalb des Teils
                    byte[] partContent = PdfSplitUtils.splitPart(contents.get(d), ranges.get(i));

                    String newName = baseName + "_Teil" + (i + 1) + ".pdf";
                    if (remote.doesDocumentExist(this.caseDto.getId(), newName)) {
                        if (!confirmReplace(newName)) {
                            this.progress("Überspringe " + newName + "...");
                            continue;
                        }

                        ArchiveFileDocumentsBean existingDoc = this.caseFolderPanel.getDocuments().stream()
                                .filter(iterDoc -> newName.equals(iterDoc.getName()))
                                .findAny()
                                .orElse(null);
                        if (existingDoc != null) {
                            remote.removeDocument(existingDoc.getId());
                            remote.removeDocumentFromBin(existingDoc.getId());
                            SwingUtilities.invokeLater(() -> this.caseFolderPanel.removeDocument(existingDoc));
                        }
                    }

                    this.progress("Speichere " + newName + "...");
                    ArchiveFileDocumentsBean newDocument = remote.addDocument(this.caseDto.getId(), newName, partContent, doc.getDictateSign(), null);
                    newDocument.setSize(partContent.length);
                    if (doc.getFolder() != null) {
                        newDocument.setFolder(doc.getFolder());
                        ArrayList<String> documentIds = new ArrayList<>();
                        documentIds.add(newDocument.getId());
                        remote.moveDocumentsToFolder(documentIds, doc.getFolder().getId());
                    }
                    SwingUtilities.invokeLater(() -> this.caseFolderPanel.addDocument(newDocument, null));
                }
            }
        } catch (Exception ex) {
            log.error("Error splitting PDF", ex);
            throw new Exception(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(), ex);
        }
        return true;
    }

    private void showMessage(String message, String title, int messageType) throws Exception {
        SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(this.indicator, message, title, messageType));
    }

    private boolean confirmReplace(String fileName) throws Exception {
        AtomicInteger response = new AtomicInteger(JOptionPane.NO_OPTION);
        SwingUtilities.invokeAndWait(() -> response.set(JOptionPane.showOptionDialog(
                this.indicator,
                "Eine Datei mit dem Namen '" + fileName + "' existiert bereits, soll diese ersetzt werden?",
                "Datei ersetzen?",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE,
                null,
                new String[]{"Ja", "Nein"},
                "Nein")));
        return response.get() == JOptionPane.YES_OPTION;
    }
}
