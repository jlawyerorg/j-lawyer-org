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

import java.util.Collection;
import java.util.List;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface ArchiveFileBeanFacadeLocal {

    void create(ArchiveFileBean archiveFileBean);

    void edit(ArchiveFileBean archiveFileBean);

    void remove(ArchiveFileBean archiveFileBean);

    ArchiveFileBean find(Object id);

    List<ArchiveFileBean> findAll();

    List<ArchiveFileBean> findRange(int[] range);

    List<ArchiveFileBean> findByFileNumber(String fileNumber);
    
    List<ArchiveFileBean> findLastChanged(int limit);
    
    List<ArchiveFileBean> findLastChangedNonArchived(int limit);
    
    List<ArchiveFileBean> findByGroup(Group g);
    
    ArchiveFileBean findByExternalId(String externalId);

    int count();

    /**
     * Returns one page of the cases visible to members of {@code groupIds}, optionally filtered by
     * archived state and a case-insensitive search term (name, file number, reason, subject
     * field, lawyer), ordered by last change descending.
     *
     * @param groupIds   the caller's group ids; visibility as in SecurityUtils.getAllowedCasesForUser
     * @param search     search term, or {@code null}/blank for no text filter
     * @param archived   {@code true}/{@code false} to filter by archived state, or {@code null} for both
     * @param responsible only cases with one of these users as lawyer or assistant; {@code null}/empty for all
     * @param offset     0-based row offset
     * @param limit      page size (clamped to 1..200; ≤0 defaults to 50)
     */
    List<ArchiveFileBean> findOverviewPage(Collection<String> groupIds, String search, Boolean archived, Collection<String> responsible, int offset, int limit);

    /** Total number of cases matching {@link #findOverviewPage} (ignoring offset/limit). */
    long countOverview(Collection<String> groupIds, String search, Boolean archived, Collection<String> responsible);

}
