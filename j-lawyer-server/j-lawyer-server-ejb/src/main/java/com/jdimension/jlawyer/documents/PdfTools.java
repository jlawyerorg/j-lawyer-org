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
package com.jdimension.jlawyer.documents;

import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.pdfcleanup.PdfCleaner;
import com.itextpdf.pdfcleanup.autosweep.CompositeCleanupStrategy;
import com.itextpdf.pdfcleanup.autosweep.RegexBasedCleanupStrategy;
import com.jdimension.jlawyer.pdf.PdfSplitUtils;
import com.jdimension.jlawyer.pdf.PdfStampConfig;
import com.jdimension.jlawyer.pdf.PdfStamper;
import com.jdimension.jlawyer.services.InvalidRequestException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.apache.log4j.Logger;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdfwriter.ContentStreamWriter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.CCITTFactory;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * The PDF tools of the desktop client for use on the server. Works on document contents only,
 * without access to cases. Invalid input is reported as {@link InvalidRequestException} with a
 * message for the user.
 */
public final class PdfTools {

    private static final Logger log = Logger.getLogger(PdfTools.class.getName());
    private static final int TOC_LINES = 45;
    private static final int MAX_TERM_COUNT = 500;

    /** Colors of the images in a reduced PDF. */
    public enum ColorMode {
        COLOR, GRAY, BLACKWHITE
    }

    /** A document to merge, with the title for table of contents and bookmark. */
    public static final class Source {

        private final String title;
        private final byte[] pdf;

        public Source(String title, byte[] pdf) {
            this.title = title;
            this.pdf = pdf;
        }
    }

    /** A merged PDF and the documents left out. */
    public static final class Merged {

        private final byte[] pdf;
        private final Map<String, String> skipped;

        private Merged(byte[] pdf, Map<String, String> skipped) {
            this.pdf = pdf;
            this.skipped = skipped;
        }

        public byte[] getPdf() { return pdf; }

        /** Titles of the documents that could not be read, with the reason. */
        public Map<String, String> getSkipped() { return skipped; }
    }

    /** A redacted PDF and what the user has to know about its completeness. */
    public static final class Redaction {

        private final byte[] pdf;
        private final int hits;
        private final List<String> notFound;
        private final List<String> remaining;
        private final List<Integer> pagesWithoutText;

        private Redaction(byte[] pdf, int hits, List<String> notFound, List<String> remaining, List<Integer> pagesWithoutText) {
            this.pdf = pdf;
            this.hits = hits;
            this.notFound = notFound;
            this.remaining = remaining;
            this.pagesWithoutText = pagesWithoutText;
        }

        public byte[] getPdf() { return pdf; }

        /** Number of places found. */
        public int getHits() { return hits; }

        /** Terms that do not occur in the text of the document. */
        public List<String> getNotFound() { return notFound; }

        /** Terms that can still be read after the redaction. */
        public List<String> getRemaining() { return remaining; }

        /** Numbers of the pages without text (scans), which could not be searched. */
        public List<Integer> getPagesWithoutText() { return pagesWithoutText; }
    }

    private PdfTools() {
    }

    public static int getPageCount(byte[] pdf) throws Exception {
        try (PDDocument doc = load(pdf)) {
            return doc.getNumberOfPages();
        }
    }

    /**
     * Renders pages as JPEG images.
     *
     * @param pdf the document
     * @param from index of the first page, zero-based
     * @param count maximum number of pages
     * @param width width of the images in pixels
     * @return the images, fewer than count at the end of the document
     * @throws Exception if the document can not be read
     */
    public static List<byte[]> renderPages(byte[] pdf, int from, int count, int width) throws Exception {
        try (PDDocument doc = load(pdf)) {
            doc.setResourceCache(null);
            PDFRenderer renderer = new PDFRenderer(doc);
            List<byte[]> images = new ArrayList<>();
            for (int i = Math.max(0, from); i < Math.min(doc.getNumberOfPages(), from + count); i++) {
                PDPage page = doc.getPage(i);
                PDRectangle box = page.getCropBox();
                float pageWidth = page.getRotation() % 180 == 0 ? box.getWidth() : box.getHeight();
                float pageHeight = page.getRotation() % 180 == 0 ? box.getHeight() : box.getWidth();
                // very long pages: limit the height as well
                float scale = Math.min(width / Math.max(1f, pageWidth), width * 4f / Math.max(1f, pageHeight));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(renderer.renderImage(i, scale, ImageType.RGB), "jpg", out);
                images.add(out.toByteArray());
            }
            return images;
        }
    }

