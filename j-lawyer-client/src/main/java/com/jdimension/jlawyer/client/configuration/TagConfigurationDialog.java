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

import com.jdimension.jlawyer.persistence.TagDefinition;
import com.jdimension.jlawyer.ui.tagging.TagColors;
import java.util.List;
import java.util.Objects;
import javax.swing.ImageIcon;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/**
 * Configuration of the simple tags of cases, documents or contacts: name, color and order.
 */
public class TagConfigurationDialog extends javax.swing.JDialog {

    private final TagConfigurationSupport support;
    private final String entityType;
    private final JMenuItem mnuRename = new JMenuItem("Umbenennen");
    private final JMenuItem mnuColor = new JMenuItem("Farbe");
    private final JMenuItem mnuUp = new JMenuItem("Nach oben");
    private final JMenuItem mnuDown = new JMenuItem("Nach unten");
    private final JMenuItem mnuDelete = new JMenuItem("Löschen");

    /**
     * Creates new form TagConfigurationDialog
     *
     * @param parent
     * @param modal
     * @param entityType one of the entity types in TagDefinition
     * @param title
     */
    public TagConfigurationDialog(java.awt.Frame parent, boolean modal, String entityType, String title) {
        super(parent, modal);
        this.entityType = entityType;
        this.support = new TagConfigurationSupport(this, entityType);
        initComponents();
        this.setTitle(title);
        this.lblCaption.setText(title);
        this.lstTags.setCellRenderer(new TagConfigurationSupport.Renderer());

        this.mnuRename.setIcon(new ImageIcon(getClass().getResource("/icons/edit.png")));
        this.mnuDelete.setIcon(new ImageIcon(getClass().getResource("/icons/editdelete.png")));
        this.mnuRename.addActionListener(e -> this.renameTag());
        this.mnuColor.addActionListener(e -> this.changeColor());
        this.mnuUp.addActionListener(e -> this.support.move(this.lstTags, true));
        this.mnuDown.addActionListener(e -> this.support.move(this.lstTags, false));
        this.mnuDelete.addActionListener(e -> this.deleteTags());
        JPopupMenu menu = new JPopupMenu();
        menu.add(this.mnuRename);
        menu.add(this.mnuColor);
        menu.add(this.mnuUp);
        menu.add(this.mnuDown);
        menu.add(this.mnuDelete);
        TagConfigurationSupport.installMenu(this.lstTags, menu);

        this.lstTags.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                this.updateControls();
            }
        });
        this.cmdColor.addActionListener(e -> this.changeColor());
        this.cmdUp.addActionListener(e -> this.support.move(this.lstTags, true));
        this.cmdDown.addActionListener(e -> this.support.move(this.lstTags, false));
        this.cmdAdd.addActionListener(e -> this.addTag());
        this.txtName.addActionListener(e -> this.addTag());
        this.cmdClose.addActionListener(e -> {
            this.setVisible(false);
            this.dispose();
        });

        this.support.load(this.lstTags, false);
        this.updateControls();
    }

    private void updateControls() {
        boolean single = this.lstTags.getSelectedIndices().length == 1;
        this.cmdColor.setEnabled(single);
        this.mnuRename.setEnabled(single);
        this.mnuColor.setEnabled(single);
        boolean up = TagConfigurationSupport.canMove(this.lstTags, true);
        boolean down = TagConfigurationSupport.canMove(this.lstTags, false);
        this.cmdUp.setEnabled(up);
        this.mnuUp.setEnabled(up);
        this.cmdDown.setEnabled(down);
        this.mnuDown.setEnabled(down);
    }

    private void addTag() {
        String name = this.txtName.getText().trim();
        if (name.isEmpty()) {
            return;
        }
        String[] id = new String[1];
        if (this.support.apply(tagging -> id[0] = tagging.createTagDefinition(this.entityType, name, false, null).getId())) {
            this.txtName.setText("");
            this.support.load(this.lstTags, false);
            TagConfigurationSupport.select(this.lstTags, id[0]);
        }
        this.txtName.requestFocus();
    }

    private void renameTag() {
        TagDefinition tag = this.lstTags.getSelectedValue();
        if (tag == null) {
            return;
        }
        String name = this.support.askName("Neuer Name:", tag.getName());
        if (name == null) {
            return;
        }
        Boolean updateAssigned = this.support.askUpdateAssigned("Sollen vorhandene Werte an Akten/Adressen/Dokumenten ebenfalls umbenannt werden?", "Umbenennen");
        if (updateAssigned == null) {
            return;
        }
        tag.setName(name);
        this.support.apply(tagging -> tagging.updateTagDefinition(tag, updateAssigned));
        this.support.load(this.lstTags, false);
    }

    private void changeColor() {
        TagDefinition tag = this.lstTags.getSelectedValue();
        if (tag == null) {
            return;
        }
        Integer color = TagColors.choose(this, tag.getColor());
        if (!Objects.equals(color, tag.getColor())) {
            // the name is not sent, as it may have been changed in the meantime
            TagDefinition changed = new TagDefinition();
            changed.setId(tag.getId());
            changed.setColor(color);
            this.support.apply(tagging -> tagging.updateTagDefinition(changed, false));
            this.support.load(this.lstTags, false);
        }
    }

    private void deleteTags() {
        List<TagDefinition> tags = this.lstTags.getSelectedValuesList();
        if (tags.isEmpty()) {
            return;
        }
        String subject = tags.size() == 1 ? "Das Etikett '" + tags.get(0).getName() + "' wird" : tags.size() + " Etiketten werden";
        Boolean updateAssigned = this.support.askUpdateAssigned(subject + " gelöscht. Sollen vorhandene Etiketten an Akten/Adressen/Dokumenten ebenfalls entfernt werden?", "Löschen");
        if (updateAssigned == null) {
            return;
        }
        this.support.apply(tagging -> {
            for (TagDefinition tag : tags) {
                tagging.removeTagDefinition(tag.getId(), updateAssigned);
            }
        });
        this.support.load(this.lstTags, false);
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        lblCaption = new javax.swing.JLabel();
        jScrollPane1 = new javax.swing.JScrollPane();
        lstTags = new javax.swing.JList<>();
        cmdColor = new javax.swing.JButton();
        cmdUp = new javax.swing.JButton();
        cmdDown = new javax.swing.JButton();
        txtName = new javax.swing.JTextField();
        cmdAdd = new javax.swing.JButton();
        cmdClose = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);

        lblCaption.setText("Etiketten");

        jScrollPane1.setViewportView(lstTags);

        cmdColor.setText("Farbe...");
        cmdColor.setToolTipText("Farbe des gewählten Etiketts ändern");

        cmdUp.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons16/material/baseline_keyboard_arrow_up_blue_36dp.png"))); // NOI18N
        cmdUp.setToolTipText("Gewähltes Etikett nach oben verschieben");

        cmdDown.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons16/material/baseline_keyboard_arrow_down_blue_36dp.png"))); // NOI18N
        cmdDown.setToolTipText("Gewähltes Etikett nach unten verschieben");

        cmdAdd.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/agt_action_success.png"))); // NOI18N
        cmdAdd.setText("hinzufügen");
        cmdAdd.setToolTipText("Etikett hinzufügen");

        cmdClose.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/cancel.png"))); // NOI18N
        cmdClose.setText("Schliessen");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(lblCaption, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 420, Short.MAX_VALUE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(cmdColor)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cmdUp)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cmdDown)
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(txtName)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cmdAdd))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                        .addGap(0, 0, Short.MAX_VALUE)
                        .addComponent(cmdClose)))
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblCaption)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 320, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(cmdColor)
                    .addComponent(cmdUp)
                    .addComponent(cmdDown))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(txtName, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(cmdAdd))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(cmdClose)
                .addContainerGap())
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton cmdAdd;
    private javax.swing.JButton cmdClose;
    private javax.swing.JButton cmdColor;
    private javax.swing.JButton cmdDown;
    private javax.swing.JButton cmdUp;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JLabel lblCaption;
    private javax.swing.JList<TagDefinition> lstTags;
    private javax.swing.JTextField txtName;
    // End of variables declaration//GEN-END:variables
}
