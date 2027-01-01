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

import java.util.List;
import javax.ejb.Local;

@Local
public interface TagDefinitionFacadeLocal {

    void create(TagDefinition entity);

    void edit(TagDefinition entity);

    void remove(TagDefinition entity);

    TagDefinition find(Object id);

    /**
     * @param entityType one of the ENTITY_ constants of TagDefinition
     * @return the definitions in no particular order
     */
    List<TagDefinition> findByEntityType(String entityType);
}
