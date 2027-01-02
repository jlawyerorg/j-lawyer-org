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
package com.jdimension.jlawyer.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNull;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.multipdf.Splitter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

/**
 * Helper for splitting PDF documents into parts.
 */
public class PdfSplitUtils {

    private PdfSplitUtils() {
    }

    /**
     * Turns the page numbers after which a document is split (as entered by the user, 1 to pageCount - 1) into the
     * zero-based page ranges of the parts. Repeated or unsorted numbers are allowed, so no empty part is created.
     *
     * @param splitAfterPages page numbers after which to split
     * @param pageCount number of pages of the document
     * @return one range per part, each as {fromIndex inclusive, toIndex exclusive}
     */
    public static List<int[]> toPartRanges(List<Integer> splitAfterPages, int pageCount) {
        List<Integer> bounds = new ArrayList<>(new TreeSet<>(splitAfterPages));
        bounds.add(0, 0);
        bounds.add(pageCount);
        List<int[]> ranges = new ArrayList<>();
        for (int i = 0; i < bounds.size() - 1; i++) {
            ranges.add(new int[]{bounds.get(i), bounds.get(i + 1)});
        }
        return ranges;
    }

    /**
     * The zero-based page ranges of the parts when a document is split after every n pages, as PDFBox's Splitter with
     * setSplitAtPage(n) does: {0, n}, {n, 2n}, ..., the last one up to the page count.
     *
     * @param pagesPerPart number of pages of each part, at least 1
     * @param pageCount number of pages of the document
     * @return one range per part, each as {fromIndex inclusive, toIndex exclusive}
     */
    public static List<int[]> toPageCountRanges(int pagesPerPart, int pageCount) {
        if (pagesPerPart < 1) {
            throw new IllegalArgumentException("Number of pages per part is smaller than one");
        }
        List<int[]> ranges = new ArrayList<>();
        for (int from = 0; from < pageCount; from += pagesPerPart) {
            ranges.add(new int[]{from, Math.min(from + pagesPerPart, pageCount)});
        }
        return ranges;
    }

    /**
     * The zero-based page ranges of the parts when a document is split at separator pages (e.g. blank pages): a new
     * part starts at every separator page and at the page after it, so each separator page is a part of its own and
     * the pages between them form the other parts. This is what the scan folder did with a PDFBox Splitter whose
     * splitAtPage(index) was true if the index or the index before it is a separator.
     *
     * @param separatorPages the separator pages, compared with the zero-based page indices
     * @param pageCount number of pages of the document
     * @return one range per part, each as {fromIndex inclusive, toIndex exclusive}
     */
    public static List<int[]> toSeparatorRanges(Collection<Integer> separatorPages, int pageCount) {
        List<int[]> ranges = new ArrayList<>();
        int from = 0;
        for (int index = 1; index < pageCount; index++) {
            if (separatorPages.contains(index) || separatorPages.contains(index - 1)) {
                ranges.add(new int[]{from, index});
                from = index;
            }
        }
        if (pageCount > 0) {
            ranges.add(new int[]{from, pageCount});
        }
        return ranges;
    }

    /**
     * Splits a document into parts with {@link #extractPages(PDDocument, int, int)}. The source is loaded again for
     * every part: extractPages changes objects of the source that parts may share, e.g. the /Kids of a form field with
     * widgets in two parts, so a second part taken from the same loaded source could lose them.
     *
     * @param pdf the document to split
     * @param ranges one range per part, each as {fromIndex inclusive, toIndex exclusive}
     * @return the saved parts, in the order of the ranges
     * @throws IOException if the document can not be loaded or a part can not be created
     */
    public static List<byte[]> split(byte[] pdf, List<int[]> ranges) throws IOException {
        List<byte[]> parts = new ArrayList<>();
        for (int[] range : ranges) {
            parts.add(splitPart(pdf, range));
        }
        return parts;
    }

