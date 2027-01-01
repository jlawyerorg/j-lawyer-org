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
import java.util.Map;

/**
 * Request body of {@code POST /v8/cases/documents/transfer}: documents to copy or move into a case.
 * {@code newFileNames} maps source document ids to file names; documents without an entry keep
 * their name. Without {@code targetFolderId} the documents go to the root folder.
 */
public class RestfulDocumentTransferV8 {

    private List<String> documentIds;
    private String targetCaseId;
    private String targetFolderId;
    private Map<String, String> newFileNames;
    private boolean move;

    public List<String> getDocumentIds() { return documentIds; }
    public void setDocumentIds(List<String> documentIds) { this.documentIds = documentIds; }
    public String getTargetCaseId() { return targetCaseId; }
    public void setTargetCaseId(String targetCaseId) { this.targetCaseId = targetCaseId; }
    public String getTargetFolderId() { return targetFolderId; }
    public void setTargetFolderId(String targetFolderId) { this.targetFolderId = targetFolderId; }
    public Map<String, String> getNewFileNames() { return newFileNames; }
    public void setNewFileNames(Map<String, String> newFileNames) { this.newFileNames = newFileNames; }
    public boolean isMove() { return move; }
    public void setMove(boolean move) { this.move = move; }
}
