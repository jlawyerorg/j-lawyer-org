/*
 *                     GNU AFFERO GENERAL PUBLIC LICENSE
 *                        Version 3, 19 November 2007
 *
 *  Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 *  Everyone is permitted to copy and distribute verbatim copies
 *  of this license document, but changing it is not allowed.
 */
package com.jdimension.jlawyer.client.configuration;

import com.jdimension.jlawyer.ai.AiCapability;
import com.jdimension.jlawyer.ai.AiModel;
import com.jdimension.jlawyer.ai.Configuration;
import com.jdimension.jlawyer.ai.ConfigurationData;
import com.jdimension.jlawyer.ai.ConfigurationUtils;
import com.jdimension.jlawyer.client.assistant.AssistantAccess;
import com.jdimension.jlawyer.client.editors.EditorsRegistry;
import com.jdimension.jlawyer.client.mail.SendEmailFrame;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.utils.CaseInsensitiveStringComparator;
import com.jdimension.jlawyer.client.utils.ComponentUtils;
import com.jdimension.jlawyer.client.utils.FileUtils;
import com.jdimension.jlawyer.client.utils.FrameUtils;
import com.jdimension.jlawyer.persistence.AssistantConfig;
import com.jdimension.jlawyer.persistence.AssistantPrompt;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;
import org.apache.log4j.Logger;
import org.json.simple.JsonObject;
import org.json.simple.Jsoner;
import themes.colors.DefaultColorTheme;

/**
 * V2 dialog for managing assistant prompts with model selection and
 * per-model configuration parameters.
 *
 * @author jens
 */
public class AssistantPromptV2SetupDialog extends javax.swing.JDialog {

    private static final Logger log = Logger.getLogger(AssistantPromptV2SetupDialog.class.getName());

    private static final String MODEL_DEFAULT = "(Standard)";

    /** share of the width for the prompt list unless the user moved the divider */
    private static final double DEFAULT_SPLIT_RATIO = 0.4;
    /** the prompt list is never narrower than this when the dialog opens */
    private static final int MIN_LIST_WIDTH = 200;

    static final int COL_SCHEDULED = 1;
    static final int COL_DEFAULT = 2;
    static final int COL_SUBMENU = 3;
    static final int COL_FUNCTION = 4;

    private JTable tblPrompts;
    private JTextField txtSearch;
    private JSplitPane splitMain;
    private JTextField txtName;
    private JComboBox<String> cmbSubMenu;
    private JComboBox<String> cmbRequestType;
    private JComboBox<String> cmbModel;
    private JTextArea taPrompt;
    private JTextArea taSystemPrompt;
    private JPanel pnlConfig;
    private JLabel lblDeductTokens;
    private JLabel lblSupportsTools;
    private JCheckBox chkAnonymize;
    private JCheckBox chkLoadToolsOnDemand;
    private JCheckBox chkScheduledOnly;
    private JCheckBox chkDefaultDocTitle;
    private JCheckBox chkDefaultDocKeywords;
    private JTextArea taModelDescription;
    private JButton cmdAdd;
    private JButton cmdRemove;
    private JButton cmdDuplicate;
    private JButton cmdShareEmail;
    private JButton cmdImportJson;
    private JButton cmdSave;
    private JButton cmdClose;

    private List<AiModel> allModels = new ArrayList<>();
    private Map<String, JTextField> configTextFields = new LinkedHashMap<>();

    private boolean updatingUI = false;

    public AssistantPromptV2SetupDialog(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        // 80 % of the screen, centered; the split pane is laid out once it has its real width
        FrameUtils.fitDialogToScreen(this, 80f);

        this.resetDetails();

        this.cmbRequestType.removeAllItems();
        for (String c : AiCapability.capabilities()) {
            this.cmbRequestType.addItem(c);
        }

        this.tblPrompts.setSelectionForeground(DefaultColorTheme.COLOR_LOGO_BLUE);

        ClientSettings settings = ClientSettings.getInstance();
        try {
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

            // Load models from all assistant configs
            Map<AssistantConfig, List<AiModel>> modelsMap = locator.lookupIntegrationServiceRemote().getAssistantModels();
            Map<String, AiModel> deduped = new LinkedHashMap<>();
            for (List<AiModel> models : modelsMap.values()) {
                for (AiModel m : models) {
                    deduped.put(m.getName(), m);
                }
            }
            allModels = new ArrayList<>(deduped.values());

            // Load prompts
            List<AssistantPrompt> assistants = locator.lookupIntegrationServiceRemote().getAllAssistantPrompts();

            this.tblPrompts.setDefaultRenderer(Object.class, new AssistantPromptTableCellRenderer());

            for (AssistantPrompt ap : assistants) {
                ((DefaultTableModel) this.tblPrompts.getModel()).addRow(toRow(ap));
            }
            TableRowSorter<TableModel> sorter = new TableRowSorter<>(this.tblPrompts.getModel());
            sorter.setComparator(0, new Comparator<AssistantPrompt>() {
                @Override
                public int compare(AssistantPrompt o1, AssistantPrompt o2) {
                    if (o1 == null && o2 == null) {
                        return 0;
                    }
                    if (o1 == null) {
                        return 1;
                    }
                    if (o2 == null) {
                        return -1;
                    }

                    String name1 = o1.getName() != null ? o1.getName() : "";
                    String name2 = o2.getName() != null ? o2.getName() : "";

                    return name1.toLowerCase().compareTo(name2.toLowerCase());
                }
            });
            sorter.setComparator(COL_SUBMENU, new CaseInsensitiveStringComparator());
            sorter.setComparator(COL_FUNCTION, new CaseInsensitiveStringComparator());
            this.tblPrompts.setRowSorter(sorter);
            this.tblPrompts.getRowSorter().toggleSortOrder(0);

            this.refreshSubMenuModel();

        } catch (Exception ex) {
            log.error("Error connecting to server", ex);
            JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            return;
        }

        ComponentUtils.autoSizeColumns(tblPrompts, 0);

        this.cmbRequestType.addActionListener(e -> {
            updateAnonymizeCheckBox();
            updateLoadToolsOnDemandCheckBox();
            updateDefaultDocCheckBoxes();
            if (!updatingUI) {
                updateModelComboBox();
            }
        });

        this.cmbModel.addActionListener(e -> {
            if (!updatingUI) {
                updateConfigPanel();
            }
        });
    }

    /**
     * Fills the submenu combo box with the labels currently in use, exactly as they are
     * stored - including combined values such as "Klage;Vorlagen" - sorted alphabetically and
     * preceded by an empty entry. Whatever the user has typed into the editor is kept.
     */
    private void refreshSubMenuModel() {
        boolean wasUpdating = updatingUI;
        updatingUI = true;
        try {
            Object current = this.cmbSubMenu.getEditor().getItem();

            List<String> labels = new ArrayList<>();
            TableModel model = this.tblPrompts.getModel();
            for (int i = 0; i < model.getRowCount(); i++) {
                Object value = model.getValueAt(i, 0);
                if (value instanceof AssistantPrompt) {
                    String subMenu = ((AssistantPrompt) value).getSubMenu();
                    if (subMenu != null && !subMenu.trim().isEmpty() && !labels.contains(subMenu.trim())) {
                        labels.add(subMenu.trim());
                    }
                }
            }
            labels.sort(String.CASE_INSENSITIVE_ORDER);
            labels.add(0, "");

            this.cmbSubMenu.setModel(new DefaultComboBoxModel<>(labels.toArray(new String[0])));
            this.cmbSubMenu.getEditor().setItem(current != null ? current : "");
        } finally {
            updatingUI = wasUpdating;
        }
    }