    /**
     * Creates a single part of a document with {@link #extractPages(PDDocument, int, int)}. The source is loaded
     * freshly for the part, so this can be called once per part of the same document, e.g. to report progress or to
     * cancel between the parts - see {@link #split(byte[], List)}.
     *
     * @param pdf the document to split
     * @param range the range of the part as {fromIndex inclusive, toIndex exclusive}
     * @return the saved part
     * @throws IOException if the document can not be loaded or the part can not be created
     */
    public static byte[] splitPart(byte[] pdf, int[] range) throws IOException {
        try (PDDocument source = PDDocument.load(pdf); PDDocument part = extractPages(source, range[0], range[1])) {
            ByteArrayOutputStream bout = new ByteArrayOutputStream();
            part.save(bout);
            return bout.toByteArray();
        }
    }

    /**
     * Creates a new document containing the pages fromIndex (inclusive) to toIndex (exclusive) of the source document,
     * zero-based.
     * <p>
     * PDFBox's Splitter copies the page dictionaries, but everything they refer to (annotations, page actions, article
     * beads, form fields, ...) still belongs to the source document. Any reference from there to a page of the source
     * reaches the whole source page tree via /Parent, and saving the part would write all pages of the source into it.
     * Therefore every object that is written when saving the part (everything reachable from its trailer) is checked:
     * references to source pages that are part of the new document are redirected to their copies, references to all
     * other source pages, to the nodes of the source page tree and to the annotations of the other pages are removed.
     * In arrays, a removed page is replaced by null so that destination arrays keep their structure, a removed
     * annotation (e.g. a widget of the same form field on another page) is dropped. Form fields without a widget on a
     * page of the new document are removed with their values, although a remaining widget reaches them via the /Parent
     * and /Kids of its field. As a safety net, any other page or page tree node that is not part of the new document is
     * removed as well.
     * <p>
     * The source document is changed by this and must stay open until the returned document has been saved. For
     * several parts of the same document use {@link #split(byte[], List)}, which loads the source for each part.
     *
     * @param source the document to take the pages from
     * @param fromIndex index of the first page, inclusive
     * @param toIndex index of the last page, exclusive
     * @return a new document with the given pages
     * @throws IOException if the pages can not be processed
     */
    public static PDDocument extractPages(PDDocument source, int fromIndex, int toIndex) throws IOException {
        int pageCount = source.getNumberOfPages();
        if (fromIndex < 0 || toIndex > pageCount || fromIndex >= toIndex) {
            throw new IllegalArgumentException("Invalid page range " + fromIndex + " - " + toIndex + " for a document with " + pageCount + " pages");
        }
        List<COSDictionary> keptSourcePages = new ArrayList<>();
        Set<COSBase> keptAnnotations = identitySet();
        List<COSDictionary> otherSourcePages = new ArrayList<>();
        Set<COSBase> outside = identitySet();
        int index = 0;
        for (PDPage sourcePage : source.getPages()) {
            COSDictionary page = sourcePage.getCOSObject();
            // all nodes of the source page tree
            COSBase parent = page.getDictionaryObject(COSName.PARENT);
            while (parent instanceof COSDictionary && outside.add(parent)) {
                parent = ((COSDictionary) parent).getDictionaryObject(COSName.PARENT);
            }
            if (index >= fromIndex && index < toIndex) {
                keptSourcePages.add(page);
                keptAnnotations.addAll(annotationsOf(page));
            } else {
                otherSourcePages.add(page);
            }
            index++;
        }
        List<COSBase> otherAnnotations = new ArrayList<>();
        for (COSDictionary page : otherSourcePages) {
            outside.add(page);
            for (COSBase annotation : annotationsOf(page)) {
                // an annotation object that is also shown on a page of the part stays
                if (!keptAnnotations.contains(annotation)) {
                    outside.add(annotation);
                    otherAnnotations.add(annotation);
                }
            }
        }
        // a widget of the part reaches its form field and, via /Parent and /Kids, the other fields of the form -
        // fields without a widget on a page of the part are removed together with their values
        outside.addAll(fieldsWithoutKeptWidgets(source, keptAnnotations, otherAnnotations));

        Splitter splitter = new Splitter();
        splitter.setStartPage(fromIndex + 1);
        splitter.setEndPage(toIndex);
        splitter.setSplitAtPage(toIndex - fromIndex);
        PDDocument part = splitter.split(source).get(0);

        Map<COSBase, COSDictionary> copies = new IdentityHashMap<>();
        Set<COSBase> partPageTree = identitySet();
        for (int i = 0; i < keptSourcePages.size(); i++) {
            COSDictionary copy = part.getPage(i).getCOSObject();
            copies.put(keptSourcePages.get(i), copy);
            partPageTree.add(copy);
            COSBase parent = copy.getDictionaryObject(COSName.PARENT);
            while (parent instanceof COSDictionary && partPageTree.add(parent)) {
                parent = ((COSDictionary) parent).getDictionaryObject(COSName.PARENT);
            }
        }
        new ReferenceCleaner(outside, copies, partPageTree).clean(part.getDocument().getTrailer());
        return part;
    }

