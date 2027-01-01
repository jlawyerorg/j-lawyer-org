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

import com.jdimension.jlawyer.persistence.AddressTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.DocumentTagsBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionFacadeLocal;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.persistence.TagDefinitionValueFacadeLocal;
import com.jdimension.jlawyer.persistence.utils.StringGenerator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Resource;
import javax.annotation.security.RolesAllowed;
import javax.ejb.EJB;
import javax.ejb.EJBAccessException;
import javax.ejb.SessionContext;
import javax.ejb.Stateless;

/**
 * Maintains the definitions of tags, see TaggingServiceRemote.
 */
@Stateless
public class TaggingService implements TaggingServiceRemote, TaggingServiceLocal {

    private static final int SORT_VALUE_STEP = 10;

    @EJB
    private TagDefinitionFacadeLocal definitions;
    @EJB
    private TagDefinitionValueFacadeLocal definitionValues;
    @EJB
    private ArchiveFileTagsBeanFacadeLocal caseTags;
    @EJB
    private DocumentTagsBeanFacadeLocal documentTags;
    @EJB
    private AddressTagsBeanFacadeLocal addressTags;
    @EJB
    private ArchiveFileServiceLocal caseService;
    @EJB
    private AddressServiceLocal addressService;
    @Resource
    private SessionContext context;

    /**
     * A change of assigned tags that belongs to a change of their definition.
     */
    private interface AssignedTagsChange {

        void apply() throws Exception;
    }

    @Override
    @RolesAllowed({"loginRole"})
    public List<TagDefinition> getTagDefinitions(String entityType) throws Exception {
        checkEntityType(entityType);
        List<TagDefinition> result = new ArrayList<>(this.definitions.findByEntityType(entityType));
        result.sort(TagDefinition.DISPLAY_ORDER);
        return result;
    }

    @Override
    @RolesAllowed({"createOptionGroupRole"})
    public TagDefinition createTagDefinition(String entityType, String name, boolean listTag, Integer color) throws Exception {
        return this.create(entityType, name, listTag, color);
    }

    @Override
    @RolesAllowed({"sysAdminRole"})
    public TagDefinition importTagDefinition(String entityType, String name) throws Exception {
        return this.create(entityType, name, false, null);
    }

    private TagDefinition create(String entityType, String name, boolean listTag, Integer color) throws Exception {
        checkEntityType(entityType);
        String newName = this.checkName(entityType, name, listTag, null);

        TagDefinition definition = new TagDefinition();
        definition.setId(new StringGenerator().getID().toString());
        definition.setEntityType(entityType);
        definition.setName(newName);
        definition.setListTag(listTag);
        definition.setSortValue(this.nextSortValue(entityType, listTag));
        definition.setColor(listTag ? null : color);
        this.definitions.create(definition);
        return definition;
    }

    @Override
    @RolesAllowed({"createOptionGroupRole"})
    public TagDefinition updateTagDefinition(TagDefinition changed, boolean updateAssigned) throws Exception {
        TagDefinition definition = this.findDefinition(changed.getId());
        String oldName = definition.getName();
        // names from before the current rules stay valid until they are changed
        boolean renamed = changed.getName() != null && !oldName.equals(changed.getName());
        String newName = renamed ? this.checkName(definition.getEntityType(), changed.getName(), definition.isListTag(), definition.getId()) : oldName;
        boolean renameAssigned = updateAssigned && !oldName.equals(newName);
        if (renameAssigned) {
            this.checkMayChangeAssigned();
        }

        definition.setName(newName);
        definition.setColor(definition.isListTag() ? null : changed.getColor());
        this.definitions.edit(definition);
        if (renameAssigned) {
            this.changeAssigned(() -> this.renameAssigned(definition, oldName, newName));
        }
        return definition;
    }

    @Override
    @RolesAllowed({"createOptionGroupRole"})
    public void moveTagDefinition(String definitionId, boolean up) throws Exception {
        TagDefinition definition = this.findDefinition(definitionId);
        List<TagDefinition> sameKind = new ArrayList<>();
        for (TagDefinition t : this.getTagDefinitions(definition.getEntityType())) {
            if (t.isListTag() == definition.isListTag()) {
                sameKind.add(t);
            }
        }
        int from = 0;
        while (!sameKind.get(from).getId().equals(definitionId)) {
            from++;
        }
        int to = up ? from - 1 : from + 1;
        if (to < 0 || to >= sameKind.size()) {
            return;
        }
        Collections.swap(sameKind, from, to);
        // numbered anew, as swapping equal sort values would have no effect
        for (int i = 0; i < sameKind.size(); i++) {
            TagDefinition t = sameKind.get(i);
            int sortValue = (i + 1) * SORT_VALUE_STEP;
            if (t.getSortValue() != sortValue) {
                t.setSortValue(sortValue);
                this.definitions.edit(t);
            }
        }
    }

