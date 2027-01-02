/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.client.configuration;

import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.utils.DesktopUtils;
import com.jdimension.jlawyer.pdf.PdfStampConfig;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.server.constants.OptionConstants;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.services.SystemManagementRemote;
import java.awt.Color;
import java.awt.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.AbstractCellEditor;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import org.apache.log4j.Logger;

/**
 * Configures the available PDF stamps: their text and how they are rendered.
 * Stamps live in the option group document.pdfstamps - the rendering
 * attributes are encoded into the option value, see
 * {@link com.jdimension.jlawyer.pdf.PdfStampConfig}.
 *
 * @author jens
 */
public class PdfStampConfigurationDialog extends javax.swing.JDialog {

    private static final Logger log = Logger.getLogger(PdfStampConfigurationDialog.class.getName());

    private static final int COL_TEXT = 0;
    private static final int COL_FONTSIZE = 1;
    private static final int COL_COLOR = 2;
    private static final int COL_POSITION = 3;
    private static final int COL_ROTATION = 4;

    /**
     * Creates new form PdfStampConfigurationDialog
     *
     * @param parent
     * @param modal
     */
    public PdfStampConfigurationDialog(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();

        this.tblStamps.setModel(new StampTableModel());
        this.tblStamps.getColumnModel().getColumn(COL_TEXT).setPreferredWidth(280);
        this.tblStamps.getColumnModel().getColumn(COL_FONTSIZE).setPreferredWidth(80);
        this.tblStamps.getColumnModel().getColumn(COL_COLOR).setPreferredWidth(80);
        this.tblStamps.getColumnModel().getColumn(COL_POSITION).setPreferredWidth(120);
        this.tblStamps.getColumnModel().getColumn(COL_ROTATION).setPreferredWidth(80);
        this.tblStamps.getColumnModel().getColumn(COL_COLOR).setCellRenderer(new ColorCellRenderer());
        this.tblStamps.getColumnModel().getColumn(COL_COLOR).setCellEditor(new ColorCellEditor());
        this.tblStamps.getColumnModel().getColumn(COL_POSITION).setCellEditor(new DefaultCellEditor(new JComboBox<>(PdfStampConfig.Position.values())));

        this.loadStamps();
    }

