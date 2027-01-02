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
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.NoResultException;
import javax.persistence.PersistenceContext;

/**
 *
 * @author jens
 */
@Stateless
public class ArchiveFileBeanFacade extends AbstractFacade<ArchiveFileBean> implements ArchiveFileBeanFacadeLocal {
    @PersistenceContext(unitName = "j-lawyer-server-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public ArchiveFileBeanFacade() {
        super(ArchiveFileBean.class);
    }
    
    @Override
    public List<ArchiveFileBean> findByFileNumber(String fileNumber) {
        return (List<ArchiveFileBean>)em.createNamedQuery("ArchiveFileBean.findByFileNumber").setParameter("fileNumber", fileNumber).getResultList();
    }
    
    @Override
    public List<ArchiveFileBean> findLastChanged(int limit) {
        return (List<ArchiveFileBean>)em.createNamedQuery("ArchiveFileBean.findAllSortedByChangeDate").setMaxResults(limit).getResultList();
    }
    
    @Override
    public List<ArchiveFileBean> findLastChangedNonArchived(int limit) {
        return (List<ArchiveFileBean>)em.createNamedQuery("ArchiveFileBean.findNonArchivedSortedByChangeDate").setMaxResults(limit).getResultList();
    }
    
    @Override
    public List<ArchiveFileBean> findByGroup(Group g) {
        return (List<ArchiveFileBean>)em.createNamedQuery("ArchiveFileBean.findByGroup").setParameter("group", g).getResultList();
    }
    
    @Override
    public ArchiveFileBean findByExternalId(String externalId) {
        try {
            return (ArchiveFileBean) em.createNamedQuery("ArchiveFileBean.findByExternalId").setParameter("externalId", externalId).getSingleResult();
        } catch (NoResultException nre) {
            return null;
        }
    }

    @Override
    public List<ArchiveFileBean> findOverviewPage(Collection<String> groupIds, String search, Boolean archived, Collection<String> responsible, int offset, int limit) {
        javax.persistence.TypedQuery<ArchiveFileBean> q = em.createQuery(
                overviewJpql("SELECT a", search, archived, responsible) + " ORDER BY a.dateChanged DESC", ArchiveFileBean.class);
        applyOverviewParameters(q, groupIds, search, archived, responsible);
        q.setFirstResult(Math.max(0, offset));
        q.setMaxResults(limit <= 0 ? 50 : Math.min(limit, 200));
        return q.getResultList();
    }

    @Override
    public long countOverview(Collection<String> groupIds, String search, Boolean archived, Collection<String> responsible) {
        javax.persistence.TypedQuery<Long> q = em.createQuery(
                overviewJpql("SELECT COUNT(a)", search, archived, responsible), Long.class);
        applyOverviewParameters(q, groupIds, search, archived, responsible);
        return q.getSingleResult();
    }

    /** Builds the shared WHERE clause for the overview page/count queries. */
    private static String overviewJpql(String select, String search, Boolean archived, Collection<String> responsible) {
        StringBuilder jpql = new StringBuilder(select).append(" FROM ArchiveFileBean a LEFT JOIN a.group grp WHERE ")
                .append(com.jdimension.jlawyer.server.utils.SecurityUtils.caseVisibilityJpql("a", "grp"));
        if (archived != null) {
            jpql.append(" AND a.archived = :archived");
        }
        if (responsible != null && !responsible.isEmpty()) {
            jpql.append(" AND (a.lawyer IN (:responsible) OR a.assistant IN (:responsible))");
        }
        if (search != null && !search.trim().isEmpty()) {
            jpql.append(" AND (LOWER(a.name) LIKE :q OR LOWER(a.fileNumberMain) LIKE :q")
                .append(" OR LOWER(a.fileNumberExtension) LIKE :q OR LOWER(a.reason) LIKE :q")
                .append(" OR LOWER(a.subjectField) LIKE :q OR LOWER(a.lawyer) LIKE :q)");
        }
        return jpql.toString();
    }

    private static void applyOverviewParameters(javax.persistence.TypedQuery<?> q, Collection<String> groupIds, String search, Boolean archived, Collection<String> responsible) {
        q.setParameter("groupIds", com.jdimension.jlawyer.server.utils.SecurityUtils.groupIdsParameter(groupIds));
        if (archived != null) {
            q.setParameter("archived", archived);
        }
        if (responsible != null && !responsible.isEmpty()) {
            q.setParameter("responsible", responsible);
        }
        if (search != null && !search.trim().isEmpty()) {
            q.setParameter("q", "%" + search.trim().toLowerCase() + "%");
        }
    }

}
