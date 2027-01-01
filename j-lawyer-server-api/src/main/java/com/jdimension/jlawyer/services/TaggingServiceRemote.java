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
import javax.ejb.Remote;

/**
 * Maintains the definitions of the tags that can be assigned to cases, documents and contacts.
 */
@Remote
public interface TaggingServiceRemote {

    /**
     * Returns the tag definitions of an entity type in display order: list tags first, then simple
     * tags, each in the order set with {@link #moveTagDefinition}.
     *
     * @param entityType one of the ENTITY_ constants of {@link TagDefinition}
     * @return the definitions including the values of list tags
     * @throws Exception if the entity type is unknown
     */
    List<TagDefinition> getTagDefinitions(String entityType) throws Exception;

    /**
     * Creates a tag and places it after all tags of its kind. Names are unique per entity type, across
     * simple and list tags and ignoring case.
     *
     * @param entityType one of the ENTITY_ constants of {@link TagDefinition}
     * @param name the name of the tag
     * @param listTag true for a list tag, false for a simple tag
     * @param color the color of a simple tag as RGB value, or null for none; ignored for list tags
     * @return the created definition
     * @throws Exception if the entity type is unknown, or the name is invalid or already in use
     */
    TagDefinition createTagDefinition(String entityType, String name, boolean listTag, Integer color) throws Exception;

    /**
     * Moves a tag one position up or down among the tags of its kind and entity type. The sort values
     * are maintained by this method only. Nothing happens if the tag is at the end already.
     *
     * @param definitionId the ID of the definition
     * @param up true to move the tag towards the beginning, false to move it towards the end
     * @throws Exception if there is no such tag
     */
    void moveTagDefinition(String definitionId, boolean up) throws Exception;

    /**
     * Changes name and color of a tag. Entity type, kind, position and values are not changed.
     *
     * @param definition the changed definition, identified by its ID; without a name the current one is kept,
     * so that changing the color does not undo a rename made in the meantime
     * @param updateAssigned true to rename the tag wherever it is assigned as well, in the same
     * transaction; requires the role adminRole
     * @return the updated definition
     * @throws Exception if there is no such tag, or the name is invalid or already in use
     */
    TagDefinition updateTagDefinition(TagDefinition definition, boolean updateAssigned) throws Exception;

    /**
     * Deletes a tag and its values.
     *
     * @param definitionId the ID of the definition
     * @param updateAssigned true to remove the tag wherever it is assigned as well, in the same
     * transaction; requires the role adminRole
     * @throws Exception if there is no such tag
     */
    void removeTagDefinition(String definitionId, boolean updateAssigned) throws Exception;

    /**
     * Adds a value to a list tag.
     *
     * @param definitionId the ID of the list tag
     * @param value the value, unique within the tag ignoring case
     * @param color the color as RGB value, or null for none
     * @return the created value
     * @throws Exception if there is no such list tag, or the value is invalid or already exists
     */
    TagDefinitionValue addTagValue(String definitionId, String value, Integer color) throws Exception;

    /**
     * Changes the text and the color of a value of a list tag.
     *
     * @param value the changed value, identified by its ID; without a text the current one is kept
     * @param updateAssigned true to rename the value wherever it is assigned as well, in the same
     * transaction; requires the role adminRole
     * @return the updated value
     * @throws Exception if there is no such value, or the new text is invalid or already exists
     */
    TagDefinitionValue updateTagValue(TagDefinitionValue value, boolean updateAssigned) throws Exception;

    /**
     * Deletes a value of a list tag.
     *
     * @param valueId the ID of the value
     * @param updateAssigned true to remove the tag wherever it is assigned with this value as well,
     * in the same transaction; requires the role adminRole
     * @throws Exception if there is no such value
     */
    void removeTagValue(String valueId, boolean updateAssigned) throws Exception;
}
