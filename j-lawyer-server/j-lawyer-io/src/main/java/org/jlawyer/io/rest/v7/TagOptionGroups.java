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
package org.jlawyer.io.rest.v7;

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.services.InvalidRequestException;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.server.constants.OptionConstants;
import com.jdimension.jlawyer.services.TaggingServiceLocal;
import java.util.ArrayList;
import java.util.List;
import org.jlawyer.io.rest.v7.pojo.RestfulOptionV7;

/**
 * Presents tag definitions as the option groups they were stored in when the API v7 was designed:
 * simple tags as the options of one group per entity type, list tags as one group each with their
 * values as options. A list tag without values had no representation and is left out.
 */
class TagOptionGroups {

    private static final String[][] GROUPS = {
        {TagDefinition.ENTITY_CASE, OptionConstants.OPTIONGROUP_ARCHIVEFILETAGS, OptionConstants.OPTIONGROUP_ARCHIVEFILETAGS_MV_PREFIX},
        {TagDefinition.ENTITY_DOCUMENT, OptionConstants.OPTIONGROUP_DOCUMENTTAGS, OptionConstants.OPTIONGROUP_DOCUMENTTAGS_MV_PREFIX},
        {TagDefinition.ENTITY_ADDRESS, OptionConstants.OPTIONGROUP_ADDRESSTAGS, OptionConstants.OPTIONGROUP_ADDRESSTAGS_MV_PREFIX}
    };

    private final TaggingServiceLocal tagging;

    TagOptionGroups(TaggingServiceLocal tagging) {
        this.tagging = tagging;
    }

    /**
     * @return the names of all tag groups with at least one option
     */
    List<String> getGroupNames() throws Exception {
        List<String> names = new ArrayList<>();
        for (String[] g : GROUPS) {
            for (TagDefinition t : this.tagging.getTagDefinitions(g[0])) {
                if (t.isListTag()) {
                    if (!t.getValues().isEmpty()) {
                        names.add(g[2] + t.getName());
                    }
                } else if (!names.contains(g[1])) {
                    names.add(g[1]);
                }
            }
        }
        return names;
    }

    List<RestfulOptionV7> getOptions(String group) throws Exception {
        List<RestfulOptionV7> options = new ArrayList<>();
        String entityType = entityType(group);
        String listTagName = listTagName(group);
        if (listTagName == null) {
            for (TagDefinition t : this.tagging.getTagDefinitions(entityType)) {
                if (!t.isListTag()) {
                    options.add(option(t.getId(), group, t.getName()));
                }
            }
        } else {
            TagDefinition t = this.findListTag(entityType, listTagName);
            if (t != null) {
                for (TagDefinitionValue v : t.getSortedValues()) {
                    options.add(option(v.getId(), group, v.getValue()));
                }
            }
        }
        return options;
    }

    /**
     * Creates a simple tag, or a value of a list tag and with the first value the list tag.
     */
    RestfulOptionV7 create(String group, String value) throws Exception {
        String entityType = entityType(group);
        String listTagName = listTagName(group);
        if (listTagName == null) {
            TagDefinition created = this.tagging.createTagDefinition(entityType, value, false, null, null);
            return option(created.getId(), group, created.getName());
        }
        TagDefinitionValue created = this.addValue(entityType, listTagName, value);
        return option(created.getId(), group, created.getValue());
    }

    /**
     * Adds a value to a list tag and creates the list tag if it does not exist. An invalid value is
     * rejected before the list tag is created, because a checked exception does not roll back.
     */
    TagDefinitionValue addValue(String entityType, String listTagName, String value) throws Exception {
        TagDefinition t = this.findListTag(entityType, listTagName);
        if (t == null) {
            String invalid = value == null ? "Der Wert darf nicht leer sein." : ConfigurationEndpointV7.validateTagText(listTagName, value);
            if (invalid != null) {
                throw new InvalidRequestException(invalid);
            }
            t = this.tagging.createTagDefinition(entityType, listTagName, true, null, null);
        }
        return this.tagging.addTagValue(t.getId(), value, null);
    }

    /**
     * Removes a value of a list tag. In v7 a list tag only exists through its values, so the last one
     * takes the list tag with it.
     */
    void removeValue(String entityType, String listTagName, String valueId, boolean updateAssigned) throws Exception {
        this.tagging.removeTagValue(valueId, updateAssigned);
        TagDefinition t = this.findListTag(entityType, listTagName);
        if (t != null && t.getValues().isEmpty()) {
            this.tagging.removeTagDefinition(t.getId(), false);
        }
    }