    private void loadStamps() {
        StampTableModel model = (StampTableModel) this.tblStamps.getModel();
        model.setRowCount(0);
        try {
            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            AppOptionGroupBean[] stamps = locator.lookupSystemManagementRemote().getOptionGroup(OptionConstants.OPTIONGROUP_PDFSTAMPS);

            List<PdfStampConfig> configs = new ArrayList<>();
            for (AppOptionGroupBean stamp : stamps) {
                configs.add(PdfStampConfig.parse(stamp.getValue()));
            }
            configs.sort((c1, c2) -> c1.getText().compareToIgnoreCase(c2.getText()));

            for (PdfStampConfig config : configs) {
                model.addRow(new Object[]{config.getText(), config.getFontSize(), config.getColor(), config.getPosition(), config.getRotation()});
            }
        } catch (Exception ex) {
            log.error("unable to load PDF stamps", ex);
            JOptionPane.showMessageDialog(this, "Fehler beim Laden der PDF-Stempel: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        lblHint = new javax.swing.JLabel();
        jScrollPane1 = new javax.swing.JScrollPane();
        tblStamps = new javax.swing.JTable();
        cmdAdd = new javax.swing.JButton();
        cmdRemove = new javax.swing.JButton();
        cmdSave = new javax.swing.JButton();
        cmdClose = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setTitle("verfügbare PDF-Stempel");

        lblHint.setText("Die hier hinterlegten Werte werden beim Stempeln eines PDF automatisch vorausgewählt.");

        tblStamps.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {

            },
            new String [] {

            }
        ));
        tblStamps.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        tblStamps.getTableHeader().setReorderingAllowed(false);
        jScrollPane1.setViewportView(tblStamps);

        cmdAdd.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/edit_add.png"))); // NOI18N
        cmdAdd.setText("Hinzufügen");
        cmdAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                cmdAddActionPerformed(evt);
            }
        });

        cmdRemove.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/editdelete.png"))); // NOI18N
        cmdRemove.setText("Entfernen");
        cmdRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                cmdRemoveActionPerformed(evt);
            }
        });

        cmdSave.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/agt_action_success.png"))); // NOI18N
        cmdSave.setText("Speichern");
        cmdSave.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                cmdSaveActionPerformed(evt);
            }
        });

        cmdClose.setIcon(new javax.swing.ImageIcon(getClass().getResource("/icons/cancel.png"))); // NOI18N
        cmdClose.setText("Schließen");
        cmdClose.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                cmdCloseActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(lblHint, javax.swing.GroupLayout.DEFAULT_SIZE, 620, Short.MAX_VALUE)
                    .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 620, Short.MAX_VALUE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(cmdAdd)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cmdRemove)
                        .addGap(0, 0, Short.MAX_VALUE)
                        .addComponent(cmdSave)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(cmdClose)))
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblHint)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 300, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(cmdAdd)
                    .addComponent(cmdRemove)
                    .addComponent(cmdSave)
                    .addComponent(cmdClose))
                .addContainerGap())
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void cmdAddActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_cmdAddActionPerformed
        this.stopEditing();

        StampTableModel model = (StampTableModel) this.tblStamps.getModel();
        model.addRow(new Object[]{"", PdfStampConfig.DEFAULT_FONT_SIZE, PdfStampConfig.DEFAULT_COLOR, PdfStampConfig.DEFAULT_POSITION, PdfStampConfig.DEFAULT_ROTATION});

        int row = model.getRowCount() - 1;
        this.tblStamps.setRowSelectionInterval(row, row);
        this.tblStamps.scrollRectToVisible(this.tblStamps.getCellRect(row, COL_TEXT, true));
        this.tblStamps.editCellAt(row, COL_TEXT);
        this.tblStamps.requestFocusInWindow();
    }//GEN-LAST:event_cmdAddActionPerformed

    private void cmdRemoveActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_cmdRemoveActionPerformed
        this.stopEditing();

        int row = this.tblStamps.getSelectedRow();
        if (row < 0) {
            return;
        }
        ((StampTableModel) this.tblStamps.getModel()).removeRow(this.tblStamps.convertRowIndexToModel(row));
    }//GEN-LAST:event_cmdRemoveActionPerformed

    private void cmdSaveActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_cmdSaveActionPerformed
        this.stopEditing();

        List<String> storedValues = new ArrayList<>();
        Set<String> texts = new HashSet<>();
        StampTableModel model = (StampTableModel) this.tblStamps.getModel();
        for (int row = 0; row < model.getRowCount(); row++) {
            Object textValue = model.getValueAt(row, COL_TEXT);
            String text = textValue == null ? null : textValue.toString().trim();

            String validationError = PdfStampConfig.validateText(text);
            if (validationError != null) {
                this.showRowError(row, validationError);
                return;
            }
            if (!texts.add(text.toLowerCase())) {
                this.showRowError(row, "Der Stempeltext \"" + text + "\" ist mehrfach vorhanden.");
                return;
            }

            int fontSize = toInt(model.getValueAt(row, COL_FONTSIZE), PdfStampConfig.DEFAULT_FONT_SIZE);
            if (fontSize < PdfStampConfig.MIN_FONT_SIZE || fontSize > PdfStampConfig.MAX_FONT_SIZE) {
                this.showRowError(row, "Die Schriftgröße muss zwischen " + PdfStampConfig.MIN_FONT_SIZE + " und " + PdfStampConfig.MAX_FONT_SIZE + " liegen.");
                return;
            }
            int rotation = toInt(model.getValueAt(row, COL_ROTATION), PdfStampConfig.DEFAULT_ROTATION);
            if (rotation < PdfStampConfig.MIN_ROTATION || rotation > PdfStampConfig.MAX_ROTATION) {
                this.showRowError(row, "Die Drehung muss zwischen " + PdfStampConfig.MIN_ROTATION + " und " + PdfStampConfig.MAX_ROTATION + " Grad liegen.");
                return;
            }

            PdfStampConfig config = new PdfStampConfig(text);
            config.setFontSize(fontSize);
            config.setRotation(rotation);
            Object color = model.getValueAt(row, COL_COLOR);
            if (color instanceof Color) {
                config.setColor((Color) color);
            }
            Object position = model.getValueAt(row, COL_POSITION);
            if (position instanceof PdfStampConfig.Position) {
                config.setPosition((PdfStampConfig.Position) position);
            }
            storedValues.add(config.toStoredValue());
        }

        try {
            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            SystemManagementRemote mgmt = locator.lookupSystemManagementRemote();

            // the option group service only offers create and remove, so entries that
            // changed are removed and created again - untouched ones are left alone
            Set<String> unchanged = new HashSet<>();
            for (AppOptionGroupBean stamp : mgmt.getOptionGroup(OptionConstants.OPTIONGROUP_PDFSTAMPS)) {
                if (storedValues.contains(stamp.getValue()) && unchanged.add(stamp.getValue())) {
                    continue;
                }
                mgmt.removeOptionGroup(stamp.getId());
            }
            for (String storedValue : storedValues) {
                if (unchanged.contains(storedValue)) {
                    continue;
                }
                AppOptionGroupBean dto = new AppOptionGroupBean();
                dto.setOptionGroup(OptionConstants.OPTIONGROUP_PDFSTAMPS);
                dto.setValue(storedValue);
                mgmt.createOptionGroup(dto);
            }
        } catch (Exception ex) {
            log.error("unable to save PDF stamps", ex);
            JOptionPane.showMessageDialog(this, "Fehler beim Speichern der PDF-Stempel: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            return;
        }

        this.setVisible(false);
        this.dispose();
    }//GEN-LAST:event_cmdSaveActionPerformed

    private void cmdCloseActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_cmdCloseActionPerformed
        this.setVisible(false);
        this.dispose();
    }//GEN-LAST:event_cmdCloseActionPerformed

    private void showRowError(int row, String message) {
        this.tblStamps.setRowSelectionInterval(row, row);
        this.tblStamps.scrollRectToVisible(this.tblStamps.getCellRect(row, COL_TEXT, true));
        JOptionPane.showMessageDialog(this, "Zeile " + (row + 1) + ": " + message, DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
    }

    private void stopEditing() {
        if (this.tblStamps.isEditing()) {
            this.tblStamps.getCellEditor().stopCellEditing();
        }
    }

    private static int toInt(Object value, int fallback) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString().trim());
            } catch (NumberFormatException nfe) {
                return fallback;
            }
        }
        return fallback;
    }

    private static class StampTableModel extends DefaultTableModel {

        private static final Class[] TYPES = new Class[]{String.class, Integer.class, Color.class, PdfStampConfig.Position.class, Integer.class};

        StampTableModel() {
            super(new Object[]{"Stempel", "Schriftgröße", "Farbe", "Position", "Drehung (°)"}, 0);
        }

        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return TYPES[columnIndex];
        }
    }

    private static class ColorCellRenderer extends JLabel implements TableCellRenderer {

        ColorCellRenderer() {
            this.setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            Color color = (value instanceof Color) ? (Color) value : PdfStampConfig.DEFAULT_COLOR;
            this.setBackground(color);
            this.setToolTipText(String.format("#%06X", color.getRGB() & 0xFFFFFF));
            return this;
        }
    }

    private class ColorCellEditor extends AbstractCellEditor implements TableCellEditor {

        private final JButton button = new JButton();
        private Color current = PdfStampConfig.DEFAULT_COLOR;

        ColorCellEditor() {
            this.button.setOpaque(true);
            this.button.setBorderPainted(false);
            this.button.addActionListener((java.awt.event.ActionEvent e) -> {
                Color chosen = JColorChooser.showDialog(PdfStampConfigurationDialog.this, "Farbe des Stempels", this.current);
                if (chosen != null) {
                    this.current = chosen;
                }
                this.fireEditingStopped();
            });
        }

        @Override
        public Object getCellEditorValue() {
            return this.current;
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
            this.current = (value instanceof Color) ? (Color) value : PdfStampConfig.DEFAULT_COLOR;
            this.button.setBackground(this.current);
            // one click on the cell is enough to get to the color chooser
            SwingUtilities.invokeLater(this.button::doClick);
            return this.button;
        }
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton cmdAdd;
    private javax.swing.JButton cmdClose;
    private javax.swing.JButton cmdRemove;
    private javax.swing.JButton cmdSave;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JLabel lblHint;
    private javax.swing.JTable tblStamps;
    // End of variables declaration//GEN-END:variables

}
