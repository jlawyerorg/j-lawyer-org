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
package com.jdimension.jlawyer.ai.tools;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import java.util.List;

/**
 * Validates and lists tags for the assistant tools.
 */
class TagToolSupport {

    private TagToolSupport() {
    }

    /**
     * @param tagName the tag to set or remove
     * @param tagValue the value of a list tag, null or blank for none
     * @param definitions the tag definitions of the entity type
     * @return the error result, or null if the tag is valid
     */
    static String validate(String tagName, String tagValue, List<TagDefinition> definitions) {
        boolean hasValue = tagValue != null && !tagValue.trim().isEmpty();
        for (TagDefinition t : definitions) {
            if (!tagName.equals(t.getName())) {
                continue;
            }
            String quotedName = "'" + ToolJson.escapeJson(tagName) + "'";
            if (!t.isListTag()) {
                return hasValue ? "{\"error\": \"Etikett " + quotedName
                        + " ist ein einfaches Etikett und akzeptiert keinen Wert (tagValue). tagValue weglassen oder null setzen.\"}" : null;
            }
            if (!hasValue) {
                return "{\"error\": \"Etikett " + quotedName + " ist ein Mehrwert-Etikett und benötigt einen tagValue.\", \"allowedValues\": "
                        + valuesJson(t) + "}";
            }
            for (TagDefinitionValue v : t.getValues()) {
                if (tagValue.trim().equals(v.getValue())) {
                    return null;
                }
            }
            return "{\"error\": \"Wert '" + ToolJson.escapeJson(tagValue.trim()) + "' ist nicht erlaubt für Etikett " + quotedName
                    + ".\", \"allowedValues\": " + valuesJson(t) + "}";
        }
        return "{\"error\": \"Etikett '" + ToolJson.escapeJson(tagName) + "' existiert nicht.\", \"availableTags\": " + listJson(definitions) + "}";
    }

    /**
     * @param definitions the tag definitions of an entity type
     * @return the names of the simple tags, and the names and values of the list tags
     */
    static String listJson(List<TagDefinition> definitions) {
        StringBuilder simpleTags = new StringBuilder();
        StringBuilder listTags = new StringBuilder();
        for (TagDefinition t : definitions) {
            StringBuilder target = t.isListTag() ? listTags : simpleTags;
            if (target.length() > 0) {
                target.append(", ");
            }
            String name = "\"" + ToolJson.escapeJson(t.getName()) + "\"";
            if (t.isListTag()) {
                target.append("{\"name\": ").append(name).append(", \"values\": ").append(valuesJson(t)).append("}");
            } else {
                target.append(name);
            }
        }
        return "{\"booleanTags\": [" + simpleTags + "], \"multiValueTags\": [" + listTags + "]}";
    }

    private static String valuesJson(TagDefinition definition) {
        StringBuilder sb = new StringBuilder("[");
        for (TagDefinitionValue v : definition.getSortedValues()) {
            if (sb.length() > 1) {
                sb.append(", ");
            }
            sb.append("\"").append(ToolJson.escapeJson(v.getValue())).append("\"");
        }
        return sb.append("]").toString();
    }
}
