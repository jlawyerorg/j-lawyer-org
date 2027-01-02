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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author jens
 */
@Stateless
public class InstantMessageFacade extends AbstractFacade<InstantMessage> implements InstantMessageFacadeLocal {

    @PersistenceContext(unitName = "j-lawyer-server-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public InstantMessageFacade() {
        super(InstantMessage.class);
    }
    
    @Override
    public List<InstantMessage> findByCaseContext(ArchiveFileBean caseContext) {
        
        return (List<InstantMessage>) em.createNamedQuery("InstantMessage.findByCaseContext").setParameter("caseContext", caseContext).getResultList();
        
    }
    
    @Override
    public List<InstantMessage> findByDocumentContext(ArchiveFileDocumentsBean documentContext) {
        
        return (List<InstantMessage>) em.createNamedQuery("InstantMessage.findByDocumentContext").setParameter("documentContext", documentContext).getResultList();
        
    }
    
    @Override
    public List<InstantMessage> findSince(Date since) {
        
        return (List<InstantMessage>) em.createNamedQuery("InstantMessage.findSince").setParameter("since", since).getResultList();
        
    }
    
    @Override
    public List<InstantMessage> findSentWithOpenMentions(String sender, Date since) {

        return (List<InstantMessage>) em.createNamedQuery("InstantMessage.findSentWithOpenMentions").setParameter("sender", sender).setParameter("since", since).getResultList();

    }

    @Override
    public Map<String, Integer> countByDocumentForCase(ArchiveFileBean caseContext) {
        
        HashMap<String, Integer> counts = new HashMap<>();
        List<Object[]> rows = em.createNamedQuery("InstantMessage.countByDocumentForCase").setParameter("caseContext", caseContext).getResultList();
        for (Object[] row : rows) {
            counts.put((String) row[0], ((Number) row[1]).intValue());
        }
        return counts;
        
    }
    
}
