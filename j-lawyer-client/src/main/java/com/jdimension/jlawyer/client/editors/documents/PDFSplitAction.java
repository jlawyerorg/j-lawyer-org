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
package com.jdimension.jlawyer.client.editors.documents;

import com.jdimension.jlawyer.client.editors.EditorsRegistry;
import com.jdimension.jlawyer.client.processing.ProgressIndicator;
import com.jdimension.jlawyer.client.processing.ProgressableAction;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.utils.ThreadUtils;
import com.jdimension.jlawyer.pdf.PdfSplitUtils;
import com.jdimension.jlawyer.server.utils.ServerInformation;
import com.jdimension.jlawyer.services.IntegrationServiceRemote;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import org.apache.log4j.Logger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 *
 * @author jens
 */
public class PDFSplitAction extends ProgressableAction {

    private static final Logger log = Logger.getLogger(PDFSplitAction.class.getName());
    private static final String MSG_CHECKPAGE="Ermittle leere Seiten... prüfe Seite ";

    ArrayList<PDFSplitRequest> splitRequests = null;
    private final ScannerPanel owner;
    private int max = 3;

    public PDFSplitAction(ProgressIndicator i, ScannerPanel owner, ArrayList<PDFSplitRequest> splitRequests) {
        super(i, false);

        this.owner = owner;
        i.setShowCancelButton(true);
        this.splitRequests = splitRequests;
    }

    @Override
    public int getMax() {
        return this.max;
    }

    @Override
    public int getMin() {
        return 0;
    }

    @Override
    public String getErrorMessageAndHints(String rootCause) {
        return "Splitten des PDFs fehlgeschlagen!" + System.lineSeparator() + "Ursache: " + rootCause;
    }

