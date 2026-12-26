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
package com.jdimension.jlawyer.client.assistant;

/**
 * A case, contact or document that an AI tool created during a chat. The chat offers to navigate
 * to it.
 */
public class CreatedItem {

    public enum Kind {
        CASE, CONTACT, DOCUMENT
    }

    private final Kind kind;
    private final String id;
    private final String title;
    private final String subtitle;
    private final String caseFileNumber;

    /**
     * @param kind type of the item
     * @param id id of the case, contact or document
     * @param title what identifies the item for the user: file number, contact name or file name
     * @param subtitle additional description (name of the case, company), may be null
     * @param caseFileNumber file number of the case a document belongs to, may be null
     */
    public CreatedItem(Kind kind, String id, String title, String subtitle, String caseFileNumber) {
        this.kind = kind;
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.caseFileNumber = caseFileNumber;
    }

    public Kind getKind() {
        return kind;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getCaseFileNumber() {
        return caseFileNumber;
    }
}
