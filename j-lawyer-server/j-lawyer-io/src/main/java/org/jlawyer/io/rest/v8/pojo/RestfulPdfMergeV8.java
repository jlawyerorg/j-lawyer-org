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

import java.util.List;

/** Request body of {@code POST /v8/pdf/merge}. */
public class RestfulPdfMergeV8 {

    /** Documents of one case in the order of the result. */
    private List<String> documentIds;
    /** Name of the new document. */
    private String fileName;
    private boolean tableOfContents;
    private boolean pageNumbers;

    public List<String> getDocumentIds() { return documentIds; }
    public void setDocumentIds(List<String> documentIds) { this.documentIds = documentIds; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public boolean isTableOfContents() { return tableOfContents; }
    public void setTableOfContents(boolean tableOfContents) { this.tableOfContents = tableOfContents; }
    public boolean isPageNumbers() { return pageNumbers; }
    public void setPageNumbers(boolean pageNumbers) { this.pageNumbers = pageNumbers; }
}
