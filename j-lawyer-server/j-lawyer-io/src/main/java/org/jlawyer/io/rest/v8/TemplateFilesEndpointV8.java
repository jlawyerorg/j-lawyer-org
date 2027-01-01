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
import com.jdimension.jlawyer.server.utils.ServerFileUtils;
import com.jdimension.jlawyer.services.InvalidRequestException;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import com.jdimension.jlawyer.services.SystemManagementLocal;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.annotation.security.RolesAllowed;
import javax.ejb.Stateless;
import javax.naming.InitialContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.DELETE;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.jlawyer.data.tree.GenericNode;
import org.jlawyer.io.rest.tools.RestErrorResponses;
import org.jlawyer.io.rest.v8.pojo.RestfulTemplateFileV8;

/**
 * Administration of document templates and letterheads (desktop: TemplatesTreePanel). The path
 * parameter {@code type} is {@code documents} or {@code letterheads}; letterheads have no folders.
 * As in the desktop client, every user may manage templates.
 */
@Stateless
@Path("/v8/template-files/{type}")
@Consumes({"application/json"})
@Produces({"application/json"})
@Api(tags = {"Templates"})
public class TemplateFilesEndpointV8 implements TemplateFilesEndpointLocalV8 {

    private static final Logger log = Logger.getLogger(TemplateFilesEndpointV8.class.getName());
    private static final String LOOKUP_SYSMAN = "java:global/j-lawyer-server/j-lawyer-server-ejb/SystemManagement!com.jdimension.jlawyer.services.SystemManagementLocal";
    private static final String MASTER_TEXT = "j-lawyer-allgemeine-Mastervorlage.odt";
    private static final String MASTER_SPREADSHEET = "j-lawyer-allgemeine-Mastervorlage-Tabelle.ods";