    private static Set<COSBase> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    /**
     * @return the nodes of the form field trees (fields and widgets) that have no widget on a page of the part - the
     * trees start at the fields of the AcroForm and at the topmost /Parent of every widget
     */
    private static Set<COSBase> fieldsWithoutKeptWidgets(PDDocument source, Set<COSBase> keptAnnotations, List<COSBase> otherAnnotations) {
        Set<COSBase> roots = identitySet();
        COSBase acroForm = resolve(source.getDocumentCatalog().getCOSObject().getDictionaryObject(COSName.ACRO_FORM));
        if (acroForm instanceof COSDictionary) {
            COSBase fields = resolve(((COSDictionary) acroForm).getDictionaryObject(COSName.FIELDS));
            if (fields instanceof COSArray) {
                for (COSBase field : (COSArray) fields) {
                    COSBase resolved = resolve(field);
                    if (resolved instanceof COSDictionary) {
                        roots.add(resolved);
                    }
                }
            }
        }
        List<COSBase> annotations = new ArrayList<>(keptAnnotations);
        annotations.addAll(otherAnnotations);
        for (COSBase annotation : annotations) {
            if (annotation instanceof COSDictionary) {
                Set<COSBase> chain = identitySet();
                COSDictionary top = (COSDictionary) annotation;
                COSBase parent = resolve(top.getDictionaryObject(COSName.PARENT));
                while (parent instanceof COSDictionary && !isPageOrPageTreeNode(parent) && chain.add(parent)) {
                    top = (COSDictionary) parent;
                    parent = resolve(top.getDictionaryObject(COSName.PARENT));
                }
                if (top != annotation) {
                    roots.add(top);
                }
            }
        }

        // what has a widget on a page of the part below it: those widgets and, up their /Parent chain, their fields
        Set<COSBase> kept = identitySet();
        for (COSBase annotation : keptAnnotations) {
            COSBase node = annotation;
            while (node instanceof COSDictionary && !isPageOrPageTreeNode(node) && kept.add(node)) {
                node = resolve(((COSDictionary) node).getDictionaryObject(COSName.PARENT));
            }
        }

        // every node of the field trees that is not kept - iteratively, forms can be deep, and malformed ones can
        // contain cycles
        Set<COSBase> withoutKeptWidgets = identitySet();
        Set<COSBase> visited = identitySet();
        Deque<COSBase> pending = new ArrayDeque<>(roots);
        while (!pending.isEmpty()) {
            COSBase node = pending.pop();
            if (!(node instanceof COSDictionary) || isPageOrPageTreeNode(node) || !visited.add(node)) {
                continue;
            }
            if (!kept.contains(node)) {
                withoutKeptWidgets.add(node);
            }
            COSBase kids = resolve(((COSDictionary) node).getDictionaryObject(COSName.KIDS));
            if (kids instanceof COSArray) {
                for (COSBase kid : (COSArray) kids) {
                    COSBase resolved = resolve(kid);
                    if (resolved != null) {
                        pending.push(resolved);
                    }
                }
            }
        }
        return withoutKeptWidgets;
    }

