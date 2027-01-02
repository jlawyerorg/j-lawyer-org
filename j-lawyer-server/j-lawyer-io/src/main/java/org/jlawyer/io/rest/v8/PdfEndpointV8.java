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
package org.jlawyer.io.rest.v8;

import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.documents.PdfTools;
import com.jdimension.jlawyer.pdf.PdfStampConfig;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.DocUtilityServiceLocal;
import com.jdimension.jlawyer.services.DocumentMetadata;
import com.jdimension.jlawyer.services.InvalidRequestException;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import com.jdimension.jlawyer.services.SystemManagementLocal;
import java.awt.Color;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.DefaultValue;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfEncryptV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfMergeV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfRedactV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfReorderV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfShrinkV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfSplitV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfStampV8;

/**
 * The PDF tools of the desktop client for case documents: merge, split, reorder, stamp, redact,
 * shrink and encrypt. File names are checked before anything is stored. There is no transaction
 * around a request, because converting and rendering large documents can take longer than the
 * transaction timeout; each service call runs in its own one.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
@Path("/v8/pdf")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags = {"PDF"})
public class PdfEndpointV8 implements PdfEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(PdfEndpointV8.class.getName());
    private static final String LOOKUP_CASES = "java:global/j-lawyer-server/j-lawyer-server-ejb/ArchiveFileService!com.jdimension.jlawyer.services.ArchiveFileServiceLocal";
    private static final String LOOKUP_DOCUTILITY = "java:global/j-lawyer-server/j-lawyer-server-ejb/DocUtilityService!com.jdimension.jlawyer.services.DocUtilityServiceLocal";
    private static final String LOOKUP_SYSMAN = "java:global/j-lawyer-server/j-lawyer-server-ejb/SystemManagement!com.jdimension.jlawyer.services.SystemManagementLocal";

    /**
     * Returns the page count and a range of pages as JPEG images. Other formats than PDF are shown
     * as their cached PDF rendering, which can be a little older than the document.
     *
     * @param id document ID
     * @param from zero-based index of the first page
     * @param count number of pages, at most 20; 0 for the page count only
     * @param width width of the images in pixels, 50 to 1200
     * @response 400 The document is no readable PDF
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/pages")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns pageCount and the images (Base64, JPEG) of a range of pages")
    public Response getPages(@PathParam("id") String id, @QueryParam("from") @DefaultValue("0") int from, @QueryParam("count") @DefaultValue("12") int count, @QueryParam("width") @DefaultValue("160") int width) {
        try {
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = activeDocument(cases, id);
            byte[] pdf;
            if (isPdf(doc)) {
                pdf = content(cases, doc);
            } else {
                // good enough for an overview, unlike a new conversion for every request
                DocumentPreview rendering = cases.getDocumentPreview(id, DocumentPreview.TYPE_PDF);
                if (rendering == null || rendering.getBytes() == null || rendering.getBytes().length == 0) {
                    throw new InvalidRequestException("Keine PDF-Ansicht von " + doc.getName() + " verfügbar");
                }
                pdf = rendering.getBytes();
            }
            int number = Math.max(0, Math.min(count, 20));
            List<byte[]> images = number == 0 ? List.of() : PdfTools.renderPages(pdf, Math.max(0, from), number, Math.max(50, Math.min(width, 1200)));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("pageCount", PdfTools.getPageCount(pdf));
            result.put("images", images.stream().map(Base64.getEncoder()::encodeToString).collect(Collectors.toList()));
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool getPages failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Changes the order of the pages, in the document itself or in a new document.
     *
     * @param id document ID
     * @param body the page order and the name of the new document
     * @response 400 Not every page is given exactly once, or the document is no readable PDF
     * @response 409 The file name is in use ("names") or the document is locked
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/reorder")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Changes the order of the pages, returns id, name and size")
    public Response reorder(@PathParam("id") String id, RestfulPdfReorderV8 body) {
        try {
            if (body == null) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = pdfDocument(cases, id);
            String fileName = pdfName(body.getFileName());
            if (fileName != null && exists(cases, doc, fileName)) {
                return namesTaken(List.of(fileName));
            }
            byte[] pdf = content(cases, doc);
            List<Integer> pages = body.getPages() == null ? new ArrayList<>() : body.getPages();
            if (pages.contains(null) || pages.size() != PdfTools.getPageCount(pdf)) {
                throw new InvalidRequestException("Jede Seite muss genau einmal angegeben werden");
            }
            byte[] result = PdfTools.arrange(pdf, pages.stream().map(p -> p - 1).collect(Collectors.toList()));
            return fileName == null ? replace(cases, doc, result) : Response.ok(add(cases, doc, fileName, result, true)).build();
        } catch (Exception ex) {
            log.error("PDF tool reorder failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Splits a document into new documents in the same folder. The document itself is kept.
     *
     * @param id document ID
     * @param body the page numbers and the base name of the parts
     * @response 400 Invalid page numbers, or the document is no readable PDF
     * @response 409 The case or its recycle bin already has a document with this name ("names")
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/split")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Splits a document, returns id, name and size of each part")
    public Response split(@PathParam("id") String id, RestfulPdfSplitV8 body) {
        try {
            if (body == null) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = pdfDocument(cases, id);
            List<byte[]> parts = PdfTools.split(content(cases, doc), body.getSplitAfter());
            String base = pdfName(isBlank(body.getFileName()) ? doc.getName() : body.getFileName());
            List<String> names = new ArrayList<>();
            for (int i = 1; i <= parts.size(); i++) {
                names.add(base.substring(0, base.length() - 4) + "_Teil" + i + ".pdf");
            }
            List<String> taken = new ArrayList<>();
            for (String name : names) {
                if (exists(cases, doc, name)) {
                    taken.add(name);
                }
            }
            if (!taken.isEmpty()) {
                return namesTaken(taken);
            }
            List<Map<String, Object>> result = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                result.add(add(cases, doc, names.get(i), parts.get(i), true));
            }
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool split failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Merges documents of a case into a new PDF in the folder of the first document. Other formats
     * than PDF are converted by StirlingPDF.
     *
     * @param body the documents in order, the name of the new document and the options
     * @param preview true to return the result as base64content instead of storing it
     * @response 400 Documents or name missing, documents of several cases, or none of them can be converted and read
     * @response 409 The case or its recycle bin already has a document with this name ("names")
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/merge")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Merges documents into a new PDF, returns id, name, size and skipped (name and reason of documents that can not be converted or read)")
    public Response merge(RestfulPdfMergeV8 body, @QueryParam("preview") @DefaultValue("false") boolean preview) {
        try {
            if (body == null || body.getDocumentIds() == null || body.getDocumentIds().isEmpty() || (!preview && isBlank(body.getFileName()))) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            List<ArchiveFileDocumentsBean> docs = new ArrayList<>();
            for (String id : body.getDocumentIds()) {
                docs.add(activeDocument(cases, id));
            }
            ArchiveFileDocumentsBean first = docs.get(0);
            String caseId = first.getArchiveFileKey().getId();
            if (docs.stream().anyMatch(d -> !caseId.equals(d.getArchiveFileKey().getId()))) {
                throw new InvalidRequestException("Die Dokumente gehören zu verschiedenen Akten");
            }
            String fileName = pdfName(body.getFileName());
            if (!preview && exists(cases, first, fileName)) {
                return namesTaken(List.of(fileName));
            }
            DocUtilityServiceLocal converter = (DocUtilityServiceLocal) new InitialContext().lookup(LOOKUP_DOCUTILITY);
            List<PdfTools.Source> sources = new ArrayList<>();
            Map<String, String> skipped = new LinkedHashMap<>();
            for (ArchiveFileDocumentsBean doc : docs) {
                try {
                    sources.add(new PdfTools.Source(doc.getName(), converter.getAsPdf(doc.getId())));
                } catch (Exception ex) {
                    log.warn("leaving out " + doc.getName() + ", it can not be converted", ex);
                    skipped.put(doc.getName(), ex instanceof InvalidRequestException ? ex.getMessage() : "Umwandlung in PDF fehlgeschlagen");
                }
            }
            if (sources.isEmpty()) {
                throw new InvalidRequestException("Keines der Dokumente kann zusammengeführt werden: " + String.join(", ", skipped.values()));
            }
            ArchiveFileBean archiveFile = first.getArchiveFileKey();
            String title = archiveFile.getFileNumber() + " " + archiveFile.getName() + " (" + date(new Date()) + ")";
            List<String> details = new ArrayList<>();
            addDetail(details, "wegen", archiveFile.getReason());
            addDetail(details, "Sachgebiet", archiveFile.getSubjectField());
            addDetail(details, "Anwalt / Anwältin", archiveFile.getLawyer());
            addDetail(details, "Sachbearbeiter(-in)", archiveFile.getAssistant());
            addDetail(details, "erstellt", date(archiveFile.getDateCreated()));
            addDetail(details, "geändert", date(archiveFile.getDateChanged()));
            PdfTools.Merged merged = PdfTools.merge(title, details, sources, body.isTableOfContents(), body.isPageNumbers());
            Map<String, Object> result = preview ? previewOf(merged.getPdf()) : add(cases, first, fileName, merged.getPdf(), false);
            skipped.putAll(merged.getSkipped());
            result.put("skipped", skipped);
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool merge failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Lists the configured stamps.
     *
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/stamps")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Lists the configured stamps (RestfulPdfStampV8 without fileName)")
    public Response getStamps() {
        try {
            SystemManagementLocal system = (SystemManagementLocal) new InitialContext().lookup(LOOKUP_SYSMAN);
            List<RestfulPdfStampV8> stamps = new ArrayList<>();
            for (AppOptionGroupBean option : system.getOptionGroup("document.pdfstamps")) {
                PdfStampConfig config = PdfStampConfig.parse(option.getValue());
                RestfulPdfStampV8 stamp = new RestfulPdfStampV8();
                stamp.setText(config.getText());
                stamp.setFontSize(config.getFontSize());
                stamp.setColor(String.format("#%06X", config.getColor().getRGB() & 0xFFFFFF));
                stamp.setPosition(config.getPosition().name());
                stamp.setRotation(config.getRotation());
                stamps.add(stamp);
            }
            return Response.ok(stamps).build();
        } catch (Exception ex) {
            log.error("PDF tool getStamps failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Prints a stamp on all pages and stores the result as a new document in the same folder.
     *
     * @param id document ID
     * @param body the stamp and the name of the new document
     * @param preview true to return the result as base64content instead of storing it
     * @response 400 Name missing, invalid stamp, or the document is no readable PDF
     * @response 409 The case or its recycle bin already has a document with this name ("names")
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/stamp")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Stores a stamped copy, returns id, name and size")
    public Response stamp(@PathParam("id") String id, RestfulPdfStampV8 body, @QueryParam("preview") @DefaultValue("false") boolean preview) {
        try {
            if (body == null || (!preview && isBlank(body.getFileName()))) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            PdfStampConfig config = new PdfStampConfig(body.getText());
            try {
                config.setColor(Color.decode(body.getColor()));
                config.setPosition(PdfStampConfig.Position.valueOf(body.getPosition()));
            } catch (IllegalArgumentException | NullPointerException ex) {
                throw new InvalidRequestException("Ungültige Farbe oder Position");
            }
            if (body.getFontSize() < PdfStampConfig.MIN_FONT_SIZE || body.getFontSize() > PdfStampConfig.MAX_FONT_SIZE
                    || body.getRotation() < PdfStampConfig.MIN_ROTATION || body.getRotation() > PdfStampConfig.MAX_ROTATION) {
                throw new InvalidRequestException("Ungültige Schriftgröße oder Drehung");
            }
            config.setFontSize(body.getFontSize());
            config.setRotation(body.getRotation());
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = pdfDocument(cases, id);
            String fileName = pdfName(body.getFileName());
            if (!preview && exists(cases, doc, fileName)) {
                return namesTaken(List.of(fileName));
            }
            byte[] stamped = PdfTools.stamp(content(cases, doc), config);
            return Response.ok(preview ? previewOf(stamped) : add(cases, doc, fileName, stamped, true)).build();
        } catch (Exception ex) {
            log.error("PDF tool stamp failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Suggests terms to redact: the file number and the data of the parties of the case.
     *
     * @param id document ID
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/redaction-terms")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Suggests terms to redact")
    public Response getRedactionTerms(@PathParam("id") String id) {
        try {
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = activeDocument(cases, id);
            Set<String> terms = new LinkedHashSet<>();
            terms.add(doc.getArchiveFileKey().getFileNumber());
            for (ArchiveFileAddressesBean party : cases.getInvolvementDetailsForCase(doc.getArchiveFileKey().getId())) {
                for (String term : party.getAnonymizeTerms().split(",")) {
                    terms.add(term.trim());
                }
            }
            terms.removeIf(t -> t == null || t.length() < 2);
            return Response.ok(terms).build();
        } catch (Exception ex) {
            log.error("PDF tool getRedactionTerms failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Removes terms from a document and stores the result as a new document without the metadata of
     * the original. Nothing is stored if no term was found or if a term is still readable afterwards.
     * Text in images is not recognized, "pagesWithoutText" lists the pages that could not be searched.
     *
     * @param id document ID
     * @param body the terms and the name of the new document
     * @param preview true to return the result as base64content instead of storing it
     * @response 400 Name or terms missing, or the document is no readable PDF
     * @response 409 The case or its recycle bin already has a document with this name ("names")
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/redact")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Stores a redacted copy, returns hits, notFound, remaining, pagesWithoutText and document (id, name and size; null if nothing was stored)")
    public Response redact(@PathParam("id") String id, RestfulPdfRedactV8 body, @QueryParam("preview") @DefaultValue("false") boolean preview) {
        try {
            if (body == null || (!preview && isBlank(body.getFileName()))) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = pdfDocument(cases, id);
            String fileName = pdfName(body.getFileName());
            if (!preview && exists(cases, doc, fileName)) {
                return namesTaken(List.of(fileName));
            }
            PdfTools.Redaction redaction = PdfTools.redact(content(cases, doc), body.getTerms());
            boolean complete = redaction.getHits() > 0 && redaction.getRemaining().isEmpty();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("hits", redaction.getHits());
            result.put("notFound", redaction.getNotFound());
            result.put("remaining", redaction.getRemaining());
            result.put("pagesWithoutText", redaction.getPagesWithoutText());
            if (preview) {
                // also incomplete ones, to see where terms are left
                result.putAll(redaction.getPdf() == null ? Map.of() : previewOf(redaction.getPdf()));
            }
            result.put("document", complete && !preview ? add(cases, doc, fileName, redaction.getPdf(), false) : null);
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool redact failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Recompresses the images, in the document itself or in a new document. Nothing is stored if the
     * result is not smaller.
     *
     * @param id document ID
     * @param body the image settings and the name of the new document
     * @param preview true to return the result as base64content instead of storing it
     * @response 400 Invalid settings, or the document is no readable PDF
     * @response 409 The file name is in use ("names") or the document is locked
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/shrink")
    @RolesAllowed({"writeArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Reduces the size of a document, returns id, name, size and oldSize; id is null if nothing was stored")
    public Response shrink(@PathParam("id") String id, RestfulPdfShrinkV8 body, @QueryParam("preview") @DefaultValue("false") boolean preview) {
        try {
            if (body == null) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            PdfTools.ColorMode mode;
            try {
                mode = PdfTools.ColorMode.valueOf(body.getColorMode());
            } catch (IllegalArgumentException | NullPointerException ex) {
                throw new InvalidRequestException("Ungültiger Farbmodus");
            }
            ArchiveFileServiceLocal cases = cases();
            ArchiveFileDocumentsBean doc = pdfDocument(cases, id);
            String fileName = pdfName(body.getFileName());
            if (!preview && fileName != null && exists(cases, doc, fileName)) {
                return namesTaken(List.of(fileName));
            }
            byte[] original = content(cases, doc);
            byte[] reduced = PdfTools.shrink(original, body.getQuality(), body.getScale(), mode);
            Map<String, Object> result = new LinkedHashMap<>();
            if (preview) {
                result.putAll(previewOf(reduced.length < original.length ? reduced : original));
            } else if (reduced.length >= original.length) {
                result.putAll(stored(null, doc.getName(), original.length));
            } else if (fileName != null) {
                result.putAll(add(cases, doc, fileName, reduced, true));
            } else {
                Response response = replace(cases, doc, reduced);
                if (response.getStatus() != Response.Status.OK.getStatusCode()) {
                    return response;
                }
                result.putAll(stored(doc.getId(), doc.getName(), reduced.length));
            }
            result.put("oldSize", original.length);
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool shrink failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Returns a copy that can only be opened with the password. It is not stored in the case. Other
     * formats than PDF are converted by StirlingPDF.
     *
     * @param id document ID
     * @param body the password
     * @response 400 Password too short, or the document can not be converted or read
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to the case
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/documents/{id}/encrypt")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns an encrypted copy as fileName and base64content")
    public Response encrypt(@PathParam("id") String id, RestfulPdfEncryptV8 body) {
        try {
            if (body == null) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileDocumentsBean doc = activeDocument(cases(), id);
            DocUtilityServiceLocal converter = (DocUtilityServiceLocal) new InitialContext().lookup(LOOKUP_DOCUTILITY);
            byte[] encrypted = PdfTools.encrypt(converter.getAsPdf(id), body.getPassword());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("fileName", "verschluesselt." + pdfName(doc.getName()));
            result.put("base64content", Base64.getEncoder().encodeToString(encrypted));
            return Response.ok(result).build();
        } catch (Exception ex) {
            log.error("PDF tool encrypt failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    private static ArchiveFileServiceLocal cases() throws Exception {
        return (ArchiveFileServiceLocal) new InitialContext().lookup(LOOKUP_CASES);
    }

    private static ArchiveFileDocumentsBean activeDocument(ArchiveFileServiceLocal cases, String id) throws Exception {
        ArchiveFileDocumentsBean doc = cases.getDocument(id);
        if (doc.isDeleted()) {
            throw new ResourceNotFoundException("Dokument " + doc.getName() + " liegt im Papierkorb");
        }
        return doc;
    }

    private static ArchiveFileDocumentsBean pdfDocument(ArchiveFileServiceLocal cases, String id) throws Exception {
        ArchiveFileDocumentsBean doc = activeDocument(cases, id);
        if (!isPdf(doc)) {
            throw new InvalidRequestException(doc.getName() + " ist kein PDF");
        }
        return doc;
    }

    private static boolean isPdf(ArchiveFileDocumentsBean doc) {
        return doc.getName().toLowerCase().endsWith(".pdf");
    }

    private static Map<String, Object> previewOf(byte[] pdf) {
        Map<String, Object> result = stored(null, null, pdf.length);
        result.put("base64content", Base64.getEncoder().encodeToString(pdf));
        return result;
    }

    private static void addDetail(List<String> details, String label, String value) {
        if (!isBlank(value)) {
            details.add(label + ": " + value);
        }
    }

    private static String date(Date date) {
        return date == null ? null : new SimpleDateFormat("dd.MM.yyyy").format(date);
    }

    private static byte[] content(ArchiveFileServiceLocal cases, ArchiveFileDocumentsBean doc) throws Exception {
        return cases.getDocumentContent(doc.getId());
    }

    private static boolean exists(ArchiveFileServiceLocal cases, ArchiveFileDocumentsBean doc, String name) throws Exception {
        return cases.doesDocumentExist(doc.getArchiveFileKey().getId(), name);
    }

    /** Stores a new document in the folder of the source. */
    private static Map<String, Object> add(ArchiveFileServiceLocal cases, ArchiveFileDocumentsBean source, String name, byte[] pdf, boolean withMetadata) throws Exception {
        DocumentMetadata metadata = null;
        if (withMetadata) {
            metadata = DocumentMetadata.fromDocument(source);
            metadata.setParentId(null);
        }
        ArchiveFileDocumentsBean doc = cases.addDocument(source.getArchiveFileKey().getId(), name, pdf, withMetadata ? source.getDictateSign() : "", null, metadata);
        if (source.getFolder() != null) {
            cases.moveDocumentsToFolder(List.of(doc.getId()), source.getFolder().getId());
        }
        return stored(doc.getId(), doc.getName(), pdf.length);
    }

    private static Response replace(ArchiveFileServiceLocal cases, ArchiveFileDocumentsBean doc, byte[] pdf) throws Exception {
        try {
            cases.setDocumentContent(doc.getId(), pdf);
        } catch (Exception ex) {
            // the service refuses documents locked by another user
            if (doc.isLocked() && RestErrorResponses.statusFor(ex) == Response.Status.INTERNAL_SERVER_ERROR.getStatusCode()) {
                return conflict(ex.getMessage(), List.of());
            }
            throw ex;
        }
        return Response.ok(stored(doc.getId(), doc.getName(), pdf.length)).build();
    }

    private static Map<String, Object> stored(String id, String name, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("name", name);
        result.put("size", size);
        return result;
    }

    /** The name with the extension .pdf instead of none; null if it is empty. */
    private static String pdfName(String name) {
        if (isBlank(name)) {
            return null;
        }
        return name.trim().toLowerCase().endsWith(".pdf") ? name.trim() : name.trim() + ".pdf";
    }

    private static Response namesTaken(List<String> names) {
        return conflict("Dateiname in der Akte oder deren Papierkorb bereits vergeben: " + String.join(", ", names), names);
    }

    private static Response conflict(String message, List<String> names) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("status", Response.Status.CONFLICT.getStatusCode());
        error.put("error", "Conflict");
        error.put("message", message);
        error.put("names", names);
        return Response.status(Response.Status.CONFLICT).entity(error).build();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
