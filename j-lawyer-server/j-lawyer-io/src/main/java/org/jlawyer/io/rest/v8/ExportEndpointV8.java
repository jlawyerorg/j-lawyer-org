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

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.pojo.DataBucket;
import com.jdimension.jlawyer.server.utils.ServerFileUtils;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.DocUtilityServiceLocal;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.StreamingOutput;
import org.jboss.logging.Logger;
import org.jlawyer.databucket.DataBucketUtils;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v8.pojo.RestfulExportCasesV8;
import org.jlawyer.io.rest.v8.pojo.RestfulExportDocumentsV8;

/**
 * Downloads of whole cases and of several documents. The responses are streamed from a temporary
 * file, because they can be larger than the memory of the server.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
@Path("/v8/exports")
@Consumes({"application/json"})
@Produces({"application/json"})
@io.swagger.annotations.Api(tags = {"Exports"})
public class ExportEndpointV8 implements ExportEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(ExportEndpointV8.class.getName());
    private static final String LOOKUP_CASES = "java:global/j-lawyer-server/j-lawyer-server-ejb/ArchiveFileService!com.jdimension.jlawyer.services.ArchiveFileServiceLocal";
    private static final String LOOKUP_DOCUTILITY = "java:global/j-lawyer-server/j-lawyer-server-ejb/DocUtilityService!com.jdimension.jlawyer.services.DocUtilityServiceLocal";
    private static final String ZIP = "application/zip";

    private interface Cleanup {

        void run() throws IOException;
    }

    /**
     * Exports cases with their data and documents as HTML pages that can be read without j-lawyer.org.
     *
     * @param body the cases
     * @response 200 A ZIP archive
     * @response 400 No case given
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to one of the cases
     * @response 404 Case not found
     */
    @Override
    @POST
    @Produces({ZIP, MediaType.APPLICATION_JSON + ";charset=utf-8"})
    @Path("/cases")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Exports cases as HTML pages, returns a ZIP archive")
    public Response exportCases(RestfulExportCasesV8 body) {
        try {
            if (body == null || isEmpty(body.getCaseIds())) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            List<String> ids = new ArrayList<>(new LinkedHashSet<>(body.getCaseIds()));
            ArchiveFileBean first = null;
            for (String id : ids) {
                ArchiveFileBean archiveFile = id == null ? null : cases.getArchiveFile(id);
                if (archiveFile == null) {
                    throw new ResourceNotFoundException("Akte " + id + " existiert nicht");
                }
                first = first == null ? archiveFile : first;
            }
            String name = ids.size() == 1 ? first.getFileNumber() + " " + first.getName() : "Aktenexport " + new SimpleDateFormat("yyyy-MM-dd").format(new Date());
            DataBucket bucket = ids.size() == 1 ? cases.loadHtmlCaseExport(ids.get(0)) : cases.loadHtmlCaseExport(ids);
            return download(new File(DataBucketUtils.getLocalFile(bucket)), () -> DataBucketUtils.removeLocalFile(bucket), name + ".zip", ZIP).build();
        } catch (Exception ex) {
            log.error("case export failed", ex);
            return RestErrorResponses.serverError(ex);
        }
    }

    /**
     * Returns several documents as a ZIP archive, or a single document as it is.
     *
     * @param body the documents and the format
     * @response 200 The archive or document. The header X-Not-Converted has the number of documents that were requested as PDF but are in their original format.
     * @response 400 No document given
     * @response 401 User not authorized
     * @response 403 User not authenticated or without access to one of the cases
     * @response 404 Document not found
     */
    @Override
    @POST
    @Produces({MediaType.WILDCARD})
    @Path("/documents")
    @RolesAllowed({"readArchiveFileRole"})
    @io.swagger.annotations.ApiOperation(value = "Returns documents as a ZIP archive, optionally converted to PDF")
    public Response exportDocuments(RestfulExportDocumentsV8 body) {
        File file = null;
        try {
            if (body == null || isEmpty(body.getDocumentIds())) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }
            ArchiveFileServiceLocal cases = cases();
            // all checks before the first, possibly slow conversion
            List<ArchiveFileDocumentsBean> docs = new ArrayList<>();
            for (String id : new LinkedHashSet<>(body.getDocumentIds())) {
                ArchiveFileDocumentsBean doc = cases.getDocument(id);
                if (doc.isDeleted()) {
                    throw new ResourceNotFoundException("Dokument " + doc.getName() + " liegt im Papierkorb");
                }
                docs.add(doc);
            }
            DocUtilityServiceLocal converter = (DocUtilityServiceLocal) new InitialContext().lookup(LOOKUP_DOCUTILITY);
            file = File.createTempFile("docexport", null);
            int notConverted = 0;
            String singleName = null;
            Set<String> names = new HashSet<>();
            try (ZipOutputStream zip = docs.size() == 1 ? null : new ZipOutputStream(Files.newOutputStream(file.toPath()), StandardCharsets.UTF_8)) {
                for (ArchiveFileDocumentsBean doc : docs) {
                    String name = doc.getName();
                    byte[] content = null;
                    if (body.isPdf() && !name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                        try {
                            content = converter.getAsPdf(doc.getId());
                            name = name.substring(0, extensionStart(name)) + ".pdf";
                        } catch (Exception ex) {
                            log.warn("exporting " + name + " in its original format, it can not be converted", ex);
                            notConverted++;
                        }
                    }
                    if (content == null) {
                        content = cases.getDocumentContent(doc.getId());
                    }
                    if (zip == null) {
                        Files.write(file.toPath(), content);
                        singleName = name;
                    } else {
                        ZipEntry entry = new ZipEntry(unique(name, names));
                        if (doc.getCreationDate() != null) {
                            entry.setLastModifiedTime(FileTime.fromMillis(doc.getCreationDate().getTime()));
                        }
                        zip.putNextEntry(entry);
                        zip.write(content);
                        zip.closeEntry();
                    }
                }
            }
            String caseId = docs.get(0).getArchiveFileKey().getId();
            boolean sameCase = docs.stream().allMatch(d -> caseId.equals(d.getArchiveFileKey().getId()));
            String zipName = (sameCase ? docs.get(0).getArchiveFileKey().getFileNumber() + " " : "") + "Dokumente.zip";
            File result = file;
            return download(result, () -> Files.deleteIfExists(result.toPath()), singleName == null ? zipName : singleName, singleName == null ? ZIP : MediaType.APPLICATION_OCTET_STREAM)
                    .header("X-Not-Converted", notConverted).build();
        } catch (Exception ex) {
            log.error("document export failed", ex);
            if (file != null && !file.delete()) {
                log.warn("could not delete " + file);
            }
            return RestErrorResponses.serverError(ex);
        }
    }

    private static ArchiveFileServiceLocal cases() throws Exception {
        return (ArchiveFileServiceLocal) new InitialContext().lookup(LOOKUP_CASES);
    }

    private static boolean isEmpty(List<String> ids) {
        return ids == null || ids.isEmpty();
    }

    /** Streams the file and removes it, also if the client cancels the download. */
    private static Response.ResponseBuilder download(File file, Cleanup cleanup, String name, String type) throws Exception {
        String encoded = URLEncoder.encode(ServerFileUtils.toPortableFileName(name), StandardCharsets.UTF_8).replace("+", "%20");
        StreamingOutput content = out -> {
            try {
                Files.copy(file.toPath(), out);
            } finally {
                cleanup.run();
            }
        };
        return Response.ok(content, type)
                .header("Content-Length", file.length())
                .header("Content-Disposition", "attachment; filename*=UTF-8''" + encoded);
    }

    /** A name that is valid on all systems and not in the archive yet; Windows ignores the case. */
    private static String unique(String name, Set<String> names) {
        String portable = ServerFileUtils.toPortableFileName(name);
        int dot = extensionStart(portable);
        String result = portable.isEmpty() ? "Dokument" : portable;
        for (int i = 2; !names.add(result.toLowerCase(Locale.ROOT)); i++) {
            result = ServerFileUtils.appendToFileName(portable.substring(0, dot), " (" + i + ")" + portable.substring(dot));
        }
        return result;
    }

    private static int extensionStart(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? dot : name.length();
    }
}
