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
package org.jlawyer.io.rest.v8.pojo;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.services.InvalidRequestException;
import java.util.ArrayList;
import java.util.List;

/**
 * Definition of a tag (Etikett): either a simple tag, which is set or not, or a list tag
 * (Listenetikett), which is set with one of its values.
 */
public class RestfulTagDefinitionV8 {

    private String id = null;
    /** Unique per entity type, across simple and list tags — required. */
    private String name = null;
    /** True for a list tag; can not be changed after creation. */
    private boolean listTag = false;
    /** Position among the tags of the same kind; list tags are always shown before simple tags. */
    private Integer sortValue = null;
    /** Color of a simple tag as #rrggbb, null for none; the values of a list tag have their own. */
    private String color = null;
    /** The values of a list tag, sorted alphabetically; ignored when creating or changing a tag. */
    private List<RestfulTagValueV8> values = new ArrayList<>();

    public static RestfulTagDefinitionV8 fromTagDefinition(TagDefinition t) {
        RestfulTagDefinitionV8 result = new RestfulTagDefinitionV8();
        result.setId(t.getId());
        result.setName(t.getName());
        result.setListTag(t.isListTag());
        result.setSortValue(t.getSortValue());
        result.setColor(formatColor(t.getColor()));
        for (TagDefinitionValue v : t.getSortedValues()) {
            result.getValues().add(RestfulTagValueV8.fromTagDefinitionValue(v));
        }
        return result;
    }

    public static String formatColor(Integer color) {
        return color == null ? null : String.format("#%06x", color & 0xffffff);
    }

    /**
     * @param color a color as #rrggbb, null or blank for none
     * @return the RGB value, or null for none
     * @throws InvalidRequestException if the color has another format
     */
    public static Integer parseColor(String color) throws InvalidRequestException {
        if (color == null || color.trim().isEmpty()) {
            return null;
        }
        if (!color.trim().matches("#[0-9a-fA-F]{6}")) {
            throw new InvalidRequestException("Ungültige Farbe: " + color + ". Erwartet wird #rrggbb.");
        }
        return Integer.valueOf(color.trim().substring(1), 16);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isListTag() {
        return listTag;
    }

    public void setListTag(boolean listTag) {
        this.listTag = listTag;
    }

    public Integer getSortValue() {
        return sortValue;
    }

    public void setSortValue(Integer sortValue) {
        this.sortValue = sortValue;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public List<RestfulTagValueV8> getValues() {
        return values;
    }

    public void setValues(List<RestfulTagValueV8> values) {
        this.values = values;
    }
}