    @Override
    @RolesAllowed({"deleteOptionGroupRole"})
    public void removeTagDefinition(String definitionId, boolean updateAssigned) throws Exception {
        TagDefinition definition = this.findDefinition(definitionId);
        if (updateAssigned) {
            this.checkMayChangeAssigned();
        }
        this.definitions.remove(definition);
        if (updateAssigned) {
            this.changeAssigned(() -> this.removeAssigned(definition));
        }
    }

    @Override
    @RolesAllowed({"createOptionGroupRole"})
    public TagDefinitionValue addTagValue(String definitionId, String value, Integer color) throws Exception {
        TagDefinition definition = this.findDefinition(definitionId);
        if (!definition.isListTag()) {
            throw new InvalidRequestException("Das Etikett '" + definition.getName() + "' ist kein Listenetikett und kann keine Werte haben.");
        }
        return this.createValue(definition, checkValue(definition, value, null), color);
    }

    @Override
    @RolesAllowed({"createOptionGroupRole"})
    public TagDefinitionValue updateTagValue(TagDefinitionValue changed, boolean updateAssigned) throws Exception {
        TagDefinitionValue value = this.findValue(changed.getId());
        TagDefinition definition = value.getDefinition();
        String oldText = value.getValue();
        boolean renamed = changed.getValue() != null && !oldText.equals(changed.getValue());
        String newText = renamed ? checkValue(definition, changed.getValue(), value.getId()) : oldText;
        boolean renameAssigned = updateAssigned && !oldText.equals(newText);
        if (renameAssigned) {
            this.checkMayChangeAssigned();
        }

        value.setValue(newText);
        value.setColor(changed.getColor());
        this.definitionValues.edit(value);
        if (renameAssigned) {
            this.changeAssigned(() -> this.renameAssignedValue(definition, oldText, newText));
        }
        return value;
    }

    @Override
    @RolesAllowed({"deleteOptionGroupRole"})
    public void removeTagValue(String valueId, boolean updateAssigned) throws Exception {
        TagDefinitionValue value = this.findValue(valueId);
        if (updateAssigned) {
            this.checkMayChangeAssigned();
        }
        TagDefinition definition = value.getDefinition();
        definition.getValues().remove(value);
        this.definitionValues.remove(value);
        if (updateAssigned) {
            this.changeAssigned(() -> this.removeAssignedValue(definition, value.getValue()));
        }
    }

    @Override
    @RolesAllowed({"deleteOptionGroupRole"})
    public void mergeListTags(String sourceId, String targetId) throws Exception {
        TagDefinition source = this.findDefinition(sourceId);
        TagDefinition target = this.findDefinition(targetId);
        this.checkMayChangeAssigned();
        this.changeAssigned(() -> {
            for (TagDefinitionValue v : source.getSortedValues()) {
                TagDefinitionValue existing = target.getValues().stream().filter(o -> o.getValue().equalsIgnoreCase(v.getValue())).findFirst().orElse(null);
                if (existing == null) {
                    // values from before the current rules are moved as they are
                    this.createValue(target, v.getValue(), v.getColor());
                } else if (!existing.getValue().equals(v.getValue())) {
                    this.renameAssignedValue(source, v.getValue(), existing.getValue());
                }
            }
            this.renameAssigned(source, source.getName(), target.getName());
            this.definitions.remove(source);
        });
    }

    private TagDefinitionValue createValue(TagDefinition definition, String text, Integer color) throws Exception {
        TagDefinitionValue value = new TagDefinitionValue();
        value.setValue(text);
        value.setId(new StringGenerator().getID().toString());
        value.setDefinition(definition);
        value.setColor(color);
        this.definitionValues.create(value);
        definition.getValues().add(value);
        return value;
    }

    private TagDefinition findDefinition(String id) throws Exception {
        TagDefinition definition = id == null ? null : this.definitions.find(id);
        if (definition == null) {
            throw new ResourceNotFoundException("Das Etikett existiert nicht (mehr).");
        }
        return definition;
    }

    private TagDefinitionValue findValue(String id) throws Exception {
        TagDefinitionValue value = id == null ? null : this.definitionValues.find(id);
        if (value == null) {
            throw new ResourceNotFoundException("Der Wert existiert nicht (mehr).");
        }
        return value;
    }

    private static void checkEntityType(String entityType) throws Exception {
        if (!TagDefinition.ENTITY_CASE.equals(entityType) && !TagDefinition.ENTITY_DOCUMENT.equals(entityType) && !TagDefinition.ENTITY_ADDRESS.equals(entityType)) {
            throw new InvalidRequestException("Unbekannte Art von Etiketten: " + entityType);
        }
    }