    /**
     * Reads the submenu label from the combo box editor - not from the selected item, because
     * the user may have typed a new label without confirming it. Returns null when blank.
     */
    private String getSubMenuValue() {
        Object value = this.cmbSubMenu.getEditor().getItem();
        if (value == null) {
            return null;
        }
        String subMenu = value.toString().trim();
        return subMenu.isEmpty() ? null : subMenu;
    }

    /**
     * Request types that always work on files (audio, images, PDF documents). Files cannot be
     * anonymized, so the option is not offered for these.
     */
    private static boolean isFileRequestType(Object requestType) {
        return AiCapability.REQUESTTYPE_TRANSCRIBE.equals(requestType) || AiCapability.REQUESTTYPE_VISION.equals(requestType);
    }

    private void updateAnonymizeCheckBox() {
        boolean fileBased = isFileRequestType(this.cmbRequestType.getSelectedItem());
        this.chkAnonymize.setEnabled(!fileBased);
        if (fileBased) {
            this.chkAnonymize.setSelected(false);
        }
    }

    private boolean isAnonymizeSelected() {
        return this.chkAnonymize.isSelected() && !isFileRequestType(this.cmbRequestType.getSelectedItem());
    }

    /**
     * AI tools are only sent with chats, so loading them on demand is only offered for chat prompts.
     */
    private void updateLoadToolsOnDemandCheckBox() {
        boolean chat = AiCapability.REQUESTTYPE_CHAT.equals(this.cmbRequestType.getSelectedItem());
        this.chkLoadToolsOnDemand.setEnabled(chat);
        if (!chat) {
            this.chkLoadToolsOnDemand.setSelected(false);
        }
    }

    private boolean isLoadToolsOnDemandSelected() {
        return this.chkLoadToolsOnDemand.isSelected() && AiCapability.REQUESTTYPE_CHAT.equals(this.cmbRequestType.getSelectedItem());
    }

    // only chat and extract prompts are used for title / keyword suggestions
    private static boolean isMetadataRequestType(Object requestType) {
        return AiCapability.REQUESTTYPE_CHAT.equals(requestType) || AiCapability.REQUESTTYPE_EXTRACT.equals(requestType);
    }

    private void updateDefaultDocCheckBoxes() {
        boolean supported = isMetadataRequestType(this.cmbRequestType.getSelectedItem());
        this.chkDefaultDocTitle.setEnabled(supported);
        this.chkDefaultDocKeywords.setEnabled(supported);
        if (!supported) {
            this.chkDefaultDocTitle.setSelected(false);
            this.chkDefaultDocKeywords.setSelected(false);
        }
    }

    private boolean isDefaultDocTitleSelected() {
        return this.chkDefaultDocTitle.isSelected() && isMetadataRequestType(this.cmbRequestType.getSelectedItem());
    }

    private boolean isDefaultDocKeywordsSelected() {
        return this.chkDefaultDocKeywords.isSelected() && isMetadataRequestType(this.cmbRequestType.getSelectedItem());
    }

    // the server takes the default flags from all other prompts when a prompt is saved with them -
    // mirror that on the prompts shown in the table
    private void syncDefaultFlags(AssistantPrompt saved) {
        if (saved == null || (!saved.isDefaultDocTitle() && !saved.isDefaultDocKeywords())) {
            return;
        }
        TableModel model = this.tblPrompts.getModel();
        for (int i = 0; i < model.getRowCount(); i++) {
            Object o = model.getValueAt(i, 0);
            if (!(o instanceof AssistantPrompt) || o == saved) {
                continue;
            }
            AssistantPrompt other = (AssistantPrompt) o;
            if (other.getId() != null && other.getId().equals(saved.getId())) {
                continue;
            }
            if (saved.isDefaultDocTitle()) {
                other.setDefaultDocTitle(false);
            }
            if (saved.isDefaultDocKeywords()) {
                other.setDefaultDocKeywords(false);
            }
            model.setValueAt(isDefaultPrompt(other), i, COL_DEFAULT);
        }
        this.tblPrompts.repaint();
    }

