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
package com.jdimension.jlawyer.persistence;

import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface InstantMessageFacadeLocal {

    void create(InstantMessage instantMessage);

    void edit(InstantMessage instantMessage);

    void remove(InstantMessage instantMessage);

    InstantMessage find(Object id);

    List<InstantMessage> findAll();

    List<InstantMessage> findRange(int[] range);

    int count();
    
    List<InstantMessage> findByCaseContext(ArchiveFileBean caseContext);
    
    List<InstantMessage> findByDocumentContext(ArchiveFileDocumentsBean documentContext);
    
    List<InstantMessage> findSince(Date since);
    
    /** Messages of a sender with at least one mention that is not done yet, newest first. */
    List<InstantMessage> findSentWithOpenMentions(String sender, Date since);

    Map<String, Integer> countByDocumentForCase(ArchiveFileBean caseContext);
    
}
