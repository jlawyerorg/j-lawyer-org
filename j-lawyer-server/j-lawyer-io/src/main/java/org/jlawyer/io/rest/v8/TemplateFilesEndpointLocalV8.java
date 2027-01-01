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

import javax.ejb.Local;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.v8.pojo.RestfulTemplateFileV8;

/** Local interface of {@link TemplateFilesEndpointV8}. */
@Local
public interface TemplateFilesEndpointLocalV8 {

    Response getFolders(String type);

    Response addFolder(String type, RestfulTemplateFileV8 request);

    Response renameFolder(String type, RestfulTemplateFileV8 request);

    Response deleteFolder(String type, String folder);

    Response getFiles(String type, String folder);

    Response addFile(String type, RestfulTemplateFileV8 request);

    Response renameFile(String type, RestfulTemplateFileV8 request);

    Response deleteFile(String type, String folder, String name);

    Response getContent(String type, String folder, String name);

    Response updateContent(String type, RestfulTemplateFileV8 request);

    Response getPreview(String type, String folder, String name);

}
