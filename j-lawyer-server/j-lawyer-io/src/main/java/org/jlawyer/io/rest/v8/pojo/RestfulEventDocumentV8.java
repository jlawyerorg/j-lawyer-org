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
package org.jlawyer.io.rest.v8.pojo;

import com.jdimension.jlawyer.services.CalendarDocumentLinkDTO;

/**
 * A document linked to a calendar entry. Only identifying metadata, never the content. Dates are
 * epoch milliseconds (UTC).
 *
 * @author jens
 */
public class RestfulEventDocumentV8 {

    private String id;
    private String name;
    private String folderId;
    private String folderName;
    private String linkedBy;
    private Long linkedDate;

    public RestfulEventDocumentV8() {
    }

    /**
     * Maps a link projection to the REST representation.
     *
     * @param l the link
     * @return the REST representation
     */
    public static RestfulEventDocumentV8 fromLink(CalendarDocumentLinkDTO l) {
        RestfulEventDocumentV8 d = new RestfulEventDocumentV8();
        d.setId(l.getDocumentId());
        d.setName(l.getName());
        d.setFolderId(l.getFolderId());
        d.setFolderName(l.getFolderName());
        d.setLinkedBy(l.getLinkedBy());
        d.setLinkedDate(l.getLinkedDate() == null ? null : l.getLinkedDate().getTime());
        return d;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFolderId() {
        return folderId;
    }

    public void setFolderId(String folderId) {
        this.folderId = folderId;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
    }

    public String getLinkedBy() {
        return linkedBy;
    }

    public void setLinkedBy(String linkedBy) {
        this.linkedBy = linkedBy;
    }

    public Long getLinkedDate() {
        return linkedDate;
    }

    public void setLinkedDate(Long linkedDate) {
        this.linkedDate = linkedDate;
    }
}