    /**
     * Filters the prompt table by the search field: every whitespace separated term must occur,
     * case-insensitively, in the name, the prompt text or the system prompt.
     */
    @SuppressWarnings("unchecked")
    private void applySearchFilter() {
        if (!(this.tblPrompts.getRowSorter() instanceof TableRowSorter)) {
            return;
        }
        TableRowSorter<TableModel> sorter = (TableRowSorter<TableModel>) this.tblPrompts.getRowSorter();
        String text = this.txtSearch.getText();
        if (text == null || text.trim().isEmpty()) {
            sorter.setRowFilter(null);
            return;
        }
        final String[] terms = text.trim().toLowerCase().split("\\s+");
        sorter.setRowFilter(new RowFilter<TableModel, Integer>() {
            @Override
            public boolean include(RowFilter.Entry<? extends TableModel, ? extends Integer> entry) {
                Object value = entry.getValue(0);
                if (!(value instanceof AssistantPrompt)) {
                    return false;
                }
                AssistantPrompt ap = (AssistantPrompt) value;
                String haystack = (nullToEmpty(ap.getName()) + "\n" + nullToEmpty(ap.getPrompt()) + "\n"
                        + nullToEmpty(ap.getSystemPrompt())).toLowerCase();
                for (String term : terms) {
                    if (!haystack.contains(term)) {
                        return false;
                    }
                }
                return true;
            }
        });
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /**
     * Selects the most recently added prompt (last model row) and scrolls to it. If the search
     * filter hides it, the search is cleared first.
     */
    private void selectLastModelRow() {
        int modelRow = this.tblPrompts.getModel().getRowCount() - 1;
        if (modelRow < 0) {
            return;
        }
        int viewRow = this.tblPrompts.convertRowIndexToView(modelRow);
        if (viewRow < 0 && this.txtSearch != null && !this.txtSearch.getText().isEmpty()) {
            this.txtSearch.setText("");
            viewRow = this.tblPrompts.convertRowIndexToView(modelRow);
        }
        if (viewRow >= 0) {
            this.tblPrompts.getSelectionModel().setSelectionInterval(viewRow, viewRow);
            this.tblPrompts.scrollRectToVisible(this.tblPrompts.getCellRect(viewRow, 0, true));
        }
    }

    private static boolean isDefaultPrompt(AssistantPrompt ap) {
        return ap.isDefaultDocTitle() || ap.isDefaultDocKeywords();
    }

    /**
     * Builds a table row for the given prompt: name, request type, scheduled only and
     * whether it is a default prompt for document title or keywords.
     */
    private static Object[] toRow(AssistantPrompt ap) {
        return new Object[]{ap, ap.isScheduledOnly(), isDefaultPrompt(ap), ap.getSubMenu() != null ? ap.getSubMenu() : "", ap.getRequestType()};
    }

    private void resetDetails() {
        updatingUI = true;
        this.txtName.setText("");
        this.cmbSubMenu.getEditor().setItem("");
        if (this.cmbRequestType.getItemCount() > 0) {
            this.cmbRequestType.setSelectedIndex(0);
        }
        this.cmbModel.removeAllItems();
        this.cmbModel.addItem(MODEL_DEFAULT);
        this.taPrompt.setText("");
        this.taSystemPrompt.setText("");
        this.chkAnonymize.setSelected(false);
        updateAnonymizeCheckBox();
        this.chkLoadToolsOnDemand.setSelected(false);
        updateLoadToolsOnDemandCheckBox();
        this.chkScheduledOnly.setSelected(false);
        this.chkDefaultDocTitle.setSelected(false);
        this.chkDefaultDocKeywords.setSelected(false);
        updateDefaultDocCheckBoxes();
        clearConfigPanel();
        updateDeductTokensLabel();
        updatingUI = false;
    }

    private void clearConfigPanel() {
        pnlConfig.removeAll();
        configTextFields.clear();
        pnlConfig.revalidate();
        pnlConfig.repaint();
    }

    private void updateModelComboBox() {
        updatingUI = true;
        String selectedModel = (String) cmbModel.getSelectedItem();
        cmbModel.removeAllItems();
        cmbModel.addItem(MODEL_DEFAULT);

        String selectedRequestType = (String) cmbRequestType.getSelectedItem();
        if (selectedRequestType != null) {
            for (AiModel m : allModels) {
                if (m.getSupportedRequestTypes() != null && m.getSupportedRequestTypes().contains(selectedRequestType)) {
                    cmbModel.addItem(m.getName());
                }
            }
        }

        // Restore selection if still valid
        if (selectedModel != null) {
            for (int i = 0; i < cmbModel.getItemCount(); i++) {
                if (selectedModel.equals(cmbModel.getItemAt(i))) {
                    cmbModel.setSelectedIndex(i);
                    break;
                }
            }
        }
        updatingUI = false;
        updateConfigPanel();
    }

    private void updateDeductTokensLabel() {
        String selectedModelName = (String) cmbModel.getSelectedItem();
        if (selectedModelName == null || MODEL_DEFAULT.equals(selectedModelName)) {
            lblDeductTokens.setIcon(null);
            lblDeductTokens.setText(" ");
            lblDeductTokens.setToolTipText(null);
            lblSupportsTools.setIcon(null);
            lblSupportsTools.setText(" ");
            lblSupportsTools.setToolTipText(null);
            return;
        }
        for (AiModel m : allModels) {
            if (m.getName().equals(selectedModelName)) {
                if (m.isDeductTokens()) {
                    lblDeductTokens.setIcon(new ImageIcon(getClass().getResource("/icons16/material/generating_tokens_20dp_0E72B5.png")));
                    lblDeductTokens.setText("verbraucht Ingo-Tokens");
                    lblDeductTokens.setToolTipText("Nutzung wird vom Guthaben abgezogen");
                } else {
                    lblDeductTokens.setIcon(new ImageIcon(getClass().getResource("/icons16/material/generating_tokens_20dp_666666.png")));
                    lblDeductTokens.setText("verbraucht Fremd-Tokens");
                    lblDeductTokens.setToolTipText("keine Guthabenabbuchung");
                }
                if (m.isSupportsTools()) {
                    lblSupportsTools.setIcon(new ImageIcon(getClass().getResource("/icons16/material/smart_toy_20dp_0E72B5.png")));
                    lblSupportsTools.setText("agentenfähig");
                    lblSupportsTools.setToolTipText("unterstützt Werkzeuge");
                } else {
                    lblSupportsTools.setIcon(new ImageIcon(getClass().getResource("/icons16/material/smart_toy_20dp_666666.png")));
                    lblSupportsTools.setText("nicht agentenfähig");
                    lblSupportsTools.setToolTipText("keine Werkzeugunterstützung");
                }
                return;
            }
        }
        lblDeductTokens.setIcon(null);
        lblDeductTokens.setText(" ");
        lblDeductTokens.setToolTipText(null);
        lblSupportsTools.setIcon(null);
        lblSupportsTools.setText(" ");
        lblSupportsTools.setToolTipText(null);
    }

    private void updateModelDescription() {
        String selectedModelName = (String) cmbModel.getSelectedItem();
        if (selectedModelName == null || MODEL_DEFAULT.equals(selectedModelName)) {
            taModelDescription.setText("");
            return;
        }
        for (AiModel m : allModels) {
            if (m.getName().equals(selectedModelName)) {
                taModelDescription.setText(m.getDescription() != null ? m.getDescription() : "");
                taModelDescription.setCaretPosition(0);
                return;
            }
        }
        taModelDescription.setText("");
    }

    private void updateConfigPanel() {
        clearConfigPanel();
        updateDeductTokensLabel();
        updateModelDescription();

        String selectedModelName = (String) cmbModel.getSelectedItem();
        if (selectedModelName == null || MODEL_DEFAULT.equals(selectedModelName)) {
            return;
        }

        AiModel selectedModel = null;
        for (AiModel m : allModels) {
            if (m.getName().equals(selectedModelName)) {
                selectedModel = m;
                break;
            }
        }

        if (selectedModel == null || selectedModel.getConfigurations() == null || selectedModel.getConfigurations().isEmpty()) {
            return;
        }

        // Parse existing config values from the currently selected prompt
        Map<String, String> existingValues = new HashMap<>();
        int row = tblPrompts.getSelectedRow();
        if (row >= 0) {
            AssistantPrompt ap = (AssistantPrompt) tblPrompts.getValueAt(row, 0);
            if (ap.getConfiguration() != null && !ap.getConfiguration().isEmpty()) {
                List<ConfigurationData> cfgData = ConfigurationUtils.fromProperties(ap.getConfiguration());
                for (ConfigurationData cd : cfgData) {
                    existingValues.put(cd.getId(), cd.getValue());
                }
            }
        }

        pnlConfig.setLayout(new GridBagLayout());
        int gridRow = 0;
        for (Configuration cfg : selectedModel.getConfigurations()) {
            String labelText = cfg.getDescription() != null && !cfg.getDescription().isEmpty()
                    ? cfg.getDescription() : cfg.getId();
            JLabel lbl = new JLabel(labelText + ":");

            GridBagConstraints lblGbc = new GridBagConstraints();
            lblGbc.gridx = 0;
            lblGbc.gridy = gridRow;
            lblGbc.anchor = GridBagConstraints.WEST;
            lblGbc.insets = new Insets(2, 4, 2, 4);
            pnlConfig.add(lbl, lblGbc);

            JTextField tf = new JTextField(20);
            String existing = existingValues.get(cfg.getId());
            if (existing != null) {
                tf.setText(existing);
            }

            GridBagConstraints tfGbc = new GridBagConstraints();
            tfGbc.gridx = 1;
            tfGbc.gridy = gridRow;
            tfGbc.fill = GridBagConstraints.HORIZONTAL;
            tfGbc.weightx = 1.0;
            tfGbc.insets = new Insets(2, 4, 2, 4);
            pnlConfig.add(tf, tfGbc);

            configTextFields.put(cfg.getId(), tf);
            gridRow++;
        }

        // Filler at bottom
        GridBagConstraints fillerGbc = new GridBagConstraints();
        fillerGbc.gridx = 0;
        fillerGbc.gridy = gridRow;
        fillerGbc.weighty = 1.0;
        pnlConfig.add(Box.createVerticalGlue(), fillerGbc);

        pnlConfig.revalidate();
        pnlConfig.repaint();
    }

    private void updatedUI(AssistantPrompt ap) {
        updatingUI = true;
        this.txtName.setText(ap.getName());
        this.cmbSubMenu.getEditor().setItem(ap.getSubMenu() != null ? ap.getSubMenu() : "");
        this.cmbRequestType.setSelectedItem(ap.getRequestType());
        this.taPrompt.setText(ap.getPrompt());
        this.taSystemPrompt.setText(ap.getSystemPrompt() != null ? ap.getSystemPrompt() : "");
        this.chkAnonymize.setSelected(ap.isAnonymize());
        updateAnonymizeCheckBox();
        this.chkLoadToolsOnDemand.setSelected(ap.isLoadToolsOnDemand());
        updateLoadToolsOnDemandCheckBox();
        this.chkScheduledOnly.setSelected(ap.isScheduledOnly());
        this.chkDefaultDocTitle.setSelected(ap.isDefaultDocTitle());
        this.chkDefaultDocKeywords.setSelected(ap.isDefaultDocKeywords());
        updateDefaultDocCheckBoxes();
        updatingUI = false;

        // Update model combo for this request type
        updateModelComboBox();

        // Set the model selection
        updatingUI = true;
        if (ap.getModelRef() != null && !ap.getModelRef().isEmpty()) {
            boolean found = false;
            for (int i = 0; i < cmbModel.getItemCount(); i++) {
                if (ap.getModelRef().equals(cmbModel.getItemAt(i))) {
                    cmbModel.setSelectedIndex(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                cmbModel.setSelectedItem(MODEL_DEFAULT);
            }
        } else {
            cmbModel.setSelectedItem(MODEL_DEFAULT);
        }
        updatingUI = false;

        // Update config panel with values from prompt
        updateConfigPanel();
    }

    @SuppressWarnings("unchecked")
    private void initComponents() {

        // === Table Panel ===
        JPanel jPanel1 = new JPanel();
        jPanel1.setBorder(BorderFactory.createTitledBorder("Prompts"));

        tblPrompts = new JTable();
        tblPrompts.setModel(new DefaultTableModel(
                new Object[][]{},
                new String[]{"Name", "zeitgesteuert", "Standard", "Untermen\u00fc", "Funktion"}
        ) {
            boolean[] canEdit = new boolean[]{false, false, false, false, false};

            @Override
            public Class<?> getColumnClass(int columnIndex) {
                if (columnIndex == COL_SCHEDULED || columnIndex == COL_DEFAULT) {
                    return Boolean.class;
                }
                return Object.class;
            }

            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit[columnIndex];
            }
        });
        tblPrompts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tblPrompts.getTableHeader().setReorderingAllowed(false);
        tblPrompts.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tblPromptsMouseClicked(evt);
            }
        });
        tblPrompts.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyReleased(java.awt.event.KeyEvent evt) {
                tblPromptsKeyReleased(evt);
            }
        });
        JScrollPane jScrollPane1 = new JScrollPane();
        jScrollPane1.setViewportView(tblPrompts);

        txtSearch = new JTextField();
        txtSearch.putClientProperty("JTextField.placeholderText", "Suche: Name, Prompt, Systemprompt");
        txtSearch.putClientProperty("JTextField.showClearButton", true);
        txtSearch.setToolTipText("Durchsucht Name, Prompt-Text und Systemprompt; mehrere Begriffe müssen alle vorkommen");
        txtSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                applySearchFilter();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                applySearchFilter();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                applySearchFilter();
            }
        });

        cmdAdd = new JButton();
        cmdAdd.setIcon(new ImageIcon(getClass().getResource("/icons/edit_add.png")));
        cmdAdd.addActionListener(e -> cmdAddActionPerformed(e));

        cmdRemove = new JButton();
        cmdRemove.setIcon(new ImageIcon(getClass().getResource("/icons/trashcan_full.png")));
        cmdRemove.addActionListener(e -> cmdRemoveActionPerformed(e));

        cmdDuplicate = new JButton();
        cmdDuplicate.setIcon(new ImageIcon(getClass().getResource("/icons16/tooloptions.png")));
        cmdDuplicate.setToolTipText("Prompt duplizieren");
        cmdDuplicate.addActionListener(e -> cmdDuplicateActionPerformed(e));

        cmdShareEmail = new JButton();
        cmdShareEmail.setIcon(new ImageIcon(getClass().getResource("/icons/mail_send.png")));
        cmdShareEmail.setToolTipText("Prompt per E-Mail teilen");
        cmdShareEmail.addActionListener(e -> cmdShareEmailActionPerformed(e));

        cmdImportJson = new JButton();
        cmdImportJson.setIcon(new ImageIcon(getClass().getResource("/icons/fileimport.png")));
        cmdImportJson.setToolTipText("Prompt aus Datei importieren");
        cmdImportJson.addActionListener(e -> cmdImportJsonActionPerformed(e));

        GroupLayout jPanel1Layout = new GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
                jPanel1Layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                        .addGroup(jPanel1Layout.createSequentialGroup()
                                .addContainerGap()
                                .addGroup(jPanel1Layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                        .addComponent(txtSearch, 150, 441, Short.MAX_VALUE)
                                        .addComponent(jScrollPane1, 150, 441, Short.MAX_VALUE))
                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                .addGroup(jPanel1Layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                        .addComponent(cmdAdd)
                                        .addComponent(cmdRemove)
                                        .addComponent(cmdDuplicate)
                                        .addComponent(cmdShareEmail)
                                        .addComponent(cmdImportJson))
                                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
                jPanel1Layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                        .addGroup(jPanel1Layout.createSequentialGroup()
                                .addContainerGap()
                                .addGroup(jPanel1Layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                        .addGroup(jPanel1Layout.createSequentialGroup()
                                                .addComponent(txtSearch, GroupLayout.PREFERRED_SIZE, GroupLayout.DEFAULT_SIZE, GroupLayout.PREFERRED_SIZE)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(jScrollPane1, GroupLayout.DEFAULT_SIZE, 528, Short.MAX_VALUE))
                                        .addGroup(jPanel1Layout.createSequentialGroup()
                                                .addComponent(cmdAdd)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(cmdRemove)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(cmdDuplicate)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.UNRELATED)
                                                .addComponent(cmdShareEmail)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(cmdImportJson)
                                                .addGap(0, 0, Short.MAX_VALUE)))
                                .addContainerGap())
        );

        // === Right side detail widgets ===
        cmdClose = new JButton();
        cmdClose.setIcon(new ImageIcon(getClass().getResource("/icons/cancel.png")));
        cmdClose.setText("Schliessen");
        cmdClose.addActionListener(e -> cmdCloseActionPerformed(e));

        JLabel jLabel1 = new JLabel("Name:");
        txtName = new JTextField();

        JLabel jLabelSubMenu = new JLabel("Untermenü:");
        cmbSubMenu = new JComboBox<>();
        cmbSubMenu.setEditable(true);
        cmbSubMenu.setToolTipText("Untermenü, in dem der Prompt erscheint; leer = oberste Ebene. Mehrere Untermenüs mit Semikolon trennen.");

        cmdSave = new JButton();
        cmdSave.setIcon(new ImageIcon(getClass().getResource("/icons/agt_action_success.png")));
        cmdSave.setText("\u00dcbernehmen");
        cmdSave.addActionListener(e -> cmdSaveActionPerformed(e));

        JLabel jLabel5 = new JLabel("Prompt - Konfiguration");
        jLabel5.setFont(jLabel5.getFont().deriveFont(jLabel5.getFont().getStyle() | java.awt.Font.BOLD, jLabel5.getFont().getSize() - 2));
        jLabel5.setForeground(new java.awt.Color(153, 153, 153));

        JLabel jLabel3 = new JLabel("Funktion:");
        JLabel jLabelModel = new JLabel("Modell:");
        JLabel jLabel11 = new JLabel("Prompt:");

        JLabel jLabel2 = new JLabel();
        jLabel2.setIcon(new ImageIcon(getClass().getResource("/icons/info.png")));
        jLabel2.setToolTipText("Es werden die Platzhalter des Vorlagensystems unterst\u00fctzt.\nAktenbezogene Platzhalter (bspw. {{AKTE_ZEICHEN}}) werden nur dann ersetzt,\nwenn der Prompt aus einer Akte heraus verwendet wird.");

        taPrompt = new JTextArea();
        taPrompt.setColumns(20);
        taPrompt.setLineWrap(true);
        taPrompt.setRows(5);
        taPrompt.setWrapStyleWord(true);
        JScrollPane jScrollPane2 = new JScrollPane();
        jScrollPane2.setViewportView(taPrompt);

        JLabel jLabelSystemPrompt = new JLabel("System Prompt:");
        JLabel jLabelSystemPromptInfo = new JLabel();
        jLabelSystemPromptInfo.setIcon(new ImageIcon(getClass().getResource("/icons/info.png")));
        jLabelSystemPromptInfo.setToolTipText("Optionaler System Prompt, der als Instruktion an das Modell gesendet wird.\nWird nur \u00fcbertragen, wenn ein Wert eingetragen ist.");

        taSystemPrompt = new JTextArea();
        taSystemPrompt.setColumns(20);
        taSystemPrompt.setLineWrap(true);
        taSystemPrompt.setRows(3);
        taSystemPrompt.setWrapStyleWord(true);
        JScrollPane jScrollPane3 = new JScrollPane();
        jScrollPane3.setViewportView(taSystemPrompt);

        cmbRequestType = new JComboBox<>();
        cmbRequestType.setModel(new DefaultComboBoxModel<>(new String[]{"Item 1", "Item 2", "Item 3", "Item 4"}));

        cmbModel = new JComboBox<>();
        cmbModel.setRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof String) {
                    setIcon(AssistantAccess.getProviderIcon((String) value));
                }
                return this;
            }
        });
        cmbModel.addItem(MODEL_DEFAULT);

        lblDeductTokens = new JLabel();
        lblDeductTokens.setFont(lblDeductTokens.getFont().deriveFont(lblDeductTokens.getFont().getSize() - 2f));
        lblDeductTokens.setForeground(new java.awt.Color(153, 153, 153));
        lblSupportsTools = new JLabel();
        lblSupportsTools.setFont(lblSupportsTools.getFont().deriveFont(lblSupportsTools.getFont().getSize() - 2f));
        lblSupportsTools.setForeground(new java.awt.Color(153, 153, 153));

        chkAnonymize = new JCheckBox("Anonymisieren");
        chkAnonymize.setToolTipText("<html>Personenbezogene Daten werden vor dem Versand an das KI-Modell durch Platzhalter ersetzt<br/>und in der Antwort wiederhergestellt. Sinnvoll vor allem f\u00fcr externe Modelle;<br/>bei lokalen Modellen kostet die Option nur Laufzeit. Die Erkennung verbraucht Tokens.<br/>Nicht verf\u00fcgbar f\u00fcr Funktionen mit Dateien (Audio, Bild, PDF).</html>");

        chkLoadToolsOnDemand = new JCheckBox("Werkzeuge bei Bedarf nachladen");
        chkLoadToolsOnDemand.setToolTipText("<html>Nur f\u00fcr Chats: Es werden zun\u00e4chst nur die Grundwerkzeuge an das KI-Modell gesendet,<br/>weitere Werkzeuggruppen l\u00e4dt das Modell bei Bedarf selbst nach. Das spart Kontext,<br/>funktioniert aber nicht mit jedem Modell zuverl\u00e4ssig.</html>");

        chkScheduledOnly = new JCheckBox("Nur zeitgesteuert ausf\u00fchrbar");
        chkScheduledOnly.setToolTipText("<html>Der Prompt wird nicht in den Men\u00fcs zum manuellen Start angeboten,<br/>sondern kann nur von zeitgesteuerten Prompts ausgef\u00fchrt werden.<br/>Er ist dann auch nicht als Standard f\u00fcr Dokumentbezeichnung oder Schlagworte wirksam.</html>");

        chkDefaultDocTitle = new JCheckBox("Standard f\u00fcr Dokumentbezeichnung");
        chkDefaultDocTitle.setToolTipText("<html>Dieser Prompt wird ausgef\u00fchrt, wenn eine Dokumentbezeichnung per KI vorgeschlagen werden soll.<br/>Nur ein Prompt kann Standard sein - beim Speichern wird die Markierung anderer Prompts entfernt.<br/>Nur f\u00fcr Chat- und Extraktions-Prompts.</html>");

        chkDefaultDocKeywords = new JCheckBox("Standard f\u00fcr Schlagworte");
        chkDefaultDocKeywords.setToolTipText("<html>Dieser Prompt wird ausgef\u00fchrt, wenn Schlagworte f\u00fcr Dokumente per KI vorgeschlagen werden sollen.<br/>Nur ein Prompt kann Standard sein - beim Speichern wird die Markierung anderer Prompts entfernt.<br/>Nur f\u00fcr Chat- und Extraktions-Prompts.</html>");

        JLabel jLabelModelDesc = new JLabel();
        taModelDescription = new JTextArea();
        taModelDescription.setColumns(20);
        taModelDescription.setLineWrap(true);
        taModelDescription.setWrapStyleWord(true);
        taModelDescription.setRows(3);
        taModelDescription.setEditable(false);
        JScrollPane jScrollPaneModelDesc = new JScrollPane();
        jScrollPaneModelDesc.setViewportView(taModelDescription);

        // === Config panel ===
        pnlConfig = new JPanel();
        pnlConfig.setLayout(new GridBagLayout());
        JScrollPane configScrollPane = new JScrollPane(pnlConfig);
        configScrollPane.setBorder(BorderFactory.createTitledBorder("Modell-Konfiguration"));

        // === Main Layout: prompt table left, details right ===
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setTitle("Assistent Ingo - eigene Prompts");

        JPanel pnlDetails = new JPanel();
        GroupLayout layout = new GroupLayout(pnlDetails);
        pnlDetails.setLayout(layout);
        layout.setHorizontalGroup(
                layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                        .addGroup(layout.createSequentialGroup()
                                .addContainerGap()
                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                        .addGroup(layout.createSequentialGroup()
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(jLabel1)
                                                        .addComponent(jLabelSubMenu)
                                                        .addComponent(jLabel3)
                                                        .addComponent(jLabelModel)
                                                        .addComponent(jLabelModelDesc)
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addComponent(jLabel11)
                                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                                .addComponent(jLabel2))
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addComponent(jLabelSystemPrompt)
                                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                                .addComponent(jLabelSystemPromptInfo)))
                                                .addGap(10, 10, 10)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(txtName)
                                                        .addComponent(cmbSubMenu, GroupLayout.Alignment.TRAILING, 0, GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                                        .addComponent(jScrollPane2)
                                                        .addComponent(jScrollPane3)
                                                        .addComponent(cmbRequestType, GroupLayout.Alignment.TRAILING, 0, GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                                        .addComponent(cmbModel, GroupLayout.Alignment.TRAILING, 0, GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addComponent(lblDeductTokens)
                                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                                .addComponent(lblSupportsTools))
                                                        .addComponent(chkAnonymize)
                                                        .addComponent(chkLoadToolsOnDemand)
                                                        .addComponent(chkScheduledOnly)
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addComponent(chkDefaultDocTitle)
                                                                .addPreferredGap(LayoutStyle.ComponentPlacement.UNRELATED)
                                                                .addComponent(chkDefaultDocKeywords))
                                                        .addComponent(jScrollPaneModelDesc)))
                                        .addComponent(configScrollPane)
                                        .addGroup(layout.createSequentialGroup()
                                                .addComponent(jLabel5)
                                                .addGap(0, 421, Short.MAX_VALUE))
                                        .addGroup(GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                                                .addGap(0, 0, Short.MAX_VALUE)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(cmdClose, GroupLayout.Alignment.TRAILING)
                                                        .addComponent(cmdSave, GroupLayout.Alignment.TRAILING))))
                                .addContainerGap())
        );
        layout.setVerticalGroup(
                layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                        .addGroup(layout.createSequentialGroup()
                                .addContainerGap()
                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                        .addGroup(layout.createSequentialGroup()
                                                .addComponent(jLabel5)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.BASELINE)
                                                        .addComponent(txtName, GroupLayout.PREFERRED_SIZE, GroupLayout.DEFAULT_SIZE, GroupLayout.PREFERRED_SIZE)
                                                        .addComponent(jLabel1))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.BASELINE)
                                                        .addComponent(jLabelSubMenu)
                                                        .addComponent(cmbSubMenu, GroupLayout.PREFERRED_SIZE, GroupLayout.DEFAULT_SIZE, GroupLayout.PREFERRED_SIZE))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.BASELINE)
                                                        .addComponent(jLabel3)
                                                        .addComponent(cmbRequestType, GroupLayout.PREFERRED_SIZE, GroupLayout.DEFAULT_SIZE, GroupLayout.PREFERRED_SIZE))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.BASELINE)
                                                        .addComponent(jLabelModel)
                                                        .addComponent(cmbModel, GroupLayout.PREFERRED_SIZE, GroupLayout.DEFAULT_SIZE, GroupLayout.PREFERRED_SIZE))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.CENTER)
                                                        .addComponent(lblDeductTokens)
                                                        .addComponent(lblSupportsTools))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(chkAnonymize)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(chkLoadToolsOnDemand)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(chkScheduledOnly)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.BASELINE)
                                                        .addComponent(chkDefaultDocTitle)
                                                        .addComponent(chkDefaultDocKeywords))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(jScrollPaneModelDesc, GroupLayout.PREFERRED_SIZE, 80, GroupLayout.PREFERRED_SIZE)
                                                        .addComponent(jLabelModelDesc))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(jScrollPane2, GroupLayout.DEFAULT_SIZE, 200, Short.MAX_VALUE)
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                                        .addComponent(jLabel11)
                                                                        .addComponent(jLabel2))
                                                                .addGap(0, 0, Short.MAX_VALUE)))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                        .addComponent(jScrollPane3, GroupLayout.DEFAULT_SIZE, 80, Short.MAX_VALUE)
                                                        .addGroup(layout.createSequentialGroup()
                                                                .addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING)
                                                                        .addComponent(jLabelSystemPrompt)
                                                                        .addComponent(jLabelSystemPromptInfo))
                                                                .addGap(0, 0, Short.MAX_VALUE)))
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(configScrollPane, GroupLayout.DEFAULT_SIZE, 150, Short.MAX_VALUE)
                                                .addPreferredGap(LayoutStyle.ComponentPlacement.RELATED)
                                                .addComponent(cmdSave)
                                                .addGap(18, 18, 18)
                                                .addComponent(cmdClose)))
                                .addContainerGap())
        );

        splitMain = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, jPanel1, pnlDetails);
        splitMain.setResizeWeight(0.4);
        splitMain.setContinuousLayout(true);
        // same look as the other assistant dialogs: slim dark divider, no one-touch arrows, no border
        ComponentUtils.decorateSplitPane(splitMain);
        getContentPane().setLayout(new java.awt.BorderLayout());
        getContentPane().add(splitMain, java.awt.BorderLayout.CENTER);

        pack();
        this.initSplitPaneDivider(pnlDetails);
        ComponentUtils.persistSplitPaneRatio(splitMain, this.getClass(), "splitMain");
    }

    /**
     * Places the divider of the main split pane once the pane has its real width: at the stored
     * ratio (default 40 % for the prompt list), but never so far right that the details on the
     * right side do not fit completely.
     *
     * @param pnlDetails the details panel on the right side
     */
    private void initSplitPaneDivider(JPanel pnlDetails) {
        double storedRatio = DEFAULT_SPLIT_RATIO;
        try {
            String ratioStr = ClientSettings.getInstance().getConfiguration("split.ratio." + this.getClass().getName() + ".splitMain", "");
            if (!ratioStr.isEmpty()) {
                storedRatio = Double.parseDouble(ratioStr);
            }
        } catch (Exception ex) {
            log.warn("Invalid divider ratio for the prompt dialog, using the default", ex);
        }
        final double ratio = (storedRatio > 0.05 && storedRatio < 0.95) ? storedRatio : DEFAULT_SPLIT_RATIO;
        splitMain.addComponentListener(new java.awt.event.ComponentAdapter() {
            private boolean applied = false;

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                int width = splitMain.getWidth();
                if (applied || width <= 0) {
                    return;
                }
                applied = true;
                int location = (int) (width * ratio);
                // the details need their preferred width; the list keeps at least its minimum
                int maxLocation = width - pnlDetails.getPreferredSize().width - splitMain.getDividerSize()
                        - splitMain.getInsets().left - splitMain.getInsets().right;
                int minLocation = MIN_LIST_WIDTH;
                location = Math.min(location, maxLocation);
                location = Math.max(location, minLocation);
                splitMain.setDividerLocation(location);
            }
        });
    }


    private void cmdCloseActionPerformed(java.awt.event.ActionEvent evt) {
        this.setVisible(false);
        this.dispose();
    }

    private void tblPromptsMouseClicked(java.awt.event.MouseEvent evt) {
        if (evt.getClickCount() == 1 && !evt.isConsumed()) {
            int row = this.tblPrompts.getSelectedRow();
            if (row < 0) {
                this.resetDetails();
            } else {
                AssistantPrompt ap = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);
                this.updatedUI(ap);
            }
        }
    }

    private void cmdAddActionPerformed(java.awt.event.ActionEvent evt) {
        Object newNameObject = JOptionPane.showInputDialog(this, "Anzeigename: ", "Neuen Prompt anlegen", JOptionPane.QUESTION_MESSAGE, null, null, "neuer Prompt");
        if (newNameObject == null) {
            return;
        }

        ClientSettings settings = ClientSettings.getInstance();
        try {
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

            AssistantPrompt ap = new AssistantPrompt();
            ap.setName(newNameObject.toString());
            ap.setSubMenu(getSubMenuValue());
            ap.setRequestType(this.cmbRequestType.getSelectedItem().toString());
            ap.setPrompt(this.taPrompt.getText());

            // System Prompt
            String sp = taSystemPrompt.getText().trim();
            ap.setSystemPrompt(sp.isEmpty() ? null : sp);

            // Model and config
            String selectedModel = (String) cmbModel.getSelectedItem();
            if (selectedModel != null && !MODEL_DEFAULT.equals(selectedModel)) {
                ap.setModelRef(selectedModel);
            }
            ap.setConfiguration(collectConfigValues());
            ap.setAnonymize(isAnonymizeSelected());
            ap.setLoadToolsOnDemand(isLoadToolsOnDemandSelected());
            ap.setScheduledOnly(this.chkScheduledOnly.isSelected());
            ap.setDefaultDocTitle(isDefaultDocTitleSelected());
            ap.setDefaultDocKeywords(isDefaultDocKeywordsSelected());

            AssistantPrompt savedPrompt = locator.lookupIntegrationServiceRemote().addAssistantPrompt(ap);
            AssistantAccess.getInstance().flushCustomPrompts();
            this.syncDefaultFlags(savedPrompt);

            ((DefaultTableModel) this.tblPrompts.getModel()).addRow(toRow(savedPrompt));
            this.selectLastModelRow();
            this.refreshSubMenuModel();

        } catch (Exception ex) {
            log.error("Error creating new prompt", ex);
            JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    private void cmdSaveActionPerformed(java.awt.event.ActionEvent evt) {
        int row = this.tblPrompts.getSelectedRow();

        if (row >= 0) {
            AssistantPrompt ap = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);
            ap.setName(this.txtName.getText());
            ap.setSubMenu(getSubMenuValue());
            ap.setRequestType(this.cmbRequestType.getSelectedItem().toString());
            ap.setPrompt(this.taPrompt.getText());

            // System Prompt
            String sp = taSystemPrompt.getText().trim();
            ap.setSystemPrompt(sp.isEmpty() ? null : sp);

            // Model
            String selectedModel = (String) cmbModel.getSelectedItem();
            if (selectedModel != null && !MODEL_DEFAULT.equals(selectedModel)) {
                ap.setModelRef(selectedModel);
            } else {
                ap.setModelRef(null);
            }

            // Configuration
            String configStr = collectConfigValues();
            ap.setConfiguration(configStr.isEmpty() ? null : configStr);
            ap.setAnonymize(isAnonymizeSelected());
            ap.setLoadToolsOnDemand(isLoadToolsOnDemandSelected());
            ap.setScheduledOnly(this.chkScheduledOnly.isSelected());
            ap.setDefaultDocTitle(isDefaultDocTitleSelected());
            ap.setDefaultDocKeywords(isDefaultDocKeywordsSelected());

            ClientSettings settings = ClientSettings.getInstance();
            try {
                JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

                AssistantPrompt savedPrompt = locator.lookupIntegrationServiceRemote().updateAssistantPrompt(ap);
                AssistantAccess.getInstance().flushCustomPrompts();
                row = this.tblPrompts.convertRowIndexToModel(row);
                ((DefaultTableModel) this.tblPrompts.getModel()).setValueAt(savedPrompt, row, 0);
                ((DefaultTableModel) this.tblPrompts.getModel()).setValueAt(savedPrompt.getSubMenu() != null ? savedPrompt.getSubMenu() : "", row, COL_SUBMENU);
                ((DefaultTableModel) this.tblPrompts.getModel()).setValueAt(savedPrompt.getRequestType(), row, COL_FUNCTION);
                ((DefaultTableModel) this.tblPrompts.getModel()).setValueAt(savedPrompt.isScheduledOnly(), row, COL_SCHEDULED);
                ((DefaultTableModel) this.tblPrompts.getModel()).setValueAt(isDefaultPrompt(savedPrompt), row, COL_DEFAULT);
                this.syncDefaultFlags(savedPrompt);
                this.refreshSubMenuModel();

            } catch (Exception ex) {
                log.error("Error updating prompt", ex);
                JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            }
            AssistantAccess.getInstance().resetCapabilities();
        }
    }

    private void cmdRemoveActionPerformed(java.awt.event.ActionEvent evt) {
        int row = this.tblPrompts.getSelectedRow();

        if (row >= 0) {
            AssistantPrompt ap = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);
            ClientSettings settings = ClientSettings.getInstance();
            try {
                JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

                locator.lookupIntegrationServiceRemote().removeAssistantPrompt(ap);
                AssistantAccess.getInstance().flushCustomPrompts();
                row = this.tblPrompts.convertRowIndexToModel(row);
                ((DefaultTableModel) this.tblPrompts.getModel()).removeRow(row);

                this.resetDetails();
            } catch (Exception ex) {
                log.error("Error removing prompt", ex);
                JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void cmdDuplicateActionPerformed(java.awt.event.ActionEvent evt) {
        int row = this.tblPrompts.getSelectedRow();
        if (row < 0) {
            return;
        }

        AssistantPrompt source = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);

        ClientSettings settings = ClientSettings.getInstance();
        try {
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

            AssistantPrompt ap = new AssistantPrompt();
            ap.setName(source.getName() + " (Kopie)");
            ap.setSubMenu(source.getSubMenu());
            ap.setRequestType(source.getRequestType());
            ap.setPrompt(source.getPrompt());
            ap.setSystemPrompt(source.getSystemPrompt());
            ap.setModelRef(source.getModelRef());
            ap.setConfiguration(source.getConfiguration());
            ap.setAnonymize(source.isAnonymize());
            ap.setLoadToolsOnDemand(source.isLoadToolsOnDemand());
            ap.setScheduledOnly(source.isScheduledOnly());
            // a copy does not take over the default for titles / keywords
            ap.setDefaultDocTitle(false);
            ap.setDefaultDocKeywords(false);

            AssistantPrompt savedPrompt = locator.lookupIntegrationServiceRemote().addAssistantPrompt(ap);
            AssistantAccess.getInstance().flushCustomPrompts();

            ((DefaultTableModel) this.tblPrompts.getModel()).addRow(toRow(savedPrompt));
            this.selectLastModelRow();
            this.updatedUI(savedPrompt);

        } catch (Exception ex) {
            log.error("Error duplicating prompt", ex);
            JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    private void tblPromptsKeyReleased(java.awt.event.KeyEvent evt) {
        int row = this.tblPrompts.getSelectedRow();
        if (row < 0) {
            this.resetDetails();
        } else {
            AssistantPrompt ap = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);
            this.updatedUI(ap);
        }
    }

    private String exportPromptToJson(AssistantPrompt ap, boolean[] apiKeyRemoved) {
        JsonObject json = new JsonObject();
        json.put("name", ap.getName());
        json.put("subMenu", ap.getSubMenu());
        json.put("requestType", ap.getRequestType());
        json.put("prompt", ap.getPrompt());
        json.put("systemPrompt", ap.getSystemPrompt());
        json.put("modelRef", ap.getModelRef());
        json.put("anonymize", ap.isAnonymize());
        json.put("loadToolsOnDemand", ap.isLoadToolsOnDemand());
        json.put("scheduledOnly", ap.isScheduledOnly());
        json.put("defaultDocTitle", ap.isDefaultDocTitle());
        json.put("defaultDocKeywords", ap.isDefaultDocKeywords());

        String configuration = ap.getConfiguration();
        if (configuration != null && !configuration.isEmpty()) {
            List<ConfigurationData> cfgData = ConfigurationUtils.fromProperties(configuration);
            for (ConfigurationData cd : cfgData) {
                if (cd.getId().toLowerCase().contains("api-key") || cd.getId().toLowerCase().contains("api key")) {
                    cd.setValue("<BITTE EINGEBEN>");
                    apiKeyRemoved[0] = true;
                }
            }
            configuration = ConfigurationUtils.toProperties(cfgData);
        }
        json.put("configuration", configuration);

        return Jsoner.prettyPrint(Jsoner.serialize(json));
    }

    private void cmdShareEmailActionPerformed(java.awt.event.ActionEvent evt) {
        int row = this.tblPrompts.getSelectedRow();
        if (row < 0) {
            return;
        }

        AssistantPrompt ap = (AssistantPrompt) this.tblPrompts.getValueAt(row, 0);

        try {
            boolean[] apiKeyRemoved = new boolean[]{false};
            String jsonString = exportPromptToJson(ap, apiKeyRemoved);

            if (apiKeyRemoved[0]) {
                JOptionPane.showMessageDialog(this, "Der API-Key wurde automatisch entfernt und durch <BITTE EINGEBEN> ersetzt.", "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            }

            String safeName = ap.getName().replaceAll("[^a-zA-Z0-9_\\-]", "_");
            String tmpUrl = FileUtils.createTempFile("prompt_" + safeName + ".json", jsonString.getBytes("UTF-8"));

            this.setVisible(false);
            this.dispose();

            SendEmailFrame dlg = new SendEmailFrame(false);
            dlg.addAttachment(tmpUrl, "");
            dlg.setSubject("j-lawyer - Prompt: " + ap.getName());
            dlg.setBody("Anbei ein Prompt für den Assistenten Ingo in j-lawyer.org-Installationen. Ein Import ist im Menü \"Einstellungen\" - \"Assistent Ingo\" - \"eigene Prompts\" möglich.\n\n", "", "text/plain");
            FrameUtils.centerFrame(dlg, null);
            EditorsRegistry.getInstance().registerFrame(dlg);
            dlg.setVisible(true);

        } catch (Exception ex) {
            log.error("Error sharing prompt via email", ex);
            JOptionPane.showMessageDialog(this, ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    private void cmdImportJsonActionPerformed(java.awt.event.ActionEvent evt) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("JSON-Dateien", "json"));
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        try {
            File file = chooser.getSelectedFile();
            String content = new String(Files.readAllBytes(file.toPath()), "UTF-8");
            JsonObject json = (JsonObject) Jsoner.deserialize(content);

            String name = json.getStringOrDefault(Jsoner.mintJsonKey("name", null));
            String requestType = json.getStringOrDefault(Jsoner.mintJsonKey("requestType", null));
            String modelRef = json.getStringOrDefault(Jsoner.mintJsonKey("modelRef", null));

            if (name == null || name.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "Die JSON-Datei enthält keinen gültigen Wert für 'name'.", com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (requestType == null || requestType.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "Die JSON-Datei enthält keinen gültigen Wert für 'requestType'.", com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (modelRef == null || modelRef.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "Die JSON-Datei enthält keinen gültigen Wert für 'modelRef'.", com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
                return;
            }

            AssistantPrompt ap = new AssistantPrompt();
            ap.setName(name + " (importiert)");
            ap.setRequestType(requestType);
            ap.setModelRef(modelRef);

            String prompt = json.getStringOrDefault(Jsoner.mintJsonKey("prompt", null));
            if (prompt != null && !prompt.isEmpty()) {
                ap.setPrompt(prompt);
            }

            String systemPrompt = json.getStringOrDefault(Jsoner.mintJsonKey("systemPrompt", null));
            if (systemPrompt != null && !systemPrompt.isEmpty()) {
                ap.setSystemPrompt(systemPrompt);
            }

            String subMenu = json.getStringOrDefault(Jsoner.mintJsonKey("subMenu", null));
            if (subMenu != null && !subMenu.trim().isEmpty()) {
                ap.setSubMenu(subMenu.trim());
            }

            String configuration = json.getStringOrDefault(Jsoner.mintJsonKey("configuration", null));
            if (configuration != null && !configuration.isEmpty()) {
                ap.setConfiguration(configuration);
            }

            Object anonymize = json.get("anonymize");
            ap.setAnonymize(Boolean.TRUE.equals(anonymize) && !isFileRequestType(requestType));

            Object loadToolsOnDemand = json.get("loadToolsOnDemand");
            ap.setLoadToolsOnDemand(Boolean.TRUE.equals(loadToolsOnDemand) && AiCapability.REQUESTTYPE_CHAT.equals(requestType));

            ap.setScheduledOnly(Boolean.TRUE.equals(json.get("scheduledOnly")));
            ap.setDefaultDocTitle(Boolean.TRUE.equals(json.get("defaultDocTitle")) && isMetadataRequestType(requestType));
            ap.setDefaultDocKeywords(Boolean.TRUE.equals(json.get("defaultDocKeywords")) && isMetadataRequestType(requestType));

            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            AssistantPrompt savedPrompt = locator.lookupIntegrationServiceRemote().addAssistantPrompt(ap);
            AssistantAccess.getInstance().flushCustomPrompts();
            this.syncDefaultFlags(savedPrompt);

            ((DefaultTableModel) this.tblPrompts.getModel()).addRow(toRow(savedPrompt));
            this.selectLastModelRow();
            this.refreshSubMenuModel();
            this.updatedUI(savedPrompt);

        } catch (Exception ex) {
            log.error("Error importing prompt from JSON", ex);
            JOptionPane.showMessageDialog(this, "Fehler beim Importieren: " + ex.getMessage(), com.jdimension.jlawyer.client.utils.DesktopUtils.POPUP_TITLE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    private String collectConfigValues() {
        if (configTextFields.isEmpty()) {
            return "";
        }
        List<ConfigurationData> configs = new ArrayList<>();
        for (Map.Entry<String, JTextField> entry : configTextFields.entrySet()) {
            String val = entry.getValue().getText();
            if (val != null && !val.isEmpty()) {
                ConfigurationData cd = new ConfigurationData();
                cd.setId(entry.getKey());
                cd.setValue(val);
                configs.add(cd);
            }
        }
        return ConfigurationUtils.toProperties(configs);
    }
}
