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
package com.jdimension.jlawyer.client.configuration;

import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.utils.DesktopUtils;
import com.jdimension.jlawyer.client.utils.ServerErrorUtils;
import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.persistence.TagDefinitionValue;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.services.TaggingServiceRemote;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.apache.log4j.Logger;
import themes.colors.HighlightDotIcon;

/**
 * What the configuration dialogs for simple tags and for list tags have in common.
 */
class TagConfigurationSupport {

    private static final Logger log = Logger.getLogger(TagConfigurationSupport.class.getName());

    /**
     * A change on the server.
     */
    interface Change {

        void apply(TaggingServiceRemote tagging) throws Exception;
    }

    private final Component dialog;
    private final String entityType;

    /**
     * @param dialog the calling dialog
     * @param entityType one of the entity types in TagDefinition
     */
    TagConfigurationSupport(Component dialog, String entityType) {
        this.dialog = dialog;
        this.entityType = entityType;
    }

    private static TaggingServiceRemote tagging() throws Exception {
        return JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties()).lookupTaggingServiceRemote();
    }

    /**
     * Applies a change and tells the user if it failed.
     *
     * @return true if the change was made
     */
    boolean apply(Change change) {
        try {
            change.apply(tagging());
            return true;
        } catch (Exception ex) {
            log.error("Error changing tag definitions", ex);
            this.showError(ServerErrorUtils.getServerErrorMessage(ex));
            return false;
        }
    }

    /**
     * Loads the definitions into the cache of this client and the tags of one kind into a list. The
     * selection is kept.
     */
    void load(JList<TagDefinition> list, boolean listTags) {
        TagDefinition selected = list.getSelectedValue();
        try {
            List<TagDefinition> definitions = tagging().getTagDefinitions(this.entityType);
            ClientSettings settings = ClientSettings.getInstance();
            if (TagDefinition.ENTITY_CASE.equals(this.entityType)) {
                settings.setArchiveFileTags(definitions);
            } else if (TagDefinition.ENTITY_DOCUMENT.equals(this.entityType)) {
                settings.setDocumentTags(definitions);
            } else {
                settings.setAddressTags(definitions);
            }

            DefaultListModel<TagDefinition> model = new DefaultListModel<>();
            for (TagDefinition t : definitions) {
                if (t.isListTag() == listTags) {
                    model.addElement(t);
                }
            }
            list.setModel(model);
            select(list, selected == null ? null : selected.getId());
        } catch (Exception ex) {
            log.error("Error loading tag definitions", ex);
            this.showError(ServerErrorUtils.getServerErrorMessage(ex));
        }
    }

    /**
     * Selects the tag with the given ID, if there is one.
     */
    static void select(JList<TagDefinition> list, String id) {
        for (int i = 0; i < list.getModel().getSize(); i++) {
            if (list.getModel().getElementAt(i).getId().equals(id)) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
            }
        }
    }

    /**
     * @return the trimmed new name, null if cancelled, empty or unchanged
     */
    String askName(String caption, String current) {
        String name = JOptionPane.showInputDialog(this.dialog, caption, current);
        if (name == null || name.trim().isEmpty() || name.trim().equals(current)) {
            return null;
        }
        return name.trim();
    }

    /**
     * Lets the user change the sort value of a tag.
     *
     * @return true if it was changed
     */
    boolean changeSortValue(TagDefinition tag) {
        String input = JOptionPane.showInputDialog(this.dialog, "Sortierwert für '" + tag.getName() + "' (kleinere Werte zuerst):", tag.getSortValue());
        if (input == null) {
            return false;
        }
        int sortValue;
        try {
            sortValue = Integer.parseInt(input.trim());
        } catch (NumberFormatException ex) {
            this.showError("Der Sortierwert muss eine ganze Zahl sein.");
            return false;
        }
        if (sortValue == tag.getSortValue()) {
            return false;
        }
        return this.changeAttributes(tag, sortValue, tag.getColor());
    }

    /**
     * Changes sort value and color only. The name is not sent, as it may have been changed in the meantime.
     */
    boolean changeAttributes(TagDefinition tag, int sortValue, Integer color) {
        TagDefinition changed = new TagDefinition();
        changed.setId(tag.getId());
        changed.setSortValue(sortValue);
        changed.setColor(color);
        return this.apply(tagging -> tagging.updateTagDefinition(changed, false));
    }

    /**
     * @return true to include assigned tags, false to leave them alone, null if cancelled
     */
    Boolean askUpdateAssigned(String question, String title) {
        int response = JOptionPane.showConfirmDialog(this.dialog, question, title, JOptionPane.YES_NO_CANCEL_OPTION);
        if (response == JOptionPane.YES_OPTION) {
            return Boolean.TRUE;
        }
        return response == JOptionPane.NO_OPTION ? Boolean.FALSE : null;
    }

    void showError(String message) {
        JOptionPane.showMessageDialog(this.dialog, message, DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Opens a context menu on right click if there is a selection. The entry below the mouse is
     * selected first, unless it is part of the selection.
     */
    static void installMenu(JList<?> list, JPopupMenu menu) {
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent evt) {
                if (!SwingUtilities.isRightMouseButton(evt) || !list.isEnabled()) {
                    return;
                }
                int index = list.locationToIndex(evt.getPoint());
                if (index >= 0 && !list.isSelectedIndex(index)) {
                    list.setSelectedIndex(index);
                }
                if (!list.isSelectionEmpty()) {
                    menu.show(list, evt.getX(), evt.getY());
                }
            }
        });
    }

    /**
     * Shows simple tags with color and sort value, list tags with sort value and values with color.
     */
    static class Renderer extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof TagDefinition) {
                TagDefinition t = (TagDefinition) value;
                this.setText(t.getName() + " (" + t.getSortValue() + ")");
                if (!t.isListTag()) {
                    this.setIcon(dot(t.getColor()));
                }
            } else if (value instanceof TagDefinitionValue) {
                TagDefinitionValue v = (TagDefinitionValue) value;
                this.setText(v.getValue());
                this.setIcon(dot(v.getColor()));
            }
            return this;
        }

        private static HighlightDotIcon dot(Integer color) {
            return new HighlightDotIcon(color == null ? null : new Color(color));
        }
    }
}
