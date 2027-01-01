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

import java.io.Serializable;
import javax.persistence.Basic;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

/**
 * A selectable value of a list tag.
 */
@Entity
@Table(name = "tag_definition_values")
public class TagDefinitionValue implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Basic(optional = false)
    @Column(name = "id")
    private String id;

    @JoinColumn(name = "definition_id", referencedColumnName = "id")
    @ManyToOne
    private TagDefinition definition;

    @Column(name = "value")
    private String value;

    @Column(name = "color")
    private Integer color;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public TagDefinition getDefinition() {
        return definition;
    }

    public void setDefinition(TagDefinition definition) {
        this.definition = definition;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    /**
     * @return the color as RGB value, null for none
     */
    public Integer getColor() {
        return color;
    }

    public void setColor(Integer color) {
        this.color = color;
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        return object instanceof TagDefinitionValue && this.id != null && this.id.equals(((TagDefinitionValue) object).id);
    }

    @Override
    public String toString() {
        return this.value;
    }
}