    /**
     * Returns the paths of all template folders, sorted; "/" is the top level.
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/folders")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Returns the paths of all template folders")
    public Response getFolders(@PathParam("type") String type) {
        return run(() -> {
            List<String> paths = folderPaths(system(), typeOf(type));
            paths.sort(String.CASE_INSENSITIVE_ORDER);
            return Response.ok(paths).build();
        });
    }

    /**
     * Creates a template folder.
     *
     * @param type documents
     * @param request parent folder (folder) and name of the new folder (name)
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     * @response 409 The name is already in use
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/folders")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Creates a template folder")
    public Response addFolder(@PathParam("type") String type, RestfulTemplateFileV8 request) {
        return run(() -> {
            int t = folderTypeOf(type);
            SystemManagementLocal system = system();
            GenericNode parent = requireFolder(system, t, request.getFolder());
            String name = requireName(request.getName());
            if (folderPaths(system, t).contains(pathOf(parent, name))) {
                return conflict(name);
            }
            requireSuccess(system.addTemplateFolder(t, parent, name), name);
            return Response.ok().build();
        });
    }

    /**
     * Renames a template folder.
     *
     * @param type documents
     * @param request path of the folder (folder) and its new name (newName)
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     * @response 409 The name is already in use
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/folders")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Renames a template folder")
    public Response renameFolder(@PathParam("type") String type, RestfulTemplateFileV8 request) {
        return run(() -> {
            int t = folderTypeOf(type);
            SystemManagementLocal system = system();
            GenericNode folder = requireSubFolder(system, t, request.getFolder());
            String newName = requireName(request.getNewName());
            if (newName.equals(folder.getName())) {
                return Response.ok().build();
            }
            if (folderPaths(system, t).contains(pathOf(folder.getParent(), newName))) {
                return conflict(newName);
            }
            requireSuccess(system.renameTemplateFolder(t, folder.getParent(), folder.getName(), newName), newName);
            return Response.ok().build();
        });
    }

    /**
     * Deletes a template folder with all templates and folders in it.
     *
     * @param type documents
     * @param folder path of the folder; the top level can not be deleted
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/folders")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Deletes a template folder with all templates and folders in it")
    public Response deleteFolder(@PathParam("type") String type, @QueryParam("folder") String folder) {
        return run(() -> {
            int t = folderTypeOf(type);
            SystemManagementLocal system = system();
            GenericNode node = requireSubFolder(system, t, folder);
            requireSuccess(system.deleteTemplateFolder(t, node.getParent(), node.getName()), node.getName());
            return Response.ok().build();
        });
    }

    /**
     * Returns the file names of the templates in a folder, sorted.
     *
     * @param type documents or letterheads
     * @param folder folder path, default "/"
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/files")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Returns the file names of the templates in a folder, sorted")
    public Response getFiles(@PathParam("type") String type, @QueryParam("folder") String folder) {
        return run(() -> {
            SystemManagementLocal system = system();
            GenericNode node = requireFolder(system, typeOf(type), folder);
            return Response.ok(files(system, typeOf(type), node)).build();
        });
    }

    /**
     * Creates a template.
     *
     * With copyOf it is a copy of an existing template, with base64content an uploaded file, and
     * otherwise a copy of the server's master template for .odt or .ods.
     *
     * @param type documents or letterheads
     * @param request folder, name and optionally copyOf/copyFromFolder or base64content
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     * @response 409 The name is already in use
     */
    @Override
    @POST
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/files")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Creates a template")
    public Response addFile(@PathParam("type") String type, RestfulTemplateFileV8 request) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode folder = requireFolder(system, t, request.getFolder());
            String name = requireName(request.getName());
            if (files(system, t, folder).contains(name)) {
                return conflict(name);
            }
            if (!isEmpty(request.getCopyOf())) {
                GenericNode source = isEmpty(request.getCopyFromFolder()) ? folder : requireFolder(system, t, request.getCopyFromFolder());
                requireFile(system, t, source, request.getCopyOf());
                system.addTemplate(t, folder, name, system.getTemplateData(t, source, request.getCopyOf()));
            } else if (!isEmpty(request.getBase64content())) {
                system.addTemplate(t, folder, name, decode(request.getBase64content()));
            } else {
                addFromMaster(system, t, folder, name);
            }
            return Response.ok().build();
        });
    }

    /**
     * Renames a template and/or moves it to another folder.
     *
     * @param type documents or letterheads
     * @param request folder and name of the template, newName and optionally newFolder
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     * @response 409 The name is already in use
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/files")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Renames a template and/or moves it to another folder")
    public Response renameFile(@PathParam("type") String type, RestfulTemplateFileV8 request) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode folder = requireFolder(system, t, request.getFolder());
            String name = requireFile(system, t, folder, request.getName());
            String newName = isEmpty(request.getNewName()) ? name : requireName(request.getNewName());
            GenericNode target = isEmpty(request.getNewFolder()) ? folder : requireFolder(system, t, request.getNewFolder());
            boolean move = !pathOf(target).equals(pathOf(folder));
            if (!move && newName.equals(name)) {
                return Response.ok().build();
            }
            // the service would silently replace an existing template
            if (files(system, t, target).contains(newName)) {
                return conflict(newName);
            }
            if (move) {
                system.addTemplate(t, target, newName, system.getTemplateData(t, folder, name));
                requireSuccess(system.deleteTemplate(t, folder, name), name);
            } else {
                system.renameTemplate(t, folder, name, newName);
            }
            return Response.ok().build();
        });
    }

    /**
     * Deletes a template.
     *
     * @param type documents or letterheads
     * @param folder folder path
     * @param name file name
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @DELETE
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/files")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Deletes a template")
    public Response deleteFile(@PathParam("type") String type, @QueryParam("folder") String folder, @QueryParam("name") String name) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode node = requireFolder(system, t, folder);
            requireFile(system, t, node, name);
            requireSuccess(system.deleteTemplate(t, node, name), name);
            return Response.ok().build();
        });
    }

    /**
     * Returns the Base64-encoded content of a template (fileName, base64content).
     *
     * @param type documents or letterheads
     * @param folder folder path
     * @param name file name
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/content")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Returns the Base64-encoded content of a template")
    public Response getContent(@PathParam("type") String type, @QueryParam("folder") String folder, @QueryParam("name") String name) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode node = requireFolder(system, t, folder);
            requireFile(system, t, node, name);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("fileName", name);
            out.put("base64content", Base64.getEncoder().encodeToString(system.getTemplateData(t, node, name)));
            return Response.ok(out).build();
        });
    }

    /**
     * Replaces the content of an existing template.
     *
     * @param type documents or letterheads
     * @param request folder, name and base64content
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @PUT
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/content")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Replaces the content of an existing template")
    public Response updateContent(@PathParam("type") String type, RestfulTemplateFileV8 request) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode node = requireFolder(system, t, request.getFolder());
            requireFile(system, t, node, request.getName());
            system.setTemplateData(t, node, request.getName(), decode(request.getBase64content()));
            return Response.ok().build();
        });
    }

    /**
     * Returns a preview of a template.
     *
     * The preview is a PDF (kind "pdf", base64content) if the server can convert it, otherwise the
     * extracted text (kind "text", text).
     *
     * @param type documents or letterheads
     * @param folder folder path
     * @param name file name
     *
     * @response 400 Invalid type, folder or name
     * @response 401 User not authorized
     * @response 403 User not authenticated
     * @response 404 Folder or file does not exist
     */
    @Override
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=utf-8")
    @Path("/preview")
    @RolesAllowed({"loginRole"})
    @ApiOperation(value = "Returns a preview of a template")
    public Response getPreview(@PathParam("type") String type, @QueryParam("folder") String folder, @QueryParam("name") String name) {
        return run(() -> {
            int t = typeOf(type);
            SystemManagementLocal system = system();
            GenericNode node = requireFolder(system, t, folder);
            requireFile(system, t, node, name);
            DocumentPreview preview = system.getTemplatePreview(t, node, name);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("fileName", name);
            if (preview.getBytes() != null) {
                out.put("kind", "pdf");
                out.put("base64content", Base64.getEncoder().encodeToString(preview.getBytes()));
            } else {
                out.put("kind", "text");
                out.put("text", preview.getText() == null ? "" : preview.getText());
            }
            return Response.ok(out).build();
        });
    }

    private static Response run(Callable<Response> operation) {
        try {
            return operation.call();
        } catch (Exception ex) {
            if (RestErrorResponses.statusFor(ex) >= 500) {
                log.error("template operation failed", ex);
            }
            return RestErrorResponses.fromException(ex);
        }
    }

    private static SystemManagementLocal system() throws Exception {
        return (SystemManagementLocal) new InitialContext().lookup(LOOKUP_SYSMAN);
    }

    private static int typeOf(String type) throws InvalidRequestException {
        if ("documents".equals(type)) {
            return SystemManagementLocal.TEMPLATE_TYPE_BODY;
        } else if ("letterheads".equals(type)) {
            return SystemManagementLocal.TEMPLATE_TYPE_HEAD;
        }
        throw new InvalidRequestException("Unbekannte Vorlagenart: " + type);
    }

    private static int folderTypeOf(String type) throws InvalidRequestException {
        int t = typeOf(type);
        if (t != SystemManagementLocal.TEMPLATE_TYPE_BODY) {
            throw new InvalidRequestException("Briefköpfe haben keine Ordner");
        }
        return t;
    }

    private static List<String> folderPaths(SystemManagementLocal system, int type) throws Exception {
        List<String> paths = new ArrayList<>();
        collectPaths(system.getAllTemplatesTree(type), paths);
        return paths;
    }

    private static void collectPaths(GenericNode node, List<String> paths) {
        paths.add(pathOf(node));
        for (GenericNode child : node.getChildren()) {
            collectPaths(child, paths);
        }
    }

    /** Path of a folder from the top level, always with "/" as separator. */
    private static String pathOf(GenericNode node) {
        if (node.getParent() == null) {
            return "/";
        }
        return pathOf(node.getParent(), node.getName());
    }

    private static String pathOf(GenericNode parent, String name) {
        String prefix = pathOf(parent);
        return prefix.endsWith("/") ? prefix + name : prefix + "/" + name;
    }

    /** The node of an existing folder; the services derive the directory from the node's ancestors. */
    private static GenericNode requireFolder(SystemManagementLocal system, int type, String path) throws Exception {
        GenericNode node = new GenericNode("/", null, "/");
        for (String part : (path == null ? "" : path).split("/")) {
            if (!part.isEmpty()) {
                node = new GenericNode(part, node, requireName(part));
            }
        }
        if (!folderPaths(system, type).contains(pathOf(node))) {
            throw new ResourceNotFoundException("Ordner " + path + " existiert nicht");
        }
        return node;
    }

    private static GenericNode requireSubFolder(SystemManagementLocal system, int type, String path) throws Exception {
        GenericNode node = requireFolder(system, type, path);
        if (node.getParent() == null) {
            throw new InvalidRequestException("Die oberste Ebene kann nicht geändert werden");
        }
        return node;
    }

    private static List<String> files(SystemManagementLocal system, int type, GenericNode folder) throws Exception {
        return system.getTemplatesByPath(type, pathOf(folder));
    }

    private static String requireFile(SystemManagementLocal system, int type, GenericNode folder, String name) throws Exception {
        if (!files(system, type, folder).contains(name)) {
            throw new ResourceNotFoundException("Vorlage " + name + " existiert nicht");
        }
        return name;
    }

    /** Names starting with a dot are hidden files, which the template lists leave out. */
    private static String requireName(String name) throws InvalidRequestException {
        if (!ServerFileUtils.isSimpleName(name) || name.trim().isEmpty() || name.startsWith(".")) {
            throw new InvalidRequestException("Ungültiger Datei- oder Ordnername: " + name);
        }
        return name;
    }

    private static void requireSuccess(boolean success, String name) throws Exception {
        if (!success) {
            throw new Exception("Änderung an " + name + " wurde nicht ausgeführt");
        }
    }

    private static void addFromMaster(SystemManagementLocal system, int type, GenericNode folder, String name) throws Exception {
        String master;
        if (name.toLowerCase().endsWith(".odt")) {
            master = MASTER_TEXT;
        } else if (name.toLowerCase().endsWith(".ods") && type == SystemManagementLocal.TEMPLATE_TYPE_BODY) {
            master = MASTER_SPREADSHEET;
        } else {
            throw new InvalidRequestException("Für " + name + " gibt es keine Mastervorlage");
        }
        try {
            system.addFromMasterTemplate(type, name, master, folder);
        } catch (FileNotFoundException ex) {
            log.warn("master template " + master + " is missing on this server", ex);
            throw new ResourceNotFoundException("Mastervorlage " + master + " ist auf dem Server nicht vorhanden");
        }
    }

    private static byte[] decode(String base64) throws InvalidRequestException {
        byte[] content;
        try {
            content = Base64.getMimeDecoder().decode(base64 == null ? "" : base64);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Ungültiger Dateiinhalt");
        }
        if (content.length == 0) {
            throw new InvalidRequestException("Die Datei ist leer");
        }
        return content;
    }

    private static Response conflict(String name) {
        int status = Response.Status.CONFLICT.getStatusCode();
        return Response.status(status)
                .entity(RestErrorResponses.body(status, new Exception(name + " existiert bereits")))
                .type(MediaType.APPLICATION_JSON + ";charset=utf-8")
                .build();
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}
