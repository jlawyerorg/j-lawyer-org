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
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import java.util.List;
import javax.ejb.Local;

/**
 * Local view of the tagging service, see TaggingServiceRemote.
 */
@Local
public interface TaggingServiceLocal {

    List<TagDefinition> getTagDefinitions(String entityType) throws Exception;

    TagDefinition createTagDefinition(String entityType, String name, boolean listTag, Integer color) throws Exception;

    void moveTagDefinition(String definitionId, boolean up) throws Exception;

    TagDefinition updateTagDefinition(TagDefinition definition, boolean updateAssigned) throws Exception;

    void removeTagDefinition(String definitionId, boolean updateAssigned) throws Exception;

    TagDefinitionValue addTagValue(String definitionId, String value, Integer color) throws Exception;

    TagDefinitionValue updateTagValue(TagDefinitionValue value, boolean updateAssigned) throws Exception;

    void removeTagValue(String valueId, boolean updateAssigned) throws Exception;

    /**
     * Creates a simple tag during a configuration import. Unlike createTagDefinition it is open to
     * system administrators, who may import configuration data without further roles.
     *
     * @param entityType one of the ENTITY_ constants of TagDefinition
     * @param name the name of the tag
     * @return the created definition
     * @throws Exception if the name is invalid or already in use
     */
    TagDefinition importTagDefinition(String entityType, String name) throws Exception;

    /**
     * Moves the values of a list tag to another list tag of the same entity type, along with the assigned
     * tags, and removes it. A value the target has already, ignoring case, is not added again; assigned
     * tags get the spelling of the target. Requires the role adminRole.
     *
     * @param sourceId ID of the list tag to remove
     * @param targetId ID of the list tag to keep
     * @throws Exception if one of them does not exist or the assigned tags can not be changed
     */
    void mergeListTags(String sourceId, String targetId) throws Exception;
}