    /**
     * @param ownId ID of the definition to rename, null for a new one
     * @return the trimmed name
     */
    private String checkName(String entityType, String name, boolean listTag, String ownId) throws Exception {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidRequestException("Der Etikettname darf nicht leer sein.");
        }
        String trimmed = name.trim();
        if (listTag && hasReservedCharacter(trimmed)) {
            throw new InvalidRequestException("Der Etikettname darf die Zeichen : = , nicht enthalten.");
        }
        for (TagDefinition other : this.definitions.findByEntityType(entityType)) {
            if (!other.getId().equals(ownId) && trimmed.equalsIgnoreCase(other.getName())) {
                throw new InvalidRequestException("Es gibt bereits ein " + (other.isListTag() ? "Listenetikett" : "einfaches Etikett") + " mit dem Namen '" + other.getName() + "'.");
            }
        }
        return trimmed;
    }

    /**
     * @param ownId ID of the value to rename, null for a new one
     * @return the trimmed value
     */
    private static String checkValue(TagDefinition definition, String value, String ownId) throws Exception {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidRequestException("Der Wert darf nicht leer sein.");
        }
        String trimmed = value.trim();
        if (hasReservedCharacter(trimmed)) {
            throw new InvalidRequestException("Der Wert darf die Zeichen : = , nicht enthalten.");
        }
        for (TagDefinitionValue other : definition.getValues()) {
            if (!other.getId().equals(ownId) && trimmed.equalsIgnoreCase(other.getValue())) {
                throw new InvalidRequestException("Das Etikett '" + definition.getName() + "' hat bereits den Wert '" + other.getValue() + "'.");
            }
        }
        return trimmed;
    }

    private static boolean hasReservedCharacter(String text) {
        return text.contains(":") || text.contains("=") || text.contains(",");
    }

    private int nextSortValue(String entityType, boolean listTag) {
        int highest = 0;
        for (TagDefinition t : this.definitions.findByEntityType(entityType)) {
            if (t.isListTag() == listTag) {
                highest = Math.max(highest, t.getSortValue());
            }
        }
        return highest + SORT_VALUE_STEP;
    }

    private void checkMayChangeAssigned() {
        if (!this.context.isCallerInRole("adminRole")) {
            throw new EJBAccessException("Vergebene Etiketten dürfen nur Administratoren ändern.");
        }
    }

    private void changeAssigned(AssignedTagsChange change) throws Exception {
        try {
            change.apply();
        } catch (Exception ex) {
            // definition and assigned tags change together or not at all
            this.context.setRollbackOnly();
            throw ex;
        }
    }

    private void renameAssigned(TagDefinition definition, String oldName, String newName) throws Exception {
        switch (definition.getEntityType()) {
            case TagDefinition.ENTITY_CASE:
                if (definition.isListTag()) {
                    this.caseTags.renameTagName(oldName, newName);
                } else {
                    this.caseService.renameTag(oldName, newName);
                }
                break;
            case TagDefinition.ENTITY_DOCUMENT:
                if (definition.isListTag()) {
                    this.documentTags.renameTagName(oldName, newName);
                } else {
                    this.caseService.renameDocumentTag(oldName, newName);
                }
                break;
            default:
                if (definition.isListTag()) {
                    this.addressTags.renameTagName(oldName, newName);
                } else {
                    this.addressService.renameTag(oldName, newName);
                }
        }
    }

    private void removeAssigned(TagDefinition definition) {
        switch (definition.getEntityType()) {
            case TagDefinition.ENTITY_CASE:
                this.caseTags.deleteByTagName(definition.getName());
                break;
            case TagDefinition.ENTITY_DOCUMENT:
                this.documentTags.deleteByTagName(definition.getName());
                break;
            default:
                this.addressTags.deleteByTagName(definition.getName());
        }
    }

    private void renameAssignedValue(TagDefinition definition, String oldValue, String newValue) {
        switch (definition.getEntityType()) {
            case TagDefinition.ENTITY_CASE:
                this.caseTags.renameTagValue(definition.getName(), oldValue, newValue);
                break;
            case TagDefinition.ENTITY_DOCUMENT:
                this.documentTags.renameTagValue(definition.getName(), oldValue, newValue);
                break;
            default:
                this.addressTags.renameTagValue(definition.getName(), oldValue, newValue);
        }
    }

    private void removeAssignedValue(TagDefinition definition, String value) {
        switch (definition.getEntityType()) {
            case TagDefinition.ENTITY_CASE:
                this.caseTags.deleteByTagNameAndTagValue(definition.getName(), value);
                break;
            case TagDefinition.ENTITY_DOCUMENT:
                this.documentTags.deleteByTagNameAndTagValue(definition.getName(), value);
                break;
            default:
                this.addressTags.deleteByTagNameAndTagValue(definition.getName(), value);
        }
    }
}
