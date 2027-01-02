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

/** Request body of {@code POST /v8/pdf/documents/{id}/split}. */
public class RestfulPdfSplitV8 {

    /** Numbers of the pages after which to split, starting at 1. */
    private List<Integer> splitAfter;
    /** Base name of the parts, which get "_Teil1.pdf" etc. appended; empty for the name of the document. */
    private String fileName;

    public List<Integer> getSplitAfter() { return splitAfter; }
    public void setSplitAfter(List<Integer> splitAfter) { this.splitAfter = splitAfter; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
}