    /**
     * Creates a document with the given pages in the given order. Nothing of the other pages stays
     * in the result.
     *
     * @param pdf the document
     * @param pages zero-based page indices, each at most once
     * @return the new document
     * @throws Exception if an index is invalid or the document can not be read
     */
    public static byte[] arrange(byte[] pdf, List<Integer> pages) throws Exception {
        try (PDDocument doc = load(pdf)) {
            int count = doc.getNumberOfPages();
            if (pages == null || pages.isEmpty() || new HashSet<>(pages).size() != pages.size()
                    || pages.stream().anyMatch(p -> p == null || p < 0 || p >= count)) {
                throw new InvalidRequestException("Ungültige Seitenauswahl, das Dokument hat " + count + " Seiten");
            }
            List<PDPage> all = new ArrayList<>();
            for (PDPage page : doc.getPages()) {
                // keep what the page inherits from its place in the page tree
                page.setResources(page.getResources());
                page.setMediaBox(page.getMediaBox());
                page.setCropBox(page.getCropBox());
                page.setRotation(page.getRotation());
                all.add(page);
            }
            List<PDPage> ordered = pages.stream().map(all::get).collect(Collectors.toCollection(ArrayList::new));
            for (int i = 0; i < count; i++) {
                if (!pages.contains(i)) {
                    ordered.add(all.get(i));
                }
            }
            all.forEach(page -> doc.getPages().remove(page));
            ordered.forEach(doc::addPage);
            try (PDDocument result = PdfSplitUtils.extractPages(doc, 0, pages.size())) {
                return save(result);
            }
        }
    }

    /**
     * Splits a document.
     *
     * @param pdf the document
     * @param splitAfter numbers of the pages after which to split, 1 to page count - 1
     * @return the parts
     * @throws Exception if a page number is invalid or the document can not be read
     */
    public static List<byte[]> split(byte[] pdf, List<Integer> splitAfter) throws Exception {
        int count = getPageCount(pdf);
        if (splitAfter == null || splitAfter.isEmpty() || splitAfter.stream().anyMatch(p -> p == null || p < 1 || p >= count)) {
            throw new InvalidRequestException("Ungültige Seitenzahl, das Dokument hat " + count + " Seiten");
        }
        return PdfSplitUtils.split(pdf, PdfSplitUtils.toPartRanges(splitAfter, count));
    }

    /**
     * Merges documents in the given order, with a bookmark for each of them. Documents that can not
     * be read, e.g. because of a password, are left out and reported.
     *
     * @param title title of the result and heading of cover page and table of contents
     * @param details lines for the cover page
     * @param sources the documents
     * @param toc true to put a cover page and a table of contents in front
     * @param pageNumbers true to print "page / count" on all pages
     * @return the merged document
     * @throws Exception if none of the documents can be read
     */
    public static Merged merge(String title, List<String> details, List<Source> sources, boolean toc, boolean pageNumbers) throws Exception {
        List<PDDocument> opened = new ArrayList<>();
        List<Source> usable = new ArrayList<>();
        Map<String, String> skipped = new LinkedHashMap<>();
        try (PDDocument result = new PDDocument()) {
            for (Source source : sources) {
                try {
                    // has to stay open until the result is saved
                    opened.add(load(source.pdf));
                    usable.add(source);
                } catch (InvalidRequestException ex) {
                    skipped.put(source.title, ex.getMessage());
                }
            }
            if (usable.isEmpty()) {
                throw new InvalidRequestException("Keines der Dokumente kann gelesen werden");
            }
            int tocPages = toc ? (usable.size() + TOC_LINES - 1) / TOC_LINES : 0;
            if (toc) {
                result.addPage(new PDPage(PDRectangle.A4));
                writeCover(result, title, details);
            }
            for (int i = 0; i < tocPages; i++) {
                result.addPage(new PDPage(PDRectangle.A4));
            }
            List<Integer> starts = new ArrayList<>();
            for (int i = 0; i < usable.size(); i++) {
                starts.add(result.getNumberOfPages());
                append(result, opened.get(i), usable.get(i).title);
            }

            PDDocumentInformation info = new PDDocumentInformation();
            info.setTitle(title);
            result.setDocumentInformation(info);
            PDDocumentOutline outline = new PDDocumentOutline();
            for (int i = 0; i < usable.size(); i++) {
                PDPageFitDestination destination = new PDPageFitDestination();
                destination.setPage(result.getPage(starts.get(i)));
                PDOutlineItem item = new PDOutlineItem();
                item.setTitle(usable.get(i).title);
                item.setDestination(destination);
                outline.addLast(item);
            }
            result.getDocumentCatalog().setDocumentOutline(outline);

            for (int i = 0; i < tocPages; i++) {
                writeTocPage(result, i, title, usable, starts);
            }
            if (pageNumbers) {
                writePageNumbers(result);
            }
            return new Merged(save(result), skipped);
        } finally {
            for (PDDocument doc : opened) {
                doc.close();
            }
        }
    }

