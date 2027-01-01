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
package com.jdimension.jlawyer.ui.tagging;

import com.jdimension.jlawyer.client.utils.StringUtils;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tags defined for cases, documents or contacts, in the order in which they are displayed:
 * list tags and simple tags each by sort value, then name.
 */
public final class ConfiguredTags {

    private final Map<String, TagDefinition> listTags = new LinkedHashMap<>();
    private final Map<String, TagDefinition> simpleTags = new LinkedHashMap<>();

    /**
     * @param definitions the definitions of one entity type, null for none
     */
    public ConfiguredTags(Collection<TagDefinition> definitions) {
        if (definitions != null) {
            List<TagDefinition> sorted = new ArrayList<>(definitions);
            sorted.sort(TagDefinition.DISPLAY_ORDER);
            for (TagDefinition t : sorted) {
                (t.isListTag() ? this.listTags : this.simpleTags).put(t.getName(), t);
            }
        }
    }

    /**
     * @return the names of the list tags in display order
     */
    public Set<String> getListTagNames() {
        return new LinkedHashSet<>(this.listTags.keySet());
    }

    /**
     * @return the names of the simple tags in display order
     */
    public List<String> getSimpleTagNames() {
        return new ArrayList<>(this.simpleTags.keySet());
    }

    /**
     * @param assigned names of assigned tags, list tags among them are ignored
     * @return the names of the simple tags in display order, followed by the assigned tags without a
     * definition by name
     */
    public List<String> getSimpleTagNames(Collection<String> assigned) {
        List<String> undefined = new ArrayList<>();
        for (String name : assigned) {
            if (!this.simpleTags.containsKey(name) && !this.listTags.containsKey(name) && !undefined.contains(name)) {
                undefined.add(name);
            }
        }
        StringUtils.sortIgnoreCase(undefined);
        List<String> names = this.getSimpleTagNames();
        names.addAll(undefined);
        return names;
    }

    /**
     * @param listTagName name of a list tag
     * @return its values, sorted alphabetically; empty if there is no such list tag
     */
    public List<String> getValues(String listTagName) {
        List<String> values = new ArrayList<>();
        TagDefinition t = this.listTags.get(listTagName);
        if (t != null) {
            for (TagDefinitionValue v : t.getSortedValues()) {
                values.add(v.getValue());
            }
        }
        return values;
    }

    /**
     * @param tags names of tags, list tags among them are ignored
     * @return the tags and all values of the list tags as "name: value", sorted alphabetically
     */
    public List<String> getFilterEntries(Collection<String> tags) {
        List<String> entries = new ArrayList<>();
        for (String name : this.listTags.keySet()) {
            for (String value : this.getValues(name)) {
                entries.add(name + ": " + value);
            }
        }
        if (tags != null) {
            for (String t : tags) {
                if (!this.listTags.containsKey(t) && !entries.contains(t)) {
                    entries.add(t);
                }
            }
        }
        StringUtils.sortIgnoreCase(entries);
        return entries;
    }

    /**
     * @param name name of a tag
     * @param dateSet when the tag was set, may be null
     * @return a button for the simple tag in its color
     */
    public TagToggleButton createSimpleTag(String name, Date dateSet) {
        TagToggleButton tb = new TagToggleButton(name, dateSet);
        TagDefinition t = this.simpleTags.get(name);
        if (t != null && t.getColor() != null) {
            tb.setTagColor(new Color(t.getColor()));
        }
        return tb;
    }

    /**
     * @param name name of a list tag
     * @return a selection for the values of the list tag in their colors
     */
    public MultiValueTag createListTag(String name) {
        MultiValueTag mvTag = new MultiValueTag(name, this.getValues(name).toArray(new String[0]));
        Map<String, Color> colors = new HashMap<>();
        TagDefinition t = this.listTags.get(name);
        if (t != null) {
            for (TagDefinitionValue v : t.getValues()) {
                if (v.getColor() != null) {
                    colors.put(v.getValue(), new Color(v.getColor()));
                }
            }
        }
        mvTag.setValueColors(colors);
        return mvTag;
    }
}