    private static List<COSBase> annotationsOf(COSDictionary page) {
        List<COSBase> result = new ArrayList<>();
        COSBase annotations = resolve(page.getDictionaryObject(COSName.ANNOTS));
        if (annotations instanceof COSArray) {
            for (COSBase annotation : (COSArray) annotations) {
                COSBase resolved = resolve(annotation);
                if (resolved != null) {
                    result.add(resolved);
                }
            }
        }
        return result;
    }

    private static COSBase resolve(COSBase base) {
        return base instanceof COSObject ? ((COSObject) base).getObject() : base;
    }

    private static boolean isPageOrPageTreeNode(COSBase base) {
        if (!(base instanceof COSDictionary)) {
            return false;
        }
        COSName type = ((COSDictionary) base).getCOSName(COSName.TYPE);
        return COSName.PAGE.equals(type) || COSName.PAGES.equals(type);
    }

    /**
     * Walks through all objects of the new document once and fixes every reference that leaves it.
     */
    private static final class ReferenceCleaner {

        private final Set<COSBase> outside;
        private final Map<COSBase, COSDictionary> copies;
        private final Set<COSBase> partPageTree;
        private final Set<COSBase> visited = identitySet();

        private ReferenceCleaner(Set<COSBase> outside, Map<COSBase, COSDictionary> copies, Set<COSBase> partPageTree) {
            this.outside = outside;
            this.copies = copies;
            this.partPageTree = partPageTree;
        }

        /**
         * @return the object a reference to the given object has to point to, or null if the reference has to be
         * removed
         */
        private COSBase target(COSBase value) {
            COSDictionary copy = copies.get(value);
            if (copy != null) {
                return copy;
            }
            if (outside.contains(value) || (isPageOrPageTreeNode(value) && !partPageTree.contains(value))) {
                return null;
            }
            return value;
        }

        /**
         * Processes the given object and everything reachable from it. Iterative, long chains of beads or actions
         * must not overflow the stack.
         */
        private void clean(COSBase start) {
            Deque<COSBase> pending = new ArrayDeque<>();
            pending.push(start);
            while (!pending.isEmpty()) {
                COSBase obj = resolve(pending.pop());
                if (obj == null || !visited.add(obj)) {
                    continue;
                }
                cleanContainer(obj, pending);
            }
        }

        private static void push(Deque<COSBase> pending, COSBase value) {
            if (value instanceof COSDictionary || value instanceof COSArray) {
                pending.push(value);
            }
        }

        private void cleanContainer(COSBase obj, Deque<COSBase> pending) {
            if (obj instanceof COSDictionary) {
                COSDictionary dict = (COSDictionary) obj;
                for (COSName key : new ArrayList<>(dict.keySet())) {
                    COSBase value = resolve(dict.getItem(key));
                    if (value == null) {
                        // unresolvable reference, nothing is written for it
                        continue;
                    }
                    COSBase target = target(value);
                    if (target == null) {
                        dict.removeItem(key);
                    } else if (target != value) {
                        dict.setItem(key, target);
                    } else {
                        push(pending, value);
                    }
                }
            } else if (obj instanceof COSArray) {
                COSArray array = (COSArray) obj;
                for (int i = array.size() - 1; i >= 0; i--) {
                    COSBase value = resolve(array.get(i));
                    if (value == null) {
                        continue;
                    }
                    COSBase target = target(value);
                    if (target == null) {
                        if (isPageOrPageTreeNode(value)) {
                            // keep the structure of destination arrays, the target page is just not part of this document
                            array.set(i, COSNull.NULL);
                        } else {
                            // e.g. a widget of the same form field on another page
                            array.remove(i);
                        }
                    } else if (target != value) {
                        array.set(i, target);
                    } else {
                        push(pending, value);
                    }
                }
            }
        }
    }

}
