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

import com.jdimension.jlawyer.persistence.TagDefinitionValue;

/**
 * A selectable value of a list tag (Listenetikett).
 */
public class RestfulTagValueV8 {

    private String id = null;
    /** The text of the value, unique within the tag — required. */
    private String value = null;
    /** Color as #rrggbb, null for none. */
    private String color = null;

    public static RestfulTagValueV8 fromTagDefinitionValue(TagDefinitionValue v) {
        RestfulTagValueV8 result = new RestfulTagValueV8();
        result.setId(v.getId());
        result.setValue(v.getValue());
        result.setColor(RestfulTagDefinitionV8.formatColor(v.getColor()));
        return result;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }
}