    private static void append(PDDocument result, PDDocument doc, String name) throws IOException {
        int before = result.getNumberOfPages();
        try {
            new PDFMergerUtility().appendDocument(result, doc);
        } catch (StackOverflowError | IOException ex) {
            // as in the desktop client: circular references, take over the plain pages
            log.warn("Merging " + name + " page by page", ex);
            for (int i = result.getNumberOfPages() - 1; i >= before; i--) {
                result.removePage(i);
            }
            for (PDPage page : doc.getPages()) {
                result.importPage(page);
            }
        }
        if (result.getNumberOfPages() != before + doc.getNumberOfPages()) {
            throw new IOException(name + " konnte nicht vollständig übernommen werden");
        }
    }

    private static void writeCover(PDDocument doc, String title, List<String> details) throws IOException {
        try (PDPageContentStream out = new PDPageContentStream(doc, doc.getPage(0))) {
            writeLine(out, PDType1Font.HELVETICA_BOLD, 16, 50, 750, fit(printable(title), PDType1Font.HELVETICA_BOLD, 16, 495));
            float y = 710;
            for (String line : details) {
                writeLine(out, PDType1Font.HELVETICA, 12, 50, y, fit(printable(line), PDType1Font.HELVETICA, 12, 495));
                y -= 18;
            }
        }
    }

    /** The file type in a small box, in place of the icons of the desktop client. */
    private static void writeType(PDPageContentStream out, String name, float y) throws IOException {
        int dot = name.lastIndexOf('.');
        String type = dot < 0 ? "" : printable(name.substring(dot + 1).toUpperCase());
        if (type.isEmpty() || type.length() > 4) {
            return;
        }
        out.setStrokingColor(Color.GRAY);
        out.addRect(50, y - 2, 26, 11);
        out.stroke();
        writeLine(out, PDType1Font.HELVETICA, 7, 63 - width(type, PDType1Font.HELVETICA, 7) / 2, y + 1, type);
    }

    private static void writeTocPage(PDDocument doc, int tocPage, String title, List<Source> sources, List<Integer> starts) throws IOException {
        try (PDPageContentStream out = new PDPageContentStream(doc, doc.getPage(tocPage + 1))) {
            writeLine(out, PDType1Font.HELVETICA_BOLD, 14, 50, 780, fit(printable(title), PDType1Font.HELVETICA_BOLD, 14, 495));
            for (int i = tocPage * TOC_LINES; i < Math.min(sources.size(), (tocPage + 1) * TOC_LINES); i++) {
                float y = 750 - (i - tocPage * TOC_LINES) * 15f;
                String number = String.valueOf(starts.get(i) + 1);
                writeType(out, sources.get(i).title, y);
                writeLine(out, PDType1Font.HELVETICA, 11, 84, y, fit(printable(sources.get(i).title), PDType1Font.HELVETICA, 11, 406));
                writeLine(out, PDType1Font.HELVETICA, 11, 545 - width(number, PDType1Font.HELVETICA, 11), y, number);
            }
        }
    }

    private static void writePageNumbers(PDDocument doc) throws IOException {
        int count = doc.getNumberOfPages();
        for (int i = 0; i < count; i++) {
            PDPage page = doc.getPage(i);
            String text = (i + 1) + " / " + count;
            PDRectangle box = page.getCropBox();
            try (PDPageContentStream out = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                writeLine(out, PDType1Font.HELVETICA, 10, box.getLowerLeftX() + (box.getWidth() - width(text, PDType1Font.HELVETICA, 10)) / 2, box.getLowerLeftY() + 20, text);
            }
        }
    }

    private static void writeLine(PDPageContentStream out, PDType1Font font, float size, float x, float y, String text) throws IOException {
        out.beginText();
        out.setFont(font, size);
        out.newLineAtOffset(x, y);
        out.showText(text);
        out.endText();
    }