    @Override
    public boolean execute() throws Exception {

        IntegrationServiceRemote svc = null;
        ClientSettings settings = null;
        try {
            settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            svc = locator.lookupIntegrationServiceRemote();

        } catch (Exception ex) {
            log.error("Error connecting to server", ex);
            JOptionPane.showMessageDialog(this.owner, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            return false;
        }

        boolean doRefresh = true;

        for (PDFSplitRequest req : this.splitRequests) {
            this.max = 3;
            this.indicator.setMax(3);
            this.progress("Lade Dokument...");
            byte[] data = svc.getObservedFile(req.getFileName());
            if (this.isCancelled()) {
                break;
            }
            this.progress("Ermittle Dokumenteigenschaften...");
            // the document is only read here to find the parts, split() loads it for every part itself

            if (req.getSplitType() == PDFSplitRequest.SPLITTYPE_PAGECOUNT) {
                this.progress("Splitte Dokument...");
                int pageCount;
                try (PDDocument document = PDDocument.load(data)) {
                    pageCount = document.getNumberOfPages();
                }
                // each part only with its own pages, without references to the other pages of the document
                List<byte[]> splittedList = PdfSplitUtils.split(data, PdfSplitUtils.toPageCountRanges(req.getSplitAfterPages(), pageCount));
                this.max = this.max + splittedList.size();
                this.indicator.setMax(this.max);
                int start = 1;
                int end = req.getSplitAfterPages();
                String fileNameNoExt = req.getFileName();
                if (fileNameNoExt.toLowerCase().endsWith(".pdf")) {
                    fileNameNoExt = fileNameNoExt.substring(0, fileNameNoExt.length() - 4);
                }
                for (byte[] doc : splittedList) {
                    if (this.isCancelled()) {
                        break;
                    }
                    String splitFileName = fileNameNoExt + "_S" + start + "-S" + end + ".pdf";
                    this.progress("Speichere " + splitFileName);
                    svc.addObservedFile(splitFileName, doc, ServerInformation.getHostName());

                    start = end + 1;
                    end += req.getSplitAfterPages();
                    if (end > pageCount) {
                        end = pageCount;
                    }
                }
            } else if (req.getSplitType() == PDFSplitRequest.SPLITTYPE_BLANKPAGES) {
                this.progress("Ermittle leere Seiten...");

                ArrayList<Integer> splitPageIndices = new ArrayList<>();
                int pageCount;
                try (PDDocument document = PDDocument.load(data)) {
                    pageCount = document.getNumberOfPages();
                    PDPageTree allPages = document.getPages();
                    this.max = this.max + allPages.getCount();
                    this.indicator.setMax(this.max);
                    Integer pageNumber = 1;
                    for (PDPage page : allPages) {
                        this.progress(MSG_CHECKPAGE + pageNumber);
                        Iterable<COSName> xObjects = page.getResources().getXObjectNames();
                        Iterable<COSName> fonts = page.getResources().getFontNames();

                        if (xObjects.spliterator().getExactSizeIfKnown() == 0 && fonts.spliterator().getExactSizeIfKnown() ==0) {
                            splitPageIndices.add(pageNumber);
                        }
                        pageNumber++;
                        if (this.isCancelled()) {
                            break;
                        }
                    }
                }

                List<byte[]> splittedList = PdfSplitUtils.split(data, PdfSplitUtils.toSeparatorRanges(splitPageIndices, pageCount));
                this.max = this.max + splittedList.size();
                this.indicator.setMax(this.max + splittedList.size());
                String fileNameNoExt = req.getFileName();
                if (fileNameNoExt.toLowerCase().endsWith(".pdf")) {
                    fileNameNoExt = fileNameNoExt.substring(0, fileNameNoExt.length() - 4);
                }
                DecimalFormat df = new DecimalFormat("000");
                int counter = 1;
                if (splittedList.size() > 1) {
                    for (byte[] doc : splittedList) {
                        if (this.isCancelled()) {
                            break;
                        }
                        String splitFileName = fileNameNoExt + "-" + df.format(counter) + ".pdf";
                        this.progress("Speichere " + splitFileName);
                        svc.addObservedFile(splitFileName, doc, ServerInformation.getHostName());

                        counter++;
                    }
                } else {
                    doRefresh = false;
                }
            } else if(req.getSplitType() == PDFSplitRequest.SPLITTYPE_KEYWORD) {
                ArrayList<Integer> splitPageIndices = new ArrayList<>();
                int pageCount;
                try (PDDocument document = PDDocument.load(data)) {
                    pageCount = document.getNumberOfPages();
                    this.max = this.max + pageCount;
                    this.indicator.setMax(this.max);

                    for (int pageNumber = 0; pageNumber < pageCount; pageNumber++) {
                        this.progress(MSG_CHECKPAGE + (pageNumber+1));
                        PDFTextStripper reader = new PDFTextStripper();
                        reader.setStartPage(pageNumber+1);
                        reader.setEndPage(pageNumber+1);
                        String pageText = reader.getText(document);
                        if (pageText.toLowerCase().contains(req.getSplitKeyword().toLowerCase())) {
                            splitPageIndices.add(pageNumber);
                            if (this.isCancelled()) {
                                break;
                            }
                        }
                    }
                }
                
                List<int[]> ranges = PdfSplitUtils.toSeparatorRanges(splitPageIndices, pageCount);
                List<byte[]> splittedList = PdfSplitUtils.split(data, ranges);
                this.max = this.max + splittedList.size();
                this.indicator.setMax(this.max + splittedList.size());
                String fileNameNoExt = req.getFileName();
                if (fileNameNoExt.toLowerCase().endsWith(".pdf")) {
                    fileNameNoExt = fileNameNoExt.substring(0, fileNameNoExt.length() - 4);
                }
                DecimalFormat df = new DecimalFormat("000");
                int counter = 1;
                if (splittedList.size() > 1) {
                    for (int i = 0; i < splittedList.size(); i++) {
                        if (this.isCancelled()) {
                            break;
                        }
                        
                        // find the split document with just the blank page, and skip it
                        if (ranges.get(i)[1] - ranges.get(i)[0] == 1) {
                            try (PDDocument doc = PDDocument.load(splittedList.get(i))) {
                                PDFTextStripper reader = new PDFTextStripper();
                                reader.setStartPage(1);
                                reader.setEndPage(1);
                                String pageText = reader.getText(doc);

                                if (pageText.toLowerCase().contains(req.getSplitKeyword().toLowerCase())) {
                                    continue;
                                }
                            }

                        }
                        
                        String splitFileName = fileNameNoExt + "-" + df.format(counter) + ".pdf";
                        this.progress("Speichere " + splitFileName);
                        svc.addObservedFile(splitFileName, splittedList.get(i), ServerInformation.getHostName());

                        counter++;
                    }
                } else {
                    doRefresh = false;
                }
            } else {
                this.progress("Ermittle leere Seiten...");

                ArrayList<Integer> splitPageIndices = new ArrayList<>();
                int pageCount;
                try (PDDocument document = PDDocument.load(data)) {
                    pageCount = document.getNumberOfPages();
                    this.max = this.max + pageCount;
                    this.indicator.setMax(this.max);

                    PDFRenderer renderedDoc = new PDFRenderer(document);
                    for (int pageNumber = 0; pageNumber < pageCount; pageNumber++) {
                        this.progress(MSG_CHECKPAGE + (pageNumber+1));
                        if (isBlank(renderedDoc.renderImage(pageNumber))) {
                            splitPageIndices.add(pageNumber);
                            if (this.isCancelled()) {
                                break;
                            }
                        }
                    }
                }
                
                List<int[]> ranges = PdfSplitUtils.toSeparatorRanges(splitPageIndices, pageCount);
                List<byte[]> splittedList = PdfSplitUtils.split(data, ranges);
                this.max = this.max + splittedList.size();
                this.indicator.setMax(this.max + splittedList.size());
                String fileNameNoExt = req.getFileName();
                if (fileNameNoExt.toLowerCase().endsWith(".pdf")) {
                    fileNameNoExt = fileNameNoExt.substring(0, fileNameNoExt.length() - 4);
                }
                DecimalFormat df = new DecimalFormat("000");
                int counter = 1;
                if (splittedList.size() > 1) {
                    for (int i = 0; i < splittedList.size(); i++) {
                        if (this.isCancelled()) {
                            break;
                        }
                        
                        // find the split document with just the blank page, and skip it
                        if (ranges.get(i)[1] - ranges.get(i)[0] == 1) {
                            try (PDDocument doc = PDDocument.load(splittedList.get(i))) {
                                PDFRenderer renderedDoc = new PDFRenderer(doc);

                                if (isBlank(renderedDoc.renderImage(0))) {
                                    continue;
                                }
                            }

                        }
                        
                        String splitFileName = fileNameNoExt + "-" + df.format(counter) + ".pdf";
                        this.progress("Speichere " + splitFileName);
                        svc.addObservedFile(splitFileName, splittedList.get(i), ServerInformation.getHostName());

                        counter++;
                    }
                } else {
                    doRefresh = false;
                }
            }

        }

        if (doRefresh) {
            SwingUtilities.invokeLater(
                    new Thread(() -> {
                        owner.refreshList();
                    }));
        }

        EditorsRegistry.getInstance().clearStatus(true);
        ThreadUtils.setDefaultCursor(this.owner);

        return true;

    }
    
    private boolean isBlank(BufferedImage pageImage) throws IOException {
        BufferedImage bufferedImage = pageImage;
        
        int height = bufferedImage.getHeight();
        int width = bufferedImage.getWidth();
        Double areaFactor = (width * height) * 0.01;

        long nonWhiteCount = 0;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                Color c = new Color(bufferedImage.getRGB(x, y));
                if (c.getRed() == c.getGreen() && c.getRed() == c.getBlue() && c.getRed() < 248) {
                    nonWhiteCount++;
                }
                if(nonWhiteCount > areaFactor) {
                    return false;
                }
            }
        }
        return true;
    }

}
