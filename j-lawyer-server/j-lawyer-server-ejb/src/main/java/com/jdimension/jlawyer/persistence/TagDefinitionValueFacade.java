/*
 * Copyright (C) j-lawyer.org
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.persistence;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class TagDefinitionValueFacade extends AbstractFacade<TagDefinitionValue> implements TagDefinitionValueFacadeLocal {

    @PersistenceContext(unitName = "j-lawyer-server-ejbPU")
    private EntityManager em;

    public TagDefinitionValueFacade() {
        super(TagDefinitionValue.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }
}