    private static float width(String text, PDType1Font font, float size) throws IOException {
        return font.getStringWidth(text) / 1000 * size;
    }

    private static String fit(String text, PDType1Font font, float size, float max) throws IOException {
        String result = text;
        while (width(result, font, size) > max) {
            result = result.substring(0, result.length() - 4) + "...";
        }
        return result;
    }

    /** Replaces characters the standard fonts do not have. */
    private static String printable(String text) {
        StringBuilder result = new StringBuilder();
        for (char c : text.toCharArray()) {
            result.append((c >= 32 && c <= 126) || (c >= 161 && c <= 255 && c != 173) ? c : c == 160 ? ' ' : '?');
        }
        return result.toString();
    }

    /**
     * Prints a stamp on all pages.
     *
     * @param pdf the document
     * @param stamp the stamp
     * @return the stamped document
     * @throws Exception if the text is invalid or the document can not be read
     */
    public static byte[] stamp(byte[] pdf, PdfStampConfig stamp) throws Exception {
        String error = PdfStampConfig.validateText(stamp.getText());
        if (error != null) {
            throw new InvalidRequestException(error);
        }
        try (PDDocument doc = load(pdf)) {
            PdfStamper.stamp(doc, stamp);
            return save(doc);
        } catch (IllegalArgumentException ex) {
            log.warn("Can not stamp PDF", ex);
            throw new InvalidRequestException("Der Stempeltext enthält Zeichen, die nicht gedruckt werden können");
        }
    }

    /**
     * Removes all occurrences of the terms from the document, regardless of upper and lower case
     * and also across line breaks, and covers them in black. Form fields become plain content.
     * Comments, bookmarks, attachments, metadata and alternative texts are always removed, because
     * they could contain the terms as well.
     *
     * @param pdf the document
     * @param terms the terms, at least two characters each
     * @return the result, without a document if no term was found
     * @throws Exception if there are no usable terms or the document can not be read
     */
    public static Redaction redact(byte[] pdf, List<String> terms) throws Exception {
        List<String> words = (terms == null ? Stream.<String>empty() : terms.stream())
                .filter(t -> t != null && t.trim().length() > 1).map(String::trim).distinct().collect(Collectors.toList());
        if (words.isEmpty() || words.size() > MAX_TERM_COUNT) {
            throw new InvalidRequestException("Bitte 1 bis " + MAX_TERM_COUNT + " Begriffe mit mindestens zwei Zeichen angeben");
        }

        byte[] plain = removeHiddenContent(pdf);
        List<String> before = pageTexts(plain);
        List<Integer> withoutText = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            if (before.get(i).trim().isEmpty()) {
                withoutText.add(i + 1);
            }
        }
        int hits = 0;
        List<String> notFound = new ArrayList<>();
        CompositeCleanupStrategy strategy = new CompositeCleanupStrategy();
        for (String word : words) {
            int found = count(before, word);
            hits += found;
            if (found == 0) {
                notFound.add(word);
            }
            strategy.add(new RegexBasedCleanupStrategy(pattern(word)).setRedactionColor(ColorConstants.BLACK));
        }
        if (hits == 0) {
            return new Redaction(null, 0, notFound, Collections.emptyList(), withoutText);
        }