    /**
     * Moves the values of a list tag that the target does not have yet and removes the list tag.
     */
    void mergeInto(TagDefinition source, TagDefinition target) throws Exception {
        for (TagDefinitionValue v : source.getSortedValues()) {
            if (target.getValues().stream().noneMatch(other -> other.getValue().equalsIgnoreCase(v.getValue()))) {
                this.tagging.addTagValue(target.getId(), v.getValue(), v.getColor());
            }
        }
        this.tagging.removeTagDefinition(source.getId(), false);
    }

    /**
     * Renames a simple tag or a value of a list tag without changing assigned tags.
     *
     * @param existing the option as returned by getOptions
     */
    RestfulOptionV7 rename(RestfulOptionV7 existing, String newValue) throws Exception {
        String entityType = entityType(existing.getOptionGroup());
        String listTagName = listTagName(existing.getOptionGroup());
        if (listTagName == null) {
            for (TagDefinition t : this.tagging.getTagDefinitions(entityType)) {
                if (t.getId().equals(existing.getId())) {
                    return option(t.getId(), existing.getOptionGroup(), this.renameTag(t, newValue, false).getName());
                }
            }
        } else {
            for (TagDefinitionValue v : this.findListTag(entityType, listTagName).getValues()) {
                if (v.getId().equals(existing.getId())) {
                    return option(v.getId(), existing.getOptionGroup(), this.renameValue(v, newValue, false).getValue());
                }
            }
        }
        throw new IllegalStateException("Option " + existing.getId() + " does not exist");
    }

    void remove(RestfulOptionV7 existing) throws Exception {
        String listTagName = listTagName(existing.getOptionGroup());
        if (listTagName == null) {
            this.tagging.removeTagDefinition(existing.getId(), false);
        } else {
            this.removeValue(entityType(existing.getOptionGroup()), listTagName, existing.getId(), false);
        }
    }

    /**
     * @return the list tag, or null if there is none with this name
     */
    TagDefinition findListTag(String entityType, String name) throws Exception {
        for (TagDefinition t : this.tagging.getTagDefinitions(entityType)) {
            if (t.isListTag() && t.getName().equals(name)) {
                return t;
            }
        }
        return null;
    }

    /**
     * @return the value, or null if the list tag is null or has no such value
     */
    static TagDefinitionValue findValue(TagDefinition listTag, String value) {
        if (listTag != null) {
            for (TagDefinitionValue v : listTag.getValues()) {
                if (v.getValue().equals(value)) {
                    return v;
                }
            }
        }
        return null;
    }

    // the service compares with the stored state, so the (possibly managed) entity stays untouched
    TagDefinition renameTag(TagDefinition t, String newName, boolean updateAssigned) throws Exception {
        TagDefinition changed = new TagDefinition();
        changed.setId(t.getId());
        changed.setName(newName);
        changed.setSortValue(t.getSortValue());
        changed.setColor(t.getColor());
        return this.tagging.updateTagDefinition(changed, updateAssigned);
    }

    TagDefinitionValue renameValue(TagDefinitionValue v, String newValue, boolean updateAssigned) throws Exception {
        TagDefinitionValue changed = new TagDefinitionValue();
        changed.setId(v.getId());
        changed.setValue(newValue);
        changed.setColor(v.getColor());
        return this.tagging.updateTagValue(changed, updateAssigned);
    }

    private static String entityType(String group) {
        for (String[] g : GROUPS) {
            if (group.equals(g[1]) || group.startsWith(g[2])) {
                return g[0];
            }
        }
        throw new IllegalArgumentException("Not an option group of tags: " + group);
    }

    /**
     * @return the name of the list tag, or null if the group holds simple tags
     */
    private static String listTagName(String group) {
        for (String[] g : GROUPS) {
            if (group.startsWith(g[2])) {
                return group.substring(g[2].length());
            }
        }
        return null;
    }

    private static RestfulOptionV7 option(String id, String group, String value) {
        RestfulOptionV7 o = new RestfulOptionV7();
        o.setId(id);
        o.setOptionGroup(group);
        o.setValue(value);
        return o;
    }
}
