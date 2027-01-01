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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.persistence.Basic;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.NamedQueries;
import javax.persistence.NamedQuery;
import javax.persistence.OneToMany;
import javax.persistence.Table;

/**
 * Definition of a tag that can be assigned to cases, documents or contacts: either a simple tag,
 * which is set or not, or a list tag, which is set with one of its values. Assigned tags refer to
 * the definition by name.
 */
@Entity
@Table(name = "tag_definitions")
@NamedQueries({
    @NamedQuery(name = "TagDefinition.findByEntityType", query = "SELECT t FROM TagDefinition t WHERE t.entityType = :entityType")})
public class TagDefinition implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String ENTITY_CASE = "case";
    public static final String ENTITY_DOCUMENT = "document";
    public static final String ENTITY_ADDRESS = "address";

    /**
     * The order in which tags are displayed: list tags before simple tags, each by sort value,
     * equal sort values by name.
     */
    public static final Comparator<TagDefinition> DISPLAY_ORDER = Comparator
            .comparing((TagDefinition t) -> !t.isListTag())
            .thenComparingInt(TagDefinition::getSortValue)
            .thenComparing(TagDefinition::getName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(TagDefinition::getName);

    @Id
    @Basic(optional = false)
    @Column(name = "id")
    private String id;

    @Column(name = "entity_type")
    private String entityType;

    @Column(name = "name")
    private String name;

    @Column(name = "list_tag")
    private boolean listTag;

    @Column(name = "sort_value")
    private int sortValue;

    @Column(name = "color")
    private Integer color;

    @OneToMany(cascade = CascadeType.REMOVE, mappedBy = "definition", fetch = FetchType.EAGER)
    private List<TagDefinitionValue> values = new ArrayList<>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    /**
     * @return one of the ENTITY_ constants
     */
    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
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

    public int getSortValue() {
        return sortValue;
    }

    public void setSortValue(int sortValue) {
        this.sortValue = sortValue;
    }

    /**
     * @return the color of a simple tag as RGB value, null for none; always null for list tags,
     * whose values have colors
     */
    public Integer getColor() {
        return color;
    }

    public void setColor(Integer color) {
        this.color = color;
    }

    /**
     * @return the values of a list tag in no particular order, see {@link #getSortedValues()}
     */
    public List<TagDefinitionValue> getValues() {
        return values;
    }

    public void setValues(List<TagDefinitionValue> values) {
        this.values = values;
    }

    /**
     * @return the values of a list tag, sorted alphabetically ignoring case
     */
    public List<TagDefinitionValue> getSortedValues() {
        List<TagDefinitionValue> sorted = new ArrayList<>();
        if (this.values != null) {
            sorted.addAll(this.values);
        }
        sorted.sort(Comparator.comparing(TagDefinitionValue::getValue, String.CASE_INSENSITIVE_ORDER).thenComparing(TagDefinitionValue::getValue));
        return sorted;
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
        return object instanceof TagDefinition && this.id != null && this.id.equals(((TagDefinition) object).id);
    }

    @Override
    public String toString() {
        return this.name;
    }
}