        ByteArrayOutputStream cleaned = new ByteArrayOutputStream();
        try (PdfDocument doc = new PdfDocument(new PdfReader(new ByteArrayInputStream(plain)), new PdfWriter(cleaned))) {
            PdfCleaner.autoSweepCleanUp(doc, strategy);
        }
        // written once more, so that no replaced object is left in the file
        byte[] result;
        try (PDDocument doc = load(cleaned.toByteArray())) {
            doc.setDocumentInformation(new PDDocumentInformation());
            doc.getDocumentCatalog().getCOSObject().removeItem(COSName.METADATA);
            result = save(doc);
        }
        List<String> after = pageTexts(result);
        List<String> remaining = words.stream().filter(w -> count(after, w) > 0).collect(Collectors.toList());
        return new Redaction(result, hits, notFound, remaining, withoutText);
    }

    private static Pattern pattern(String term) {
        return Pattern.compile(Stream.of(term.split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s+")),
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static int count(List<String> texts, String term) {
        Pattern pattern = pattern(term);
        return texts.stream().mapToInt(t -> (int) pattern.matcher(t).results().count()).sum();
    }

    private static List<String> pageTexts(byte[] pdf) throws Exception {
        try (PDDocument doc = load(pdf)) {
            List<String> texts = new ArrayList<>();
            PDFTextStripper stripper = new PDFTextStripper();
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                texts.add(stripper.getText(doc));
            }
            return texts;
        }
    }

    /** Leaves nothing but the visible page content. */
    private static byte[] removeHiddenContent(byte[] pdf) throws Exception {
        try (PDDocument doc = load(pdf)) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form != null) {
                form.flatten();
            }
            doc.setDocumentInformation(new PDDocumentInformation());
            COSDictionary catalog = doc.getDocumentCatalog().getCOSObject();
            Set<String> keep = Set.of("Type", "Pages", "Version", "OCProperties", "PageLabels", "Lang");
            for (COSName key : new ArrayList<>(catalog.keySet())) {
                if (!keep.contains(key.getName())) {
                    catalog.removeItem(key);
                }
            }
            Set<COSBase> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            for (PDPage page : doc.getPages()) {
                for (String key : List.of("Annots", "Metadata", "PieceInfo", "Thumb", "AA", "B", "AF")) {
                    page.getCOSObject().removeItem(COSName.getPDFName(key));
                }
                PDStream content = new PDStream(doc);
                removeAlternativeTexts(new PDFStreamParser(page), content);
                page.setContents(content);
                cleanResources(page.getResources(), visited);
            }
            return save(doc);
        }
    }

    private static void cleanResources(PDResources resources, Set<COSBase> visited) throws IOException {
        if (resources == null || !visited.add(resources.getCOSObject())) {
            return;
        }
        COSBase properties = resources.getCOSObject().getDictionaryObject(COSName.PROPERTIES);
        if (properties instanceof COSDictionary) {
            for (COSName name : ((COSDictionary) properties).keySet()) {
                COSBase value = ((COSDictionary) properties).getDictionaryObject(name);
                if (value instanceof COSDictionary) {
                    for (String key : List.of("ActualText", "Alt", "E", "Metadata")) {
                        ((COSDictionary) value).removeItem(COSName.getPDFName(key));
                    }
                }
            }
        }
        for (COSName name : resources.getXObjectNames()) {
            PDXObject object = resources.getXObject(name);
            if (object == null || !visited.add(object.getCOSObject())) {
                continue;
            }
            object.getCOSObject().removeItem(COSName.METADATA);
            object.getCOSObject().removeItem(COSName.getPDFName("PieceInfo"));
            if (object instanceof PDFormXObject) {
                PDFormXObject form = (PDFormXObject) object;
                removeAlternativeTexts(new PDFStreamParser(form), form.getContentStream());
                cleanResources(form.getResources(), visited);
            }
        }
    }

    /** Marked content can carry the text it replaces or describes ("ActualText"). */
    private static void removeAlternativeTexts(PDFStreamParser parser, PDStream target) throws IOException {
        parser.parse();
        List<Object> tokens = new ArrayList<>();
        for (Object token : parser.getTokens()) {
            int last = tokens.size() - 1;
            if (token instanceof Operator && last >= 0 && tokens.get(last) instanceof COSDictionary) {
                String name = ((Operator) token).getName();
                if ("BDC".equals(name) || "DP".equals(name)) {
                    tokens.set(last, new COSDictionary());
                }
            }
            tokens.add(token);
        }
        try (OutputStream out = target.createOutputStream(COSName.FLATE_DECODE)) {
            new ContentStreamWriter(out).writeTokens(tokens);
        }
    }

    /**
     * Recompresses the images of a document. Images with transparency and images that would not
     * get smaller stay as they are.
     *
     * @param pdf the document
     * @param quality JPEG quality, 0.05 to 1
     * @param scale factor for the image size, 0.1 to 1
     * @param mode colors of the images
     * @return the new document, which can be larger than the original if there is nothing to reduce
     * @throws Exception if a parameter is invalid or the document can not be read
     */
    public static byte[] shrink(byte[] pdf, float quality, float scale, ColorMode mode) throws Exception {
        if (!(quality >= 0.05f && quality <= 1f && scale >= 0.1f && scale <= 1f)) {
            throw new InvalidRequestException("Ungültige Qualität oder Auflösung");
        }
        try (PDDocument doc = load(pdf)) {
            doc.setResourceCache(null);
            Map<COSBase, PDImageXObject> done = new IdentityHashMap<>();
            Set<COSBase> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            for (PDPage page : doc.getPages()) {
                shrinkImages(doc, page.getResources(), quality, scale, mode, done, visited);
            }
            return save(doc);
        }
    }

    private static void shrinkImages(PDDocument doc, PDResources resources, float quality, float scale, ColorMode mode, Map<COSBase, PDImageXObject> done, Set<COSBase> visited) throws IOException {
        if (resources == null || !visited.add(resources.getCOSObject())) {
            return;
        }
        for (COSName name : new ArrayList<>(toList(resources.getXObjectNames()))) {
            if (resources.isImageXObject(name)) {
                PDXObject object;
                try {
                    object = resources.getXObject(name);
                } catch (IOException ex) {
                    log.warn("Skipping unreadable image", ex);
                    continue;
                }
                PDImageXObject image = (PDImageXObject) object;
                COSBase key = image.getCOSObject();
                if (!done.containsKey(key)) {
                    done.put(key, shrinkImage(doc, image, quality, scale, mode));
                }
                if (done.get(key) != image) {
                    resources.put(name, done.get(key));
                }
            } else {
                PDXObject object = resources.getXObject(name);
                if (object instanceof PDFormXObject) {
                    shrinkImages(doc, ((PDFormXObject) object).getResources(), quality, scale, mode, done, visited);
                }
            }
        }
    }

    private static List<COSName> toList(Iterable<COSName> names) {
        List<COSName> list = new ArrayList<>();
        names.forEach(list::add);
        return list;
    }

    private static PDImageXObject shrinkImage(PDDocument doc, PDImageXObject image, float quality, float scale, ColorMode mode) {
        try {
            COSStream dict = image.getCOSObject();
            if (image.isStencil() || dict.containsKey(COSName.SMASK) || dict.containsKey(COSName.MASK)) {
                return image;
            }
            BufferedImage source = image.getImage();
            int width = Math.max(1, Math.round(source.getWidth() * scale));
            int height = Math.max(1, Math.round(source.getHeight() * scale));
            int type = mode == ColorMode.COLOR ? BufferedImage.TYPE_INT_RGB
                    : mode == ColorMode.GRAY ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_BYTE_BINARY;
            BufferedImage reduced = new BufferedImage(width, height, type);
            Graphics2D g = reduced.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_DITHERING, RenderingHints.VALUE_DITHER_DISABLE);
            g.drawImage(source, 0, 0, width, height, null);
            g.dispose();
            PDImageXObject result = mode == ColorMode.BLACKWHITE
                    ? CCITTFactory.createFromImage(doc, reduced) : JPEGFactory.createFromImage(doc, reduced, quality);
            return result.getCOSObject().getLength() < dict.getLength() ? result : image;
        } catch (IOException | RuntimeException ex) {
            log.warn("Keeping image that can not be reduced", ex);
            return image;
        }
    }

    /**
     * Encrypts a document, so that it can only be opened with the password.
     *
     * @param pdf the document
     * @param password the password, at least five characters
     * @return the encrypted document
     * @throws Exception if the password is too short or the document can not be read
     */
    public static byte[] encrypt(byte[] pdf, String password) throws Exception {
        if (password == null || password.trim().length() < 5) {
            throw new InvalidRequestException("Das Passwort muss mindestens fünf Zeichen haben");
        }
        try (PDDocument doc = load(pdf)) {
            StandardProtectionPolicy policy = new StandardProtectionPolicy(password, password, new AccessPermission());
            policy.setEncryptionKeyLength(256);
            doc.protect(policy);
            return save(doc);
        }
    }

    private static PDDocument load(byte[] pdf) throws Exception {
        try {
            PDDocument doc = PDDocument.load(pdf);
            if (doc.isEncrypted()) {
                // restricted, but readable without a password
                if (!doc.getCurrentAccessPermission().canModify()) {
                    doc.close();
                    throw new InvalidRequestException("Das PDF ist gegen Änderungen geschützt");
                }
                doc.setAllSecurityToBeRemoved(true);
            }
            return doc;
        } catch (InvalidPasswordException ex) {
            throw new InvalidRequestException("Das PDF ist mit einem Passwort geschützt");
        } catch (IOException ex) {
            log.warn("Can not read PDF", ex);
            throw new InvalidRequestException("Die Datei ist kein lesbares PDF");
        }
    }

    private static byte[] save(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }
}
