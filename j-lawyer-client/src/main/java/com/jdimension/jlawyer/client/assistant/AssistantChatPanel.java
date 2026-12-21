package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.ai.AiCapability;
import com.jdimension.jlawyer.ai.AiModel;
import com.jdimension.jlawyer.ai.AiRequestStatus;
import com.jdimension.jlawyer.ai.AiResponse;
import com.jdimension.jlawyer.ai.ChatWordCounter;
import com.jdimension.jlawyer.ai.ConfigurationData;
import com.jdimension.jlawyer.ai.ConfigurationUtils;
import com.jdimension.jlawyer.ai.InputData;
import com.jdimension.jlawyer.ai.Message;
import com.jdimension.jlawyer.ai.OutputData;
import com.jdimension.jlawyer.ai.Parameter;
import com.jdimension.jlawyer.ai.ParameterData;
import com.jdimension.jlawyer.ai.ToolCall;
import com.jdimension.jlawyer.ai.ToolDefinition;
import com.jdimension.jlawyer.persistence.AssistantPrompt;
import com.jdimension.jlawyer.client.editors.EditorsRegistry;
import com.jdimension.jlawyer.client.events.AiChatSavedEvent;
import com.jdimension.jlawyer.client.events.EventBroker;
import com.jdimension.jlawyer.client.editors.files.ArchiveFilePanel;
import com.jdimension.jlawyer.client.settings.ClientSettings;
import com.jdimension.jlawyer.client.settings.UserSettings;
import com.jdimension.jlawyer.client.utils.AudioUtils;
import com.jdimension.jlawyer.client.utils.ComponentUtils;
import com.jdimension.jlawyer.client.utils.FileUtils;
import com.jdimension.jlawyer.client.utils.FrameUtils;
import com.jdimension.jlawyer.client.utils.TemplatesUtil;
import com.jdimension.jlawyer.client.utils.ThreadUtils;
import com.jdimension.jlawyer.persistence.AddressBean;
import com.jdimension.jlawyer.persistence.AppUserBean;
import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.AssistantConfig;
import com.jdimension.jlawyer.persistence.PartyTypeBean;
import com.jdimension.jlawyer.pojo.PartiesTriplet;
import com.jdimension.jlawyer.services.AiChatSaveResult;
import com.jdimension.jlawyer.services.AiChatSummary;
import com.jdimension.jlawyer.services.JLawyerServiceLocator;
import com.jdimension.jlawyer.client.utils.DesktopUtils;
import com.jdimension.jlawyer.client.utils.EditorNavigationUtils;
import com.jdimension.jlawyer.client.utils.SelectAttachmentDialog;
import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.services.ArchiveFileServiceRemote;
import com.jdimension.jlawyer.services.IntegrationServiceRemote;
import com.formdev.flatlaf.ui.FlatLineBorder;
import java.io.File;
import java.nio.file.Files;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.apache.log4j.Logger;
import themes.colors.DefaultColorTheme;

/**
 * Modern chat-style dialog for AI assistant interactions.
 * Replaces the older AssistantChatDialog with a layout similar to ChatGPT/Claude:
 * messages in the center, input at the bottom.
 *
 * @author jens
 */
public class AssistantChatPanel extends JDialog {

    private static final Logger log = Logger.getLogger(AssistantChatPanel.class.getName());

    private AssistantConfig config = null;
    private AiCapability capability = null;
    private AssistantInputAdapter inputAdapter = null;

    private AiRequestStatus result = null;

    private boolean interrupted = false;
    // groups the tool calls of the running request, only accessed on the EDT
    private ToolCallGroupPanel activeToolGroup = null;

    // variables for transcription
    private boolean isRecording = false;
    private AiCapability transcribeCapability = null;
    private AssistantConfig transcribeConfig = null;
    private AudioUtils.MicrophoneLine targetDataLine;
    private ByteArrayOutputStream byteArrayOutputStream;
    private Color cmdTranscribeOriginalBackground = null;

    // variables used for placeholder support in prompts
    private List<PartyTypeBean> allPartyTypes = null;
    private Collection<String> formPlaceHolders = null;
    private HashMap<String, String> formPlaceHolderValues = null;
    private AppUserBean caseLawyer = null;
    private AppUserBean caseAssistant = null;
    private List<PartiesTriplet> parties = new ArrayList<>();
    private ArchiveFileBean selectedCase = null;

    // used for calling document creation dialog
    private ArchiveFilePanel caseView = null;

    // cache incoming and outgoing messages
    private List<Message> messages = new ArrayList<>();

    // tool calling support
    private final ToolRegistry toolRegistry = new ToolRegistry();
    private boolean modelSupportsTools = false;

    // static cache for assistant models to avoid repeated server calls
    private static Map<AssistantConfig, List<AiModel>> cachedModels = null;

    private String initialPrompt = "";

    // tracks whether the first message has been sent (to include input data)
    private boolean isFirstMessage = true;

    // context texts (document texts, case reference, mail content...) that were appended to user
    // messages of this conversation - left out when the chat is taken over as markdown
    private final List<String> injectedContexts = java.util.Collections.synchronizedList(new ArrayList<>());

    // the stored chat this conversation is saved to; replaced by a new reference on reset, so a
    // save still pending for the previous conversation cannot attach itself to the new one
    private StoredChatRef storedChat = new StoredChatRef();
    // saves run one after another, so each save is based on the version the previous one returned
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor();
    private boolean forkNoticeShown = false;

    private static final class StoredChatRef {

        private volatile AiChatSummary chat = null;
        // conversation id for anonymized requests: the same for all rounds of a chat session, so
        // the server reuses its cache and does not anonymize the history again
        private final String conversationId = AssistantAccess.newConversationId();
        // a new chat is named by the AI model once, when it is finished (dialog closed or chat
        // reset); stored chats that are continued keep their title (event dispatch thread only)
        private boolean titleRequested = false;
    }

    // UI components
    private JPanel pnlTitle;
    private JLabel lblRequestType;
    private JButton cmdPrompt;
    private JButton cmdResetChat;
    private JLabel lblContextToggle;
    private JPanel pnlContextContent;
    private JTextArea taInputString;
    private JPanel pnlParameters;
    private JScrollPane scrollMessages;
    private JPanel pnlMessages;
    private JProgressBar progress;
    private IngoStatusLine statusLine;
    private JTextArea taPrompt;
    private JButton cmdSubmit;
    private JButton cmdInterrupt;
    private JButton cmdAttach;
    private JButton cmdTranscribe;
    private JComboBox<String> cmbDevices;
    private JButton cmdClose;
    private JButton cmdProcessOutput;
    private JButton cmdNewDocument;
    private JButton cmdCopy;
    private JLabel lblSupportsTools;
    private AnonymizationStatusLabel lblAnonymization;
    private JLabel lblWordCount;
    private JLabel lblIcon;
    private JPanel pnlPlaceholder;
    private JPopupMenu popAssistant;
    private JPanel bottomPanel;

    public AssistantChatPanel(ArchiveFileBean selectedCase, AssistantConfig config, AiCapability c, AssistantInputAdapter inputAdapter, JDialog parent, boolean modal) {
        super(parent, modal);
        this.initialize(selectedCase, config, c, inputAdapter);
    }

    public AssistantChatPanel(ArchiveFileBean selectedCase, AssistantConfig config, AiCapability c, AssistantInputAdapter inputAdapter, JFrame parent, boolean modal) {
        super(parent, modal);
        this.initialize(selectedCase, config, c, inputAdapter);
    }

    private void initialize(ArchiveFileBean selectedCase, AssistantConfig config, AiCapability c, AssistantInputAdapter inputAdapter) {
        buildUI();

        this.scrollMessages.getVerticalScrollBar().setUnitIncrement(32);

        if (inputAdapter != null && inputAdapter instanceof ArchiveFilePanel) {
            this.caseView = (ArchiveFilePanel) inputAdapter;
        }
        this.cmdNewDocument.setEnabled(this.caseView != null);

        this.config = config;
        this.capability = c;
        this.inputAdapter = inputAdapter;
        // only a flow adapter can take over the result - hide the button for pure input adapters
        this.cmdProcessOutput.setVisible(inputAdapter instanceof AssistantFlowAdapter);

        javax.swing.Icon providerIcon = AssistantAccess.getProviderIcon32(c.getModelRef());
        if (providerIcon != null) {
            this.lblIcon.setIcon(providerIcon);
        }

        // Check if selected model supports tool calling
        if (AiCapability.REQUESTTYPE_CHAT.equals(c.getRequestType()) && c.getModelRef() != null) {
            try {
                if (cachedModels == null) {
                    ClientSettings cs = ClientSettings.getInstance();
                    JLawyerServiceLocator loc = JLawyerServiceLocator.getInstance(cs.getLookupProperties());
                    cachedModels = loc.lookupIntegrationServiceRemote().getAssistantModels();
                }
                for (List<AiModel> models : cachedModels.values()) {
                    for (AiModel m : models) {
                        if (m.getName().equals(c.getModelRef()) && m.isSupportsTools()) {
                            this.modelSupportsTools = true;
                            break;
                        }
                    }
                    if (this.modelSupportsTools) {
                        break;
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not check model tool support", ex);
            }
        }

        this.selectedCase = selectedCase;
        if (this.selectedCase != null) {
            try {
                ClientSettings settings = ClientSettings.getInstance();
                JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

                this.allPartyTypes = locator.lookupSystemManagementRemote().getPartyTypes();
                try {
                    this.caseAssistant = locator.lookupSystemManagementRemote().getUser(this.selectedCase.getAssistant());
                } catch (Exception ex) {
                }
                try {
                    this.caseLawyer = locator.lookupSystemManagementRemote().getUser(this.selectedCase.getLawyer());
                } catch (Exception ex) {
                }
                this.formPlaceHolders = locator.lookupFormsServiceRemote().getPlaceHoldersForCase(this.selectedCase.getId());
                this.formPlaceHolderValues = locator.lookupFormsServiceRemote().getPlaceHolderValuesForCase(this.selectedCase.getId());

                try {
                    List<ArchiveFileAddressesBean> involved = locator.lookupArchiveFileServiceRemote().getInvolvementDetailsForCase(this.selectedCase.getId(), false);
                    for (ArchiveFileAddressesBean aab : involved) {
                        parties.add(new PartiesTriplet(aab.getAddressKey(), aab.getReferenceType(), aab));
                    }
                } catch (Exception ex) {
                    log.error("Could not load involvements for case " + this.selectedCase.getId(), ex);
                }

            } catch (Exception ex) {
                log.error("Error getting data for case " + selectedCase.getId(), ex);
                ThreadUtils.showErrorDialog(this, "Fehler beim Laden der Akteninformationen", "Akteninformationen laden");
            }
        }

        this.taPrompt.setEnabled(false);
        if (c.getDefaultPrompt() != null && c.getDefaultPrompt().getDefaultPrompt() != null) {
            if (!c.getDefaultPrompt().getDefaultPrompt().contains("{{")) {
                this.taPrompt.setText(c.getDefaultPrompt().getDefaultPrompt());
            } else {
                HashMap<String, Object> placeHolders = TemplatesUtil.getPlaceHolderValues(c.getDefaultPrompt().getDefaultPrompt(), selectedCase, this.parties, null, null, this.allPartyTypes, this.formPlaceHolders, this.formPlaceHolderValues, this.caseLawyer, this.caseAssistant);
                String promptWithValues = TemplatesUtil.replacePlaceHolders(c.getDefaultPrompt().getDefaultPrompt(), placeHolders);
                this.taPrompt.setText(promptWithValues);
            }
            this.initialPrompt = this.taPrompt.getText();
            this.taPrompt.setEnabled(true);
        } else if (c.isCustomPrompts()) {
            this.taPrompt.setEnabled(true);
        }

        this.pnlParameters.setLayout(new GridLayout(this.capability.getParameters().size(), 2, 6, 6));
        for (Parameter p : this.capability.getParameters()) {
            this.pnlParameters.add(new JLabel(p.getName()));
            if (p.getList() != null && p.getList().length() > 0) {
                Vector<String> v = new Vector<>(Arrays.asList(p.getList().split(",")));
                JComboBox<String> combo = new JComboBox<>(v);
                combo.setEditable(false);
                combo.setSelectedItem(p.getDefaultValue());
                this.pnlParameters.add(combo);
            } else {
                JTextField tf = new JTextField();
                tf.setText(p.getDefaultValue());
                this.pnlParameters.add(tf);
            }
        }

        this.lblRequestType.setText(c.getName() + " (" + c.getDescription() + ")");

        this.lblSupportsTools.setIcon(new ImageIcon(getClass().getResource("/icons16/material/smart_toy_20dp_DE313B_FILL0_wght400_GRAD0_opsz20.png")));
        this.lblSupportsTools.setToolTipText("nicht agentenfähig - keine Werkzeugunterstützung");
        
        if (AiCapability.REQUESTTYPE_CHAT.equals(c.getRequestType()) && c.getModelRef() != null) {
            if (this.modelSupportsTools) {
                this.lblSupportsTools.setIcon(new ImageIcon(getClass().getResource("/icons16/material/smart_toy_20dp_97BF0D_FILL0_wght400_GRAD0_opsz20.png")));
                this.lblSupportsTools.setToolTipText("agentenfähig - unterstützt Werkzeuge");
            }
            
        }
        this.lblSupportsTools.revalidate();
        this.lblSupportsTools.repaint();

        this.lblAnonymization.setup(config, c.isAnonymize());

        if (this.modelSupportsTools) {
            pnlPlaceholder = new JPanel(new GridBagLayout());
            pnlPlaceholder.setBackground(Color.WHITE);
            pnlPlaceholder.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
            pnlPlaceholder.setAlignmentX(0.5f);

            boolean hasAiRole = UserSettings.getInstance().getUserRoles(
                    UserSettings.getInstance().getCurrentUser().getPrincipalId()
            ).contains("aiAgentRole");

            JLabel lblPlaceholder;
            if (hasAiRole) {
                lblPlaceholder = new JLabel(
                    "<html><center>"
                    + "<span style='font-size:24pt;color:#787878;'>"
                    + "Ingo erledigt Routinearbeiten - einfach ausprobieren:<br>"
                    + "<i>\"Welche Funktionen kannst Du aufrufen?\"</i>"
                    + "<br><br>"
                    + "Beispiel:<br>"
                    + "<i>\"Ermittle die heutigen offenen Termine und Fristen<br>"
                    + "und erstelle mir eine Agenda.<br>"
                    + "Priorisiere anhand der Formulierungen.\"</i>"
                    + "</span>"
                    + "</center></html>"
                );
            } else {
                lblPlaceholder = new JLabel(
                    "<html><center>"
                    + "<span style='font-size:24pt;color:#DE313B;'>"
                    + "Keine Berechtigung für KI-Agentenfunktionen.<br>"
                    + "Bitte wenden Sie sich an Ihren Administrator."
                    + "</span>"
                    + "</center></html>"
                );
            }

            lblPlaceholder.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
            pnlPlaceholder.add(lblPlaceholder, new GridBagConstraints());
            pnlMessages.add(Box.createVerticalGlue());
            pnlMessages.add(pnlPlaceholder);
            pnlMessages.add(Box.createVerticalGlue());
        }

        this.taInputString.setText("");
        boolean hasInputData = false;
        for (InputData i : inputAdapter.getInputs(c)) {
            if (InputData.TYPE_STRING.equalsIgnoreCase(i.getType())) {
                this.taInputString.append(i.getStringData());
                this.taInputString.append(System.lineSeparator());
                hasInputData = true;
            }
        }

        // Hide context toggle if there is no input data
        if (!hasInputData) {
            this.lblContextToggle.setVisible(false);
            this.pnlContextContent.setVisible(false);
        } else {
            updateContextToggleLabel(false);
        }

        // Enter sends message, Shift+Enter inserts newline
        this.taPrompt.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "enterKeyAction");
        this.taPrompt.getActionMap().put("enterKeyAction", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!((e.getModifiers() & ActionEvent.SHIFT_MASK) == ActionEvent.SHIFT_MASK)) {
                    cmdSubmitActionPerformed(null);
                }
            }
        });

        this.taPrompt.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("shift ENTER"), "shiftEnterKeyAction");
        this.taPrompt.getActionMap().put("shiftEnterKeyAction", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                taPrompt.append("\n");
            }
        });

        ComponentUtils.restoreDialogSize(this);

        // Initialize transcription capabilities
        AssistantAccess ingo = AssistantAccess.getInstance();
        try {
            java.util.Map<AssistantConfig, List<AiCapability>> capabilities = ingo.filterCapabilities(AiCapability.REQUESTTYPE_TRANSCRIBE, AiCapability.INPUTTYPE_FILE, AiCapability.USAGETYPE_AUTOMATED);

            if (!capabilities.isEmpty()) {
                this.transcribeCapability = capabilities.get(capabilities.keySet().iterator().next()).get(0);
                this.transcribeConfig = capabilities.keySet().iterator().next();
                this.cmdTranscribe.setEnabled(true);
            }
        } catch (Exception ex) {
            log.error("Error initializing transcription capabilities", ex);
        }

        this.cmdTranscribeOriginalBackground = this.cmdTranscribe.getBackground();

        this.cmbDevices.removeAllItems();
        AudioUtils.populateMicrophoneDevices(this.cmbDevices);

        this.updateWordCount();
    }

    private void buildUI() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setTitle("Assistent Ingo");
        getContentPane().setLayout(new BorderLayout());

        popAssistant = new JPopupMenu();

        // ========== NORTH: headerPanel ==========
        JPanel headerPanel = new JPanel();
        headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));

        // --- Title bar ---
        pnlTitle = new JPanel(new BorderLayout(6, 0));
        pnlTitle.setBackground(DefaultColorTheme.COLOR_DARK_GREY);
        pnlTitle.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        lblIcon = new JLabel(new ImageIcon(getClass().getResource("/icons32/material/j-lawyer-ai.png")));
        pnlTitle.add(lblIcon, BorderLayout.WEST);

        lblRequestType = new JLabel("Transkribieren");
        lblRequestType.setFont(lblRequestType.getFont().deriveFont(lblRequestType.getFont().getStyle() | java.awt.Font.BOLD, lblRequestType.getFont().getSize() + 2));
        lblRequestType.setForeground(Color.WHITE);
        lblRequestType.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));

        lblSupportsTools = new JLabel();
        lblSupportsTools.setFont(lblSupportsTools.getFont().deriveFont(lblSupportsTools.getFont().getSize() - 2f));
        lblSupportsTools.setForeground(new Color(153, 153, 153));
        lblSupportsTools.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));

        lblWordCount = new JLabel();
        lblWordCount.setFont(lblWordCount.getFont().deriveFont(lblWordCount.getFont().getSize() - 2f));
        lblWordCount.setForeground(new Color(153, 153, 153));
        lblWordCount.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        lblWordCount.setIcon(new ImageIcon(getClass().getResource("/icons16/material/functions_20dp_97BF0D_FILL0_wght400_GRAD0_opsz20.png")));
        lblWordCount.setToolTipText("Anzahl der Wörter im gesamten Chat - wird bei jeder Fortsetzung erneut an das Modell gesendet");

        JPanel pnlCenterTitle = new JPanel();
        pnlCenterTitle.setOpaque(false);
        pnlCenterTitle.setLayout(new BoxLayout(pnlCenterTitle, BoxLayout.X_AXIS));
        pnlCenterTitle.add(lblRequestType);
        pnlCenterTitle.add(lblSupportsTools);
        lblAnonymization = new AnonymizationStatusLabel();
        pnlCenterTitle.add(lblAnonymization);
        pnlCenterTitle.add(lblWordCount);
        pnlCenterTitle.add(Box.createHorizontalGlue());
        pnlTitle.add(pnlCenterTitle, BorderLayout.CENTER);

        JPanel pnlTitleButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        pnlTitleButtons.setOpaque(false);

        // Microphone device dropdown in header
        cmbDevices = new JComboBox<>();
        pnlTitleButtons.add(cmbDevices);

        cmdPrompt = new JButton(new ImageIcon(getClass().getResource("/icons16/material/j-lawyer-ai.png")));
        cmdPrompt.setToolTipText("Eigene Prompts ausw\u00e4hlen");
        cmdPrompt.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseReleased(java.awt.event.MouseEvent evt) {
                cmdPromptMouseReleased(evt);
            }
        });
        pnlTitleButtons.add(cmdPrompt);

        cmdResetChat = new JButton(new ImageIcon(getClass().getResource("/icons16/material/restart_alt_24dp_0E72B5.png")));
        cmdResetChat.setToolTipText("Chat-Historie zur\u00fccksetzen und neuen Chat beginnen");
        cmdResetChat.addActionListener(e -> cmdResetChatActionPerformed(e));
        pnlTitleButtons.add(cmdResetChat);

        pnlTitle.add(pnlTitleButtons, BorderLayout.EAST);
        pnlTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerPanel.add(pnlTitle);

        // --- Context toggle ---
        lblContextToggle = new JLabel("\u25b6 Kontext anzeigen");
        lblContextToggle.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        lblContextToggle.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        lblContextToggle.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblContextToggle.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                boolean visible = !pnlContextContent.isVisible();
                pnlContextContent.setVisible(visible);
                updateContextToggleLabel(visible);
                headerPanel.revalidate();
            }
        });
        headerPanel.add(lblContextToggle);

        // --- Context content (collapsed by default) ---
        pnlContextContent = new JPanel(new BorderLayout());
        pnlContextContent.setAlignmentX(Component.LEFT_ALIGNMENT);
        pnlContextContent.setVisible(false);
        taInputString = new JTextArea();
        taInputString.setColumns(20);
        taInputString.setRows(5);
        taInputString.setLineWrap(true);
        taInputString.setWrapStyleWord(true);
        taInputString.setEditable(false);
        JScrollPane scrollContext = new JScrollPane(taInputString);
        scrollContext.setPreferredSize(new Dimension(0, 120));
        scrollContext.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));
        pnlContextContent.add(scrollContext, BorderLayout.CENTER);
        pnlContextContent.setBorder(BorderFactory.createEmptyBorder(0, 8, 4, 8));
        headerPanel.add(pnlContextContent);

        // --- Parameter panel ---
        pnlParameters = new JPanel();
        pnlParameters.setAlignmentX(Component.LEFT_ALIGNMENT);
        pnlParameters.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        headerPanel.add(pnlParameters);

        getContentPane().add(headerPanel, BorderLayout.NORTH);

        // ========== CENTER: Messages ==========
        pnlMessages = new JPanel();
        pnlMessages.setLayout(new BoxLayout(pnlMessages, BoxLayout.Y_AXIS));
        pnlMessages.setBackground(Color.WHITE);
        pnlMessages.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        scrollMessages = new JScrollPane(pnlMessages);
        scrollMessages.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollMessages.setBorder(BorderFactory.createEmptyBorder());
        scrollMessages.getViewport().setBackground(Color.WHITE);

        getContentPane().add(scrollMessages, BorderLayout.CENTER);

        // ========== SOUTH: bottomPanel ==========
        bottomPanel = new JPanel();
        bottomPanel.setLayout(new BoxLayout(bottomPanel, BoxLayout.Y_AXIS));
        bottomPanel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(218, 218, 218)));

        // --- Progress bar (3px, hidden by default) ---
        progress = new JProgressBar();
        progress.setIndeterminate(false);
        progress.setForeground(DefaultColorTheme.COLOR_LOGO_GREEN);
        progress.setPreferredSize(new Dimension(0, 3));
        progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 3));
        progress.setMinimumSize(new Dimension(0, 3));
        progress.setVisible(false);
        progress.setBorderPainted(false);
        bottomPanel.add(progress);

        // --- Status line, visible while the progress bar is ---
        statusLine = new IngoStatusLine();
        bottomPanel.add(statusLine);

        // --- Input area: centered at ~80% width with buttons right of text field ---
        JPanel inputWrapper = new JPanel(new GridBagLayout());
        inputWrapper.setBorder(BorderFactory.createEmptyBorder(8, 16, 4, 16));
        GridBagConstraints gbc = new GridBagConstraints();

        // Left spacer (~10%)
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        inputWrapper.add(Box.createHorizontalGlue(), gbc);

        // Center: text field + buttons row (~80%)
        JPanel inputRow = new JPanel(new BorderLayout(6, 0));
        inputRow.setOpaque(false);

        // Prompt text area with rounded border
        taPrompt = new JTextArea();
        taPrompt.setLineWrap(true);
        taPrompt.setWrapStyleWord(true);
        taPrompt.setRows(1);
        JScrollPane scrollPrompt = new JScrollPane(taPrompt);
        scrollPrompt.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPrompt.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPrompt.setBorder(new FlatLineBorder(new Insets(6, 10, 6, 10), new Color(190, 190, 190), 1, 16));

        taPrompt.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                adjustPromptRows();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                adjustPromptRows();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                adjustPromptRows();
            }
        });

        taPrompt.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                adjustPromptRows();
            }
        });

        inputRow.add(scrollPrompt, BorderLayout.CENTER);

        // Buttons right of text field: dictate + send/stop
        // FlowLayout keeps buttons at their preferred size (no vertical stretching)
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        btnPanel.setOpaque(false);

        cmdAttach = new JButton(new ImageIcon(getClass().getResource("/icons/attach.png")));
        cmdAttach.setToolTipText("Dokument als Kontext anh\u00e4ngen");
        cmdAttach.putClientProperty("JButton.buttonType", "roundRect");
        cmdAttach.addActionListener(e -> cmdAttachActionPerformed(e));
        btnPanel.add(cmdAttach);

        cmdTranscribe = new JButton(new ImageIcon(getClass().getResource("/icons16/material/baseline_mic_black_48dp.png")));
        cmdTranscribe.setToolTipText("KI-Anfrage diktieren");
        cmdTranscribe.setEnabled(false);
        cmdTranscribe.putClientProperty("JButton.buttonType", "roundRect");
        cmdTranscribe.addActionListener(e -> cmdTranscribeActionPerformed(e));
        btnPanel.add(cmdTranscribe);

        cmdSubmit = new JButton(new ImageIcon(getClass().getResource("/icons16/material/baseline_slideshow_black_48dp.png")));
        cmdSubmit.setToolTipText("Anfrage an Assistent Ingo senden");
        cmdSubmit.putClientProperty("JButton.buttonType", "roundRect");
        cmdSubmit.addActionListener(e -> cmdSubmitActionPerformed(e));
        btnPanel.add(cmdSubmit);

        cmdInterrupt = new JButton(new ImageIcon(getClass().getResource("/icons16/material/stop_circle_24dp_0E72B5.png")));
        cmdInterrupt.setToolTipText("Laufende Anfrage unterbrechen");
        cmdInterrupt.putClientProperty("JButton.buttonType", "roundRect");
        cmdInterrupt.setVisible(false);
        cmdInterrupt.addActionListener(e -> cmdInterruptActionPerformed(e));
        btnPanel.add(cmdInterrupt);

        // Wrap in a panel that top-aligns the buttons when inputRow stretches
        JPanel btnAlignPanel = new JPanel(new BorderLayout());
        btnAlignPanel.setOpaque(false);
        btnAlignPanel.add(btnPanel, BorderLayout.NORTH);
        inputRow.add(btnAlignPanel, BorderLayout.EAST);

        gbc.gridx = 1;
        gbc.weightx = 0.8;
        gbc.weighty = 1.0;
        gbc.fill = GridBagConstraints.BOTH;
        inputWrapper.add(inputRow, gbc);

        // Right spacer (~10%)
        gbc.gridx = 2;
        gbc.weightx = 0.1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        inputWrapper.add(Box.createHorizontalGlue(), gbc);

        bottomPanel.add(inputWrapper);

        // --- Action bar ---
        JPanel actionBar = new JPanel(new BorderLayout());
        actionBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 6, 8));

        cmdClose = new JButton("Schliessen");
        cmdClose.setIcon(new ImageIcon(getClass().getResource("/icons/cancel.png")));
        cmdClose.addActionListener(e -> cmdCloseActionPerformed(e));
        actionBar.add(cmdClose, BorderLayout.WEST);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));

        cmdProcessOutput = new JButton("\u00dcbernehmen");
        cmdProcessOutput.setIcon(new ImageIcon(getClass().getResource("/icons/agt_action_success.png")));
        cmdProcessOutput.addActionListener(e -> cmdProcessOutputActionPerformed(e));
        rightActions.add(cmdProcessOutput);

        cmdNewDocument = new JButton("neues Dokument");
        cmdNewDocument.setIcon(new ImageIcon(getClass().getResource("/icons/editcopy.png")));
        cmdNewDocument.addActionListener(e -> cmdNewDocumentActionPerformed(e));
        rightActions.add(cmdNewDocument);

        cmdCopy = new JButton("Kopieren");
        cmdCopy.setIcon(new ImageIcon(getClass().getResource("/icons16/editpaste.png")));
        cmdCopy.setToolTipText("Text in Zwischenablage kopieren");
        cmdCopy.addActionListener(e -> cmdCopyActionPerformed(e));
        rightActions.add(cmdCopy);

        actionBar.add(rightActions, BorderLayout.EAST);

        bottomPanel.add(actionBar);

        getContentPane().add(bottomPanel, BorderLayout.SOUTH);

        // --- Dialog listeners ---
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent evt) {
                ComponentUtils.storeDialogSize(AssistantChatPanel.this);
            }
        });

        pack();
    }

    @Override
    public void setVisible(boolean visible) {
        if (visible) {
            // Center after restoreDialogSize has set the final dimensions
            if (getOwner() != null) {
                FrameUtils.centerDialogOnParentMonitor(this, getOwner().getLocation());
            } else {
                FrameUtils.centerDialog(this, null);
            }
        }
        super.setVisible(visible);
        if (visible) {
            SwingUtilities.invokeLater(() -> {
                // Recalculate rows now that the text field has a valid width
                int newRows = Math.max(1, Math.min(taPrompt.getLineCount(), 5));
                if (taPrompt.getRows() != newRows) {
                    taPrompt.setRows(newRows);
                    bottomPanel.revalidate();
                    getContentPane().revalidate();
                    getContentPane().repaint();
                }
                this.taPrompt.requestFocusInWindow();
            });
        }
    }

    // ==================== Business Logic (ported 1:1 from AssistantChatDialog) ====================

    private void cmdSubmitActionPerformed(java.awt.event.ActionEvent evt) {
        SwingUtilities.invokeLater(this::startBackgroundTask);
    }

    private void startBackgroundTask() {

        this.interrupted = false;
        this.activeToolGroup = null;

        this.cmdSubmit.setVisible(false);
        this.cmdInterrupt.setVisible(true);

        List<ParameterData> params = new ArrayList<>();
        if (capability.getParameters() != null && !capability.getParameters().isEmpty()) {
            params = getParameters();
        }

        final List<ParameterData> fParams = params;

        this.progress.setIndeterminate(true);
        this.progress.setVisible(true);
        this.statusLine.start();

        final boolean anonymize = capability.isAnonymize();
        final String conversationId = anonymize ? this.storedChat.conversationId : null;
        this.lblAnonymization.requestStarted(conversationId);

        AtomicReference<AiRequestStatus> resultRef = new AtomicReference<>();
        AtomicReference<AiChatMessageMarkdownPanel> incomingMessageRef = new AtomicReference<>();
        // cases, contacts and documents the tools of this answer created - shown as cards below it
        final List<CreatedItem> createdItems = java.util.Collections.synchronizedList(new ArrayList<>());

        JDialog owner = this;

        SwingWorker<Void, Void> worker = new SwingWorker<>() {

            @Override
            protected Void doInBackground() throws Exception {
                ClientSettings settings = ClientSettings.getInstance();

                Message incomingMsg = new Message();
                incomingMsg.setRole(Message.ROLE_ASSISTANT);
                incomingMsg.setModelRef(capability.getModelRef());
                incomingMsg.setContent("...");
                AiChatMessageMarkdownPanel incomingMsgPanel = createStyledMessagePanel(incomingMsg, owner);
                try {
                    JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

                    String fullPrompt = taPrompt.getText();
                    if (isFirstMessage) {
                        // First message: include full input (or selected portion if user selected something)
                        String inputText = taInputString.getSelectedText();
                        if (inputText == null || inputText.isEmpty()) {
                            inputText = taInputString.getText();
                        }
                        if (inputText != null && !inputText.trim().isEmpty()) {
                            fullPrompt = fullPrompt + System.lineSeparator() + System.lineSeparator() + inputText;
                            injectedContexts.add(inputText);
                        }
                        isFirstMessage = false;
                    } else if (taInputString.getSelectedText() != null) {
                        // Subsequent messages: only include manually selected text
                        String selectedInput = taInputString.getSelectedText();
                        fullPrompt = fullPrompt + System.lineSeparator() + System.lineSeparator() + selectedInput;
                        injectedContexts.add(selectedInput);
                    }

                    Message outgoingMessage = new Message();
                    outgoingMessage.setRole(Message.ROLE_USER);
                    outgoingMessage.setContent(fullPrompt);
                    messages.add(outgoingMessage);
                    SwingUtilities.invokeAndWait(() -> {
                        AiChatMessageMarkdownPanel outGoingMsgPanel = createStyledMessagePanel(outgoingMessage, owner);
                        Dimension maxSize = outGoingMsgPanel.getPreferredSize();
                        maxSize.setSize(pnlMessages.getWidth(), maxSize.getHeight());
                        outGoingMsgPanel.setPreferredSize(maxSize);

                        // Remove placeholder hint on first message
                        removePlaceholder();
                        // Add spacing before this message pair
                        if (pnlMessages.getComponentCount() > 0) {
                            pnlMessages.add(Box.createRigidArea(new Dimension(0, 12)));
                        }

                        // Wrap user message with truncation if content is long
                        JPanel userWrapper = wrapUserMessage(outGoingMsgPanel, outgoingMessage.getContent(), owner);
                        if (userWrapper != null) {
                            userWrapper.setAlignmentX(Component.LEFT_ALIGNMENT);
                            pnlMessages.add(userWrapper);
                        } else {
                            outGoingMsgPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
                            pnlMessages.add(outGoingMsgPanel);
                        }

                        pnlMessages.add(Box.createRigidArea(new Dimension(0, 12)));

                        incomingMsgPanel.setPreferredSize(maxSize);
                        incomingMsgPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
                        pnlMessages.add(incomingMsgPanel);
                        pnlMessages.revalidate();
                        pnlMessages.repaint();

                        SwingUtilities.invokeLater(() -> {
                            JScrollBar bar = scrollMessages.getVerticalScrollBar();
                            bar.setValue(bar.getMaximum());
                        });
                    });

                    List<ConfigurationData> promptConfigs = null;
                    if (capability.getConfigurationValues() != null && !capability.getConfigurationValues().isEmpty()) {
                        promptConfigs = ConfigurationUtils.fromProperties(capability.getConfigurationValues());
                    }
                    // with tools loaded on demand, the list grows when the model calls load_tools - so it is
                    // determined again for every request of the tool calling loop
                    final boolean sendTools = AiCapability.REQUESTTYPE_CHAT.equals(capability.getRequestType());
                    List<ToolDefinition> tools = sendTools ? toolRegistry.getActiveToolDefinitions(capability.isLoadToolsOnDemand()) : null;
                    logToolRequest("initial", tools);
                    AiRequestStatus status = locator.lookupIntegrationServiceRemote().submitAssistantRequest(config, capability.getRequestType(), capability.getActionId(), capability.getModelRef(), fullPrompt, capability.getSystemPrompt(), capability.isAsyncRecommended(), fParams, null, messages, promptConfigs, tools, anonymize, conversationId);
                    taInputString.setCaretPosition(0);
                    logToolResponse("initial", status);
                    if (sendTools && capability.isLoadToolsOnDemand() && isEmptyFinalAnswer(status) && toolRegistry.loadAllGroups()) {
                        // most likely the model called a tool of a group that was not loaded - retry once with all tools
                        log.warn("Empty AI answer with tools loaded on demand - retrying with all tools");
                        tools = toolRegistry.getActiveToolDefinitions(capability.isLoadToolsOnDemand());
                        logToolRequest("initial-retry", tools);
                        status = locator.lookupIntegrationServiceRemote().submitAssistantRequest(config, capability.getRequestType(), capability.getActionId(), capability.getModelRef(), fullPrompt, capability.getSystemPrompt(), capability.isAsyncRecommended(), fParams, null, messages, promptConfigs, tools, anonymize, conversationId);
                        logToolResponse("initial-retry", status);
                    }

                    // Tool calling loop: handle TOOL_CALL_PENDING responses
                    final List<ConfigurationData> fPromptConfigs = promptConfigs;
                    while (status.getResponse() != null
                            && AiResponse.STATUS_TOOL_CALL_PENDING.equals(status.getStatus())
                            && status.getResponse().getToolCalls() != null
                            && !status.getResponse().getToolCalls().isEmpty()
                            && !interrupted) {

                        AiResponse toolResponse = status.getResponse();

                        // Display any text the assistant said before the tool call
                        StringBuilder textBeforeTools = new StringBuilder();
                        for (OutputData o : toolResponse.getOutputData()) {
                            if (o.getType().equalsIgnoreCase(OutputData.TYPE_STRING) && o.getStringData() != null && !o.getStringData().trim().isEmpty()) {
                                textBeforeTools.append(o.getStringData());
                            }
                        }
                        if (textBeforeTools.length() > 0) {
                            final String assistantText = textBeforeTools.toString();
                            SwingUtilities.invokeAndWait(() -> {
                                incomingMsgPanel.getMessage().setContent(assistantText);
                                incomingMsgPanel.setMessage(incomingMsgPanel.getMessage(), owner);
                                incomingMsgPanel.repaint();
                                incomingMsgPanel.updateUI();
                                restyleMessagePanel(incomingMsgPanel);
                                scrollToBottom();
                            });
                        }

                        // Update messages from response (full conversation state)
                        if (toolResponse.getMessages() != null && !toolResponse.getMessages().isEmpty()) {
                            messages = new ArrayList<>(toolResponse.getMessages());
                        }

                        // Phase 1: Create panels and handle approvals for all tool calls
                        List<ToolCall> toolCalls = toolResponse.getToolCalls();
                        List<String> toolSummaries = new ArrayList<>();
                        List<String> riskLevels = new ArrayList<>();
                        List<String> paramTooltips = new ArrayList<>();
                        List<Boolean> approvals = new ArrayList<>();
                        List<Boolean> unknownTools = new ArrayList<>();
                        List<JPanel> toolPanels = new ArrayList<>();

                        for (ToolCall tc : toolCalls) {
                            // a tool that does not exist cannot run - no approval dialog, the model gets an error instead
                            final boolean knownTool = toolRegistry.isKnownTool(tc.getToolName());
                            unknownTools.add(!knownTool);
                            if (!knownTool) {
                                log.warn("AI model called unknown tool '" + tc.getToolName() + "'");
                            }
                            String toolSummary = knownTool ? toolRegistry.formatToolCallSummary(tc) : "Unbekanntes Werkzeug: '" + tc.getToolName() + "'";
                            final String riskLevel = knownTool ? toolRegistry.getRiskLevel(tc.getToolName()) : ToolDefinition.RISK_LOW;
                            final String paramTooltip = formatParamTooltip(tc.getArguments());
                            toolSummaries.add(toolSummary);
                            riskLevels.add(riskLevel);
                            paramTooltips.add(paramTooltip);

                            boolean approved;
                            String displayMsg;
                            if (!knownTool) {
                                approved = false;
                                displayMsg = toolSummary;
                            } else if (!toolRegistry.requiresApproval(tc.getToolName())) {
                                approved = true;
                                displayMsg = toolSummary;
                            } else if (toolRegistry.isApproved(tc.getToolName())) {
                                approved = true;
                                displayMsg = toolSummary + " (automatisch genehmigt)";
                            } else {
                                // Show approval dialog on EDT
                                final AtomicReference<String> approvalResult = new AtomicReference<>();
                                final String dialogTitle = toolSummary;
                                // prepare the arguments here, off the EDT: resolving case, contact and document IDs needs server calls
                                final ToolDefinition toolDef = toolRegistry.getToolDefinition(tc.getToolName());
                                final List<ToolArgumentPresenter.PresentedArgument> presentedArgs
                                        = new ToolArgumentPresenter(ToolArgumentPresenter.remoteResolver())
                                                .present(toolDef, tc.getToolName(), tc.getArguments());
                                final String toolGroup = ToolRegistry.getToolGroup(tc.getToolName());
                                SwingUtilities.invokeAndWait(() -> {
                                    ToolApprovalDialog approvalDialog = new ToolApprovalDialog(
                                            owner, dialogTitle, tc.getToolName(), riskLevel, toolDef, tc.getArguments(),
                                            toolGroup, presentedArgs);
                                    approvalDialog.setVisible(true);
                                    approvalResult.set(approvalDialog.getApprovalResult());
                                });

                                String decision = approvalResult.get();
                                if ("always".equals(decision)) {
                                    toolRegistry.approveAlways(tc.getToolName());
                                    approved = true;
                                } else if ("session".equals(decision)) {
                                    toolRegistry.approveForSession(tc.getToolName());
                                    approved = true;
                                } else if ("allow".equals(decision)) {
                                    approved = true;
                                } else {
                                    approved = false;
                                }
                                displayMsg = toolSummary;
                            }
                            approvals.add(approved);

                            // Create panel for this tool call
                            final String fDisplayMsg = displayMsg;
                            final String fRiskLevel = riskLevel;
                            final String fParamTooltip = paramTooltip;
                            final AtomicReference<JPanel> panelRef = new AtomicReference<>();
                            SwingUtilities.invokeAndWait(() -> {
                                if (activeToolGroup == null) {
                                    activeToolGroup = new ToolCallGroupPanel();
                                    removePlaceholder();
                                    pnlMessages.add(activeToolGroup);
                                }
                                panelRef.set(activeToolGroup.addCall(fDisplayMsg, fRiskLevel, fParamTooltip));
                                pnlMessages.revalidate();
                                pnlMessages.repaint();
                                scrollToBottom();
                            });
                            toolPanels.add(panelRef.get());
                        }

                        // Phase 2: Execute tools and update panels with results
                        List<Message> toolResultMessages = new ArrayList<>();
                        for (int i = 0; i < toolCalls.size(); i++) {
                            ToolCall tc = toolCalls.get(i);
                            boolean approved = approvals.get(i);
                            String toolSummary = toolSummaries.get(i);
                            JPanel toolPanel = toolPanels.get(i);

                            Message toolResultMsg = new Message();
                            toolResultMsg.setRole(Message.ROLE_TOOL);
                            toolResultMsg.setToolCallId(tc.getId());
                            toolResultMsg.setToolName(tc.getToolName());

                            if (unknownTools.get(i)) {
                                toolResultMsg.setContent(ToolRegistry.unknownToolError(tc.getToolName(),
                                        sendTools ? toolRegistry.getActiveToolDefinitions(capability.isLoadToolsOnDemand()) : null));
                                final String displayUnknown = toolSummary + " — nicht ausgeführt";
                                final JPanel tp = toolPanel;
                                SwingUtilities.invokeAndWait(() -> activeToolGroup.updateCall(tp, displayUnknown));
                            } else if (approved) {
                                final JPanel runningPanel = toolPanel;
                                final String runningSummary = toolSummary;
                                SwingUtilities.invokeAndWait(() -> {
                                    activeToolGroup.setRunning(runningPanel);
                                    statusLine.setDetail(runningSummary);
                                });

                                // Execute the tool
                                String toolResult;
                                try {
                                    toolResult = toolRegistry.execute(tc.getToolName(), tc.getArguments());
                                } catch (Exception ex) {
                                    toolResult = "{\"error\": \"" + ex.getMessage() + "\"}";
                                }
                                toolResultMsg.setContent(toolResult);
                                createdItems.addAll(ToolRegistry.getCreatedItems(tc.getToolName(), toolResult));
                                log.debug("AI tool " + tc.getToolName() + " returned " + (toolResult == null ? "null" : toolResult.length() + " chars"));

                                final String displayResult = toolSummary + " — Ergebnis erhalten";
                                final JPanel tp = toolPanel;
                                final List<String[]> docRefs = extractDocumentReferences(toolResult);
                                SwingUtilities.invokeAndWait(() -> {
                                    activeToolGroup.updateCall(tp, displayResult);
                                    if (!docRefs.isEmpty()) {
                                        addDocumentButton(tp, docRefs);
                                    }
                                });
                            } else {
                                toolResultMsg.setContent("{\"denied\": true, \"message\": \"Der Benutzer hat diesen Werkzeugaufruf abgelehnt.\"}");

                                final String displayDenied = toolSummary + " — abgelehnt";
                                final JPanel tp = toolPanel;
                                SwingUtilities.invokeAndWait(() -> {
                                    activeToolGroup.markDenied();
                                    activeToolGroup.updateCall(tp, displayDenied);
                                });
                            }
                            toolResultMessages.add(toolResultMsg);
                        }

                        // Add all tool result messages and send follow-up
                        messages.addAll(toolResultMessages);
                        SwingUtilities.invokeLater(() -> statusLine.setDetail(null));

                        // Send follow-up request with tool results
                        List<ToolDefinition> roundTools = sendTools ? toolRegistry.getActiveToolDefinitions(capability.isLoadToolsOnDemand()) : null;
                        logToolRequest("follow-up", roundTools);
                        status = locator.lookupIntegrationServiceRemote().submitAssistantRequest(config, capability.getRequestType(), capability.getActionId(), capability.getModelRef(), null, capability.getSystemPrompt(), capability.isAsyncRecommended(), fParams, null, messages, fPromptConfigs, roundTools, anonymize, conversationId);
                        logToolResponse("follow-up", status);
                        if (sendTools && capability.isLoadToolsOnDemand() && isEmptyFinalAnswer(status) && toolRegistry.loadAllGroups()) {
                            log.warn("Empty AI answer with tools loaded on demand - retrying with all tools");
                            roundTools = toolRegistry.getActiveToolDefinitions(capability.isLoadToolsOnDemand());
                            logToolRequest("follow-up-retry", roundTools);
                            status = locator.lookupIntegrationServiceRemote().submitAssistantRequest(config, capability.getRequestType(), capability.getActionId(), capability.getModelRef(), null, capability.getSystemPrompt(), capability.isAsyncRecommended(), fParams, null, messages, fPromptConfigs, roundTools, anonymize, conversationId);
                            logToolResponse("follow-up-retry", status);
                        }
                    }

                    if (status.isAsync()) {
                        Thread.sleep(1000);
                        AiResponse res = locator.lookupIntegrationServiceRemote().getAssistantRequestStatus(config, status.getRequestId());
                        lblAnonymization.updateProgress(res, progress);
                        while (res.getStatus().equals(AiResponse.STATUS_EXECUTING)) {
                            Thread.sleep(1000);
                            res = locator.lookupIntegrationServiceRemote().getAssistantRequestStatus(config, status.getRequestId());
                            lblAnonymization.updateProgress(res, progress);
                            StringBuilder resultString = new StringBuilder();
                            for (OutputData o : res.getOutputData()) {
                                if (o.getType().equalsIgnoreCase(OutputData.TYPE_STRING)) {
                                    resultString.append(o.getStringData()).append(System.lineSeparator()).append(System.lineSeparator());
                                }
                            }
                            SwingUtilities.invokeAndWait(() -> {
                                JScrollBar verticalBar = scrollMessages.getVerticalScrollBar();
                                int currentValue = verticalBar.getValue();
                                int maximum = verticalBar.getMaximum();
                                int extent = verticalBar.getVisibleAmount();
                                boolean wasAtBottom = (currentValue + extent >= maximum - 50);
                                int savedScrollPosition = currentValue;

                                incomingMsgPanel.getMessage().setContent(resultString.toString());
                                incomingMsgPanel.setMessage(incomingMsgPanel.getMessage(), owner);
                                incomingMsgPanel.repaint();
                                incomingMsgPanel.updateUI();
                                restyleMessagePanel(incomingMsgPanel);

                                SwingUtilities.invokeLater(() -> {
                                    JScrollBar bar = scrollMessages.getVerticalScrollBar();
                                    if (wasAtBottom) {
                                        bar.setValue(bar.getMaximum());
                                    } else {
                                        bar.setValue(savedScrollPosition);
                                    }
                                });
                            });

                            if (interrupted) {
                                break;
                            }
                        }
                        status.setStatus(res.getStatus());
                        status.setStatusDetails(res.getStatusMessage());
                        status.setResponse(res);
                        resultRef.set(status);
                        incomingMessageRef.set(incomingMsgPanel);
                    } else {
                        resultRef.set(status);
                        incomingMessageRef.set(incomingMsgPanel);
                    }

                } catch (Throwable t) {
                    log.error("Error processing AI request", t);
                    AiRequestStatus status = new AiRequestStatus();
                    status.setStatus("ERROR");
                    status.setStatusDetails(t.getMessage());
                    resultRef.set(status);
                    incomingMessageRef.set(incomingMsgPanel);
                }
                return null;
            }

            @Override
            protected void done() {
                AiRequestStatus status = resultRef.get();
                log.debug("AI chat request done: status=" + (status == null ? "null" : status.getStatus() + ", details=" + status.getStatusDetails()));

                if (activeToolGroup != null) {
                    activeToolGroup.finish();
                    activeToolGroup = null;
                    pnlMessages.revalidate();
                    pnlMessages.repaint();
                }

                result = status;
                if (status != null) {
                    if (status.isError()) {
                        JScrollBar verticalBar = scrollMessages.getVerticalScrollBar();
                        int currentValue = verticalBar.getValue();
                        int maximum = verticalBar.getMaximum();
                        int extent = verticalBar.getVisibleAmount();
                        boolean wasAtBottom = (currentValue + extent >= maximum - 50);
                        int savedScrollPosition = currentValue;

                        Message errorMsg = new Message();
                        errorMsg.setContent(AssistantAccess.getErrorMessage(status, anonymize));
                        errorMsg.setRole(Message.ROLE_ASSISTANT);
                        errorMsg.setModelRef(capability.getModelRef());
                        AiChatMessageMarkdownPanel msgPanel = createStyledMessagePanel(errorMsg, owner);
                        Dimension maxSize = msgPanel.getPreferredSize();
                        maxSize.setSize(pnlMessages.getWidth(), maxSize.getHeight());
                        msgPanel.setPreferredSize(maxSize);
                        msgPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
                        removePlaceholder();
                        if (pnlMessages.getComponentCount() > 0) {
                            pnlMessages.add(Box.createRigidArea(new Dimension(0, 12)));
                        }
                        pnlMessages.add(msgPanel);

                        SwingUtilities.invokeLater(() -> {
                            JScrollBar bar = scrollMessages.getVerticalScrollBar();
                            if (wasAtBottom) {
                                bar.setValue(bar.getMaximum());
                            } else {
                                bar.setValue(savedScrollPosition);
                            }
                        });
                    } else {
                        JScrollBar verticalBar = scrollMessages.getVerticalScrollBar();
                        int currentValue = verticalBar.getValue();
                        int maximum = verticalBar.getMaximum();
                        int extent = verticalBar.getVisibleAmount();
                        boolean wasAtBottom = (currentValue + extent >= maximum - 50);
                        int savedScrollPosition = currentValue;

                        StringBuilder resultString = new StringBuilder();
                        for (OutputData o : status.getResponse().getOutputData()) {
                            if (o.getType().equalsIgnoreCase(OutputData.TYPE_STRING)) {
                                resultString.append(o.getStringData()).append(System.lineSeparator()).append(System.lineSeparator());
                            }
                        }
                        AiChatMessageMarkdownPanel msgPanel = incomingMessageRef.get();
                        msgPanel.getMessage().setContent(resultString.toString());
                        messages.add(msgPanel.getMessage());
                        msgPanel.setMessage(msgPanel.getMessage(), owner);
                        msgPanel.repaint();
                        msgPanel.updateUI();
                        restyleMessagePanel(msgPanel);

                        SwingUtilities.invokeLater(() -> {
                            JScrollBar bar = scrollMessages.getVerticalScrollBar();
                            if (wasAtBottom) {
                                bar.setValue(bar.getMaximum());
                            } else {
                                bar.setValue(savedScrollPosition);
                            }
                        });
                    }
                }

                if (!createdItems.isEmpty()) {
                    addCreatedItemsPanel(new ArrayList<>(createdItems));
                    scrollToBottom();
                }

                lblAnonymization.requestFinished(status == null || status.isError());
                progress.setIndeterminate(false);
                progress.setVisible(false);
                statusLine.stop();
                taPrompt.setText("");

                cmdSubmit.setVisible(true);
                cmdInterrupt.setVisible(false);

                updateWordCount();
                saveChat();
            }
        };

        worker.execute();
    }

    private void updateContextToggleLabel(boolean visible) {
        int charCount = taInputString.getText().length();
        String charInfo = " (" + charCount + " Zeichen)";
        lblContextToggle.setText(visible ? "\u25bc Kontext verbergen" + charInfo : "\u25b6 Kontext anzeigen" + charInfo);
    }

    private void cmdAttachActionPerformed(ActionEvent evt) {
        String caseId = (this.selectedCase != null) ? this.selectedCase.getId() : null;
        SelectAttachmentDialog dlg = new SelectAttachmentDialog(this, true, caseId);
        FrameUtils.centerDialog(dlg, this);
        dlg.setVisible(true);

        try {
            ClientSettings settings = ClientSettings.getInstance();
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
            StringBuilder sb = new StringBuilder();

            ArchiveFileDocumentsBean[] docs = dlg.getSelectedDocuments();
            if (docs != null) {
                ArchiveFileServiceRemote afs = locator.lookupArchiveFileServiceRemote();
                for (ArchiveFileDocumentsBean doc : docs) {
                    DocumentPreview preview = afs.getDocumentPreview(doc.getId(), DocumentPreview.TYPE_TEXT);
                    sb.append("--- ").append(doc.getName()).append(" ---").append(System.lineSeparator());
                    // title, correspondent, received date and keywords as far as they are set
                    sb.append(DocumentToolSupport.metadataHeader(doc));
                    sb.append(preview.getText()).append(System.lineSeparator()).append(System.lineSeparator());
                }
            }

            File[] files = dlg.getSelectedFiles();
            if (files != null) {
                IntegrationServiceRemote is = locator.lookupIntegrationServiceRemote();
                for (File f : files) {
                    byte[] data = Files.readAllBytes(f.toPath());
                    String text = is.extractText(data, f.getName(), -1);
                    sb.append("--- ").append(f.getName()).append(" ---").append(System.lineSeparator());
                    sb.append(text).append(System.lineSeparator()).append(System.lineSeparator());
                }
            }

            if (sb.length() > 0) {
                this.taInputString.append(sb.toString());
                this.lblContextToggle.setVisible(true);
                this.pnlContextContent.setVisible(true);
                updateContextToggleLabel(true);
                this.pnlContextContent.getParent().revalidate();
            }
        } catch (Exception ex) {
            log.error("Error attaching document context", ex);
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
        }
    }

    @Override
    public void dispose() {
        // the chat is finished: name it in the background, after the pending saves
        requestChatTitle(this.storedChat);
        // lets pending saves (and the naming) finish, but accepts no new ones
        this.saveExecutor.shutdown();
        super.dispose();
    }

    private void updateWordCount() {
        int words = ChatWordCounter.countWords(this.messages);
        String formatted = NumberFormat.getIntegerInstance(Locale.GERMANY).format(words);
        this.lblWordCount.setText(formatted);
        this.lblWordCount.setToolTipText(formatted + " Wörter im gesamten Chat - werden bei jeder Fortsetzung erneut an das Modell gesendet");
    }

    /**
     * Saves the current conversation in the background. A chat started from a case view is stored
     * with a reference to that case; all other chats are stored without case.
     */
    private void saveChat() {
        if (this.messages == null || this.messages.isEmpty() || this.saveExecutor.isShutdown()) {
            return;
        }
        final StoredChatRef ref = this.storedChat;
        final List<Message> snapshot = new ArrayList<>(this.messages);
        boolean fromCaseView = this.caseView != null || (this.inputAdapter != null && this.inputAdapter.isCaseView());
        final String caseId = (fromCaseView && this.selectedCase != null) ? this.selectedCase.getId() : null;
        final AssistantConfig cfg = this.config;
        final AiCapability cap = this.capability;

        this.saveExecutor.submit(() -> {
            try {
                AiChatSummary meta = new AiChatSummary();
                int expectedVersion = 0;
                AiChatSummary current = ref.chat;
                if (current != null) {
                    meta.setId(current.getId());
                    meta.setCaseId(current.getCaseId());
                    expectedVersion = current.getMessageVersion();
                } else {
                    meta.setCaseId(caseId);
                }
                meta.setAssistantConfigId(cfg != null ? cfg.getId() : null);
                meta.setRequestType(cap.getRequestType());
                meta.setActionId(cap.getActionId());
                meta.setModelRef(cap.getModelRef());
                meta.setCapabilityName(cap.getName());
                meta.setSystemPrompt(cap.getSystemPrompt());
                meta.setConfigurationValues(cap.getConfigurationValues());

                ClientSettings settings = ClientSettings.getInstance();
                JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
                AiChatSaveResult saveResult = locator.lookupAiChatServiceRemote().saveChat(meta, expectedVersion, snapshot);
                ref.chat = saveResult.getChat();

                SwingUtilities.invokeLater(() -> {
                    EventBroker.getInstance().publishEvent(new AiChatSavedEvent(saveResult.getChat()));
                    if (saveResult.isForked() && !this.forkNoticeShown) {
                        this.forkNoticeShown = true;
                        JOptionPane.showMessageDialog(this, "Der Chat wurde zwischenzeitlich an anderer Stelle geändert.\nDieser Verlauf wurde als neuer Chat gespeichert.", "Chat gespeichert", JOptionPane.INFORMATION_MESSAGE);
                    }
                });
            } catch (Throwable t) {
                log.error("Could not save AI chat", t);
                EditorsRegistry.getInstance().updateStatus("Chat konnte nicht gespeichert werden: " + t.getMessage(), 5000);
            }
        });
    }

    /**
     * Lets the AI model name a chat that is finished - the dialog is closed or a new chat is
     * started. Runs on the save executor after the pending saves, so it neither blocks the dialog
     * nor competes with the requests of the chat for the model. Only new chats are named, once.
     *
     * @param ref the finished chat
     */
    private void requestChatTitle(StoredChatRef ref) {
        if (ref == null || ref.titleRequested || this.saveExecutor.isShutdown() || this.messages == null) {
            return;
        }
        final List<Message> snapshot = new ArrayList<>(this.messages);
        if (!hasAssistantAnswer(snapshot)) {
            return;
        }
        ref.titleRequested = true;
        final List<String> contexts;
        synchronized (this.injectedContexts) {
            contexts = new ArrayList<>(this.injectedContexts);
        }
        final AssistantConfig cfg = this.config;
        final AiCapability cap = this.capability;
        this.saveExecutor.submit(() -> generateChatTitle(ref, cfg, cap, snapshot, contexts));
    }

    /**
     * @return true if the messages contain an answer of the assistant with text
     */
    private boolean hasAssistantAnswer(List<Message> snapshot) {
        for (AiChatTranscript.Entry e : AiChatTranscript.toEntries(snapshot, this.toolRegistry, this.capability.getModelRef())) {
            if (e.getKind() == AiChatTranscript.Entry.KIND_ASSISTANT && e.getText() != null && !e.getText().trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lets an AI model (see {@link ChatTitleGenerator}) name the chat and stores the title, unless the user renamed the
     * chat in the meantime. Runs on the save executor, after the chat was saved. Failures are only
     * logged: the chat keeps the title derived from its first message.
     */
    private void generateChatTitle(StoredChatRef ref, AssistantConfig cfg, AiCapability cap, List<Message> snapshot, List<String> contexts) {
        AiChatSummary chat = ref.chat;
        if (chat == null || chat.isTitleCustom()) {
            return;
        }
        try {
            String namingText = AiChatTranscript.toNamingText(AiChatTranscript.toEntries(snapshot, this.toolRegistry, cap.getModelRef()), contexts, ChatTitleGenerator.NAMING_WORDS);
            String title = ChatTitleGenerator.generateTitle(namingText, cap.isAnonymize(), cap.isAnonymize() ? ref.conversationId : null);
            if (title == null) {
                log.warn("AI model returned no usable title for chat " + chat.getId());
                return;
            }
            JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties());
            AiChatSummary titled = locator.lookupAiChatServiceRemote().applyGeneratedTitle(chat.getId(), title);
            if (titled != null) {
                // the message version is unchanged, so later saves to the chat still match
                ref.chat = titled;
                SwingUtilities.invokeLater(() -> EventBroker.getInstance().publishEvent(new AiChatSavedEvent(titled)));
            }
        } catch (Throwable t) {
            log.warn("Could not generate a title for AI chat " + chat.getId(), t);
        }
    }

    /**
     * Continues a stored chat: shows its messages and saves new messages to it. The input text of
     * this dialog is not sent again. Call after the dialog has been made visible, so the message
     * panels get their width.
     *
     * @param chat the stored chat
     * @param storedMessages its messages
     */
    public void loadStoredChat(AiChatSummary chat, List<Message> storedMessages) {
        StoredChatRef ref = new StoredChatRef();
        ref.chat = chat;
        // stored chats are not named again
        ref.titleRequested = true;
        this.storedChat = ref;
        this.messages = new ArrayList<>(storedMessages);
        this.toolRegistry.restoreLoadedGroups(storedMessages);
        this.isFirstMessage = false;
        this.initialPrompt = "";
        this.taPrompt.setText("");
        this.taPrompt.setEnabled(true);

        removePlaceholder();
        ToolCallGroupPanel toolGroup = null;
        for (AiChatTranscript.Entry entry : AiChatTranscript.toEntries(storedMessages, this.toolRegistry, this.capability.getModelRef(), true)) {
            if (entry.getKind() == AiChatTranscript.Entry.KIND_TOOL) {
                // consecutive tool calls are shown as one group
                if (toolGroup == null) {
                    toolGroup = new ToolCallGroupPanel();
                    pnlMessages.add(toolGroup);
                }
                toolGroup.addCall(entry.getText(), entry.getRiskLevel(), null);
                continue;
            }
            if (toolGroup != null) {
                toolGroup.finish();
                toolGroup = null;
            }
            if (entry.getKind() == AiChatTranscript.Entry.KIND_CREATED) {
                addCreatedItemsPanel(entry.getCreatedItems());
                continue;
            }
            Message m = entry.toMessage();
            AiChatMessageMarkdownPanel msgPanel = createStyledMessagePanel(m, this);
            Dimension maxSize = msgPanel.getPreferredSize();
            maxSize.setSize(pnlMessages.getWidth(), maxSize.getHeight());
            msgPanel.setPreferredSize(maxSize);
            if (pnlMessages.getComponentCount() > 0) {
                pnlMessages.add(Box.createRigidArea(new Dimension(0, 12)));
            }
            JPanel userWrapper = (entry.getKind() == AiChatTranscript.Entry.KIND_USER) ? wrapUserMessage(msgPanel, m.getContent(), this) : null;
            if (userWrapper != null) {
                userWrapper.setAlignmentX(Component.LEFT_ALIGNMENT);
                pnlMessages.add(userWrapper);
            } else {
                msgPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
                pnlMessages.add(msgPanel);
            }
        }
        if (toolGroup != null) {
            toolGroup.finish();
        }
        pnlMessages.revalidate();
        pnlMessages.repaint();
        scrollToBottom();
        this.updateWordCount();
    }

    private void cmdCloseActionPerformed(java.awt.event.ActionEvent evt) {
        this.setVisible(false);
        this.dispose();
    }

    private void cmdCopyActionPerformed(java.awt.event.ActionEvent evt) {
        AiChatMessageMarkdownPanel p = findLastMessagePanel();
        if (p != null) {
            Toolkit toolkit = Toolkit.getDefaultToolkit();
            Clipboard clipboard = toolkit.getSystemClipboard();
            StringSelection strSel = new StringSelection(p.getMessage().getContent());
            clipboard.setContents(strSel, null);
        }
    }

    private void cmdProcessOutputActionPerformed(java.awt.event.ActionEvent evt) {
        if (this.inputAdapter instanceof AssistantFlowAdapter && this.result != null) {

            if (result.getResponse() != null && result.getResponse().getOutputData() != null) {
                // human readable transcript: no tool results, tool calls as short descriptions,
                // injected context left out - the final answer is already part of the output
                List<AiChatTranscript.Entry> entries = AiChatTranscript.toEntries(this.messages, this.toolRegistry, this.capability.getModelRef());
                if (!entries.isEmpty() && entries.get(entries.size() - 1).getKind() == AiChatTranscript.Entry.KIND_ASSISTANT) {
                    entries = new ArrayList<>(entries.subList(0, entries.size() - 1));
                }
                List<String> contexts;
                synchronized (this.injectedContexts) {
                    contexts = new ArrayList<>(this.injectedContexts);
                }
                String transcript = AiChatTranscript.toMarkdown(entries, contexts, UserSettings.getInstance().getCurrentUser().getPrincipalId());
                if (!transcript.isEmpty()) {
                    OutputData od = new OutputData();
                    od.setType(OutputData.TYPE_STRING);
                    od.setStringData(transcript);
                    result.getResponse().getOutputData().add(od);
                }
            }

            ((AssistantFlowAdapter) this.inputAdapter).processOutput(capability, this.result);
        }
        this.setVisible(false);
        this.dispose();
    }

    private void cmdInterruptActionPerformed(java.awt.event.ActionEvent evt) {
        this.interrupted = true;
    }

    private void adjustPromptRows() {
        SwingUtilities.invokeLater(() -> {
            int visibleLines = 1;
            try {
                int docLen = taPrompt.getDocument().getLength();
                if (docLen > 0) {
                    Rectangle first = taPrompt.modelToView(0);
                    Rectangle last = taPrompt.modelToView(docLen);
                    if (first != null && last != null) {
                        int lineHeight = taPrompt.getFontMetrics(taPrompt.getFont()).getHeight();
                        if (lineHeight > 0) {
                            visibleLines = (last.y - first.y) / lineHeight + 1;
                        }
                    }
                }
            } catch (Exception ex) {
                // fallback to 1
            }
            int newRows = Math.max(1, Math.min(visibleLines, 5));
            if (taPrompt.getRows() != newRows) {
                taPrompt.setRows(newRows);
                bottomPanel.revalidate();
                getContentPane().revalidate();
                getContentPane().repaint();
            }
        });
    }

    private void cmdResetChatActionPerformed(java.awt.event.ActionEvent evt) {
        // the next message starts a new stored chat, the previous one stays stored - and is named
        requestChatTitle(this.storedChat);
        this.storedChat = new StoredChatRef();
        this.lblAnonymization.setup(this.config, this.capability.isAnonymize());
        this.messages = new ArrayList<>();
        this.toolRegistry.resetLoadedGroups();
        this.pnlMessages.removeAll();
        this.pnlMessages.revalidate();
        this.pnlMessages.repaint();
        this.taPrompt.setText(this.initialPrompt);
        this.isFirstMessage = true;
        this.injectedContexts.clear();
        this.updateWordCount();
    }

    private void cmdNewDocumentActionPerformed(java.awt.event.ActionEvent evt) {
        if (this.caseView != null) {
            AiChatMessageMarkdownPanel p = findLastMessagePanel();
            if (p != null) {
                this.caseView.newDocumentDialog(null, null, false, null, null, null, null, null, p.getMessage().getContent());
            }
        }
    }

    private void cmdTranscribeActionPerformed(java.awt.event.ActionEvent evt) {
        if (!isRecording) {
            if (!startRecording()) {
                return;
            }
            ClientSettings.getInstance().setConfiguration(ClientSettings.CONF_SOUND_LASTRECORDINGDEVICE, (String) this.cmbDevices.getSelectedItem());
        } else {
            try {
                stopRecording();
            } catch (IOException ex) {
                log.error("Error stopping recording", ex);
                ThreadUtils.showErrorDialog(this, "Fehler beim Stoppen der Aufnahme: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR);
            }
        }
    }

    private void cmdPromptMouseReleased(java.awt.event.MouseEvent evt) {
        try {
            AssistantAccess ingo = AssistantAccess.getInstance();
            ingo.populatePromptMenu(this.popAssistant, AiCapability.REQUESTTYPE_CHAT, (AssistantPrompt p) -> {
                if (!p.getPrompt().contains("{{")) {
                    this.taPrompt.setText(p.getPrompt());
                } else {
                    HashMap<String, Object> placeHolders = TemplatesUtil.getPlaceHolderValues(p.getPrompt(), selectedCase, this.parties, null, null, this.allPartyTypes, this.formPlaceHolders, this.formPlaceHolderValues, this.caseLawyer, this.caseAssistant);
                    String promptWithValues = TemplatesUtil.replacePlaceHolders(p.getPrompt(), placeHolders);
                    this.taPrompt.setText(promptWithValues);
                }
            });

            this.popAssistant.show(this.cmdPrompt, evt.getX(), evt.getY());
        } catch (Exception ex) {
            log.error("Error loading custom prompts", ex);
            ThreadUtils.showErrorDialog(this, "Fehler beim Laden der eigenen Prompts: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR);
        }
    }

    /**
     * Creates and styles an AiChatMessageMarkdownPanel with gray-tone
     * rounded bubble appearance.
     */
    private AiChatMessageMarkdownPanel createStyledMessagePanel(Message msg, JDialog owner) {
        AiChatMessageMarkdownPanel panel = new AiChatMessageMarkdownPanel(msg, owner);
        styleMessageBubble(panel, Message.ROLE_USER.equals(msg.getRole()));
        return panel;
    }

    /**
     * Re-applies gray bubble styling after a setMessage call has reset colors.
     */
    private void restyleMessagePanel(AiChatMessageMarkdownPanel panel) {
        styleMessageBubble(panel, Message.ROLE_USER.equals(panel.getMessage().getRole()));
    }

    private void removePlaceholder() {
        if (pnlPlaceholder != null) {
            pnlMessages.removeAll();
            pnlPlaceholder = null;
        }
    }

    /**
     * @return true if the request finished synchronously without tool calls and without any answer text
     */
    private static boolean isEmptyFinalAnswer(AiRequestStatus status) {
        if (status == null || status.isAsync() || status.getResponse() == null
                || !AiResponse.STATUS_FINISHED.equals(status.getResponse().getStatus())) {
            return false;
        }
        AiResponse r = status.getResponse();
        if (r.getToolCalls() != null && !r.getToolCalls().isEmpty()) {
            return false;
        }
        if (r.getOutputData() != null) {
            for (OutputData o : r.getOutputData()) {
                if (o.getStringData() != null && !o.getStringData().trim().isEmpty()) {
                    return false;
                }
                if (o.getData() != null && o.getData().length > 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private void logToolRequest(String phase, List<ToolDefinition> tools) {
        log.info("AI chat " + phase + " request with " + (tools == null ? 0 : tools.size()) + " tools, " + messages.size() + " messages");
        if (!log.isDebugEnabled()) {
            return;
        }
        if (tools != null) {
            StringBuilder names = new StringBuilder();
            for (ToolDefinition td : tools) {
                if (names.length() > 0) {
                    names.append(",");
                }
                names.append(td.getId());
            }
            log.debug("AI chat " + phase + " request tools: " + names);
        }
        StringBuilder roles = new StringBuilder();
        for (Message m : messages) {
            if (roles.length() > 0) {
                roles.append(" | ");
            }
            roles.append(m.getRole());
            if (m.getToolName() != null) {
                roles.append("(").append(m.getToolName()).append(")");
            }
            roles.append(":").append(m.getContent() == null ? "null" : m.getContent().length());
        }
        log.debug("AI chat " + phase + " request messages (role:chars): " + roles);
    }

    private void logToolResponse(String phase, AiRequestStatus status) {
        if (!log.isDebugEnabled()) {
            return;
        }
        if (status == null) {
            log.debug("AI chat " + phase + " response: null");
            return;
        }
        StringBuilder calls = new StringBuilder();
        if (status.getResponse() != null && status.getResponse().getToolCalls() != null) {
            for (ToolCall tc : status.getResponse().getToolCalls()) {
                if (calls.length() > 0) {
                    calls.append(",");
                }
                calls.append(tc.getToolName());
            }
        }
        log.debug("AI chat " + phase + " response: status=" + status.getStatus() + ", async=" + status.isAsync()
                + ", httpStatus=" + status.getHttpStatus()
                + ", details=" + status.getStatusDetails()
                + ", responseStatus=" + (status.getResponse() == null ? "null" : status.getResponse().getStatus())
                + ", toolCalls=[" + calls + "]");
        if (status.getResponse() != null) {
            AiResponse r = status.getResponse();
            log.debug("AI chat " + phase + " response details: statusMessage=" + r.getStatusMessage()
                    + ", executionMillis=" + r.getExecutionMillis()
                    + ", outputData=" + (r.getOutputData() == null ? "null" : r.getOutputData().size())
                    + ", messages=" + (r.getMessages() == null ? "null" : r.getMessages().size()));
            if (r.getOutputData() != null) {
                for (OutputData o : r.getOutputData()) {
                    String text = o.getStringData();
                    log.debug("AI chat " + phase + " output: type=" + o.getType() + ", chars=" + (text == null ? "null" : text.length())
                            + ", text=" + (text == null ? "" : text.substring(0, Math.min(text.length(), 500)).replace('\n', ' ')));
                }
            }
        }
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scrollMessages.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private List<String[]> extractDocumentReferences(String toolResult) {
        List<String[]> docs = new ArrayList<>();
        try {
            org.json.simple.JsonObject json = (org.json.simple.JsonObject) org.json.simple.Jsoner.deserialize(toolResult);

            // Array format: list_case_documents (with or without query/date filter)
            Object documentsObj = json.get("documents");
            if (documentsObj instanceof org.json.simple.JsonArray) {
                org.json.simple.JsonArray arr = (org.json.simple.JsonArray) documentsObj;
                for (Object item : arr) {
                    if (item instanceof org.json.simple.JsonObject) {
                        org.json.simple.JsonObject docObj = (org.json.simple.JsonObject) item;
                        String id = (String) docObj.get("id");
                        String name = (String) docObj.get("name");
                        if (id != null && name != null) {
                            docs.add(new String[]{id, name});
                        }
                    }
                }
            }

            // Single document format: get_document_text, get_document_content
            if (docs.isEmpty()) {
                String docId = (String) json.get("documentId");
                String docName = (String) json.get("name");
                if (docId != null && docName != null) {
                    docs.add(new String[]{docId, docName});
                }
            }
        } catch (Exception ex) {
            log.debug("Could not parse document references from tool result", ex);
        }
        return docs;
    }

    private void addDocumentButton(JPanel toolPanel, List<String[]> docs) {
        JButton btnDocs = new JButton(docs.size() + " Dok. \u25be");
        ToolCallCard.styleChipButton(btnDocs);
        btnDocs.setToolTipText("Dokumente öffnen");
        btnDocs.addActionListener((ActionEvent e) -> {
            JPopupMenu popup = new JPopupMenu();
            for (int i = 0; i < docs.size(); i++) {
                String docId = docs.get(i)[0];
                String docName = docs.get(i)[1];
                if (i > 0) {
                    popup.addSeparator();
                }
                JMenuItem itemOpen = new JMenuItem(docName + " öffnen");
                itemOpen.setIcon(FileUtils.getInstance().getFileTypeIcon(docName));
                itemOpen.addActionListener((ActionEvent ae) -> {
                    openDocumentById(docId);
                });
                popup.add(itemOpen);
                JMenuItem itemCase = new JMenuItem(docName + " in Akte anzeigen");
                itemCase.setIcon(new ImageIcon(getClass().getResource("/icons/folder.png")));
                itemCase.addActionListener((ActionEvent ae) -> {
                    showDocumentInCase(docId);
                });
                popup.add(itemCase);
            }
            popup.show(btnDocs, 0, btnDocs.getHeight());
        });
        toolPanel.add(btnDocs);
        toolPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, toolPanel.getPreferredSize().height));
        toolPanel.revalidate();
        toolPanel.repaint();
    }

    private void openDocumentById(String documentId) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                try {
                    ClientSettings settings = ClientSettings.getInstance();
                    JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
                    ArchiveFileServiceRemote svc = locator.lookupArchiveFileServiceRemote();
                    ArchiveFileDocumentsBean docBean = svc.getDocument(documentId);
                    if (docBean == null) {
                        log.error("Document not found: " + documentId);
                        return null;
                    }
                    ArchiveFileBean caseDto = svc.getArchiveFile(docBean.getArchiveFileKey().getId());
                    if (caseDto == null) {
                        log.error("Case not found for document: " + documentId);
                        return null;
                    }
                    com.jdimension.jlawyer.client.utils.CaseUtils.openDocument(caseDto, docBean, false, AssistantChatPanel.this);
                } catch (Exception ex) {
                    log.error("Error opening document: " + documentId, ex);
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(AssistantChatPanel.this, "Dokument konnte nicht geöffnet werden: " + ex.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
                    });
                }
                return null;
            }
        }.execute();
    }

    private void showDocumentInCase(String documentId) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                try {
                    ClientSettings settings = ClientSettings.getInstance();
                    JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());
                    ArchiveFileServiceRemote svc = locator.lookupArchiveFileServiceRemote();
                    ArchiveFileDocumentsBean docBean = svc.getDocument(documentId);
                    if (docBean == null) {
                        log.error("Document not found: " + documentId);
                        return null;
                    }
                    ArchiveFileBean caseDto = svc.getArchiveFile(docBean.getArchiveFileKey().getId());
                    if (caseDto == null) {
                        log.error("Case not found for document: " + documentId);
                        return null;
                    }
                    String docName = docBean.getName();
                    SwingUtilities.invokeLater(() -> {
                        try {
                            EditorNavigationUtils.showCase(caseDto, docName);
                        } catch (Exception ex) {
                            log.error("Error opening case editor", ex);
                            JOptionPane.showMessageDialog(AssistantChatPanel.this, "Akte konnte nicht geöffnet werden: " + ex.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
                        }
                    });
                } catch (Exception ex) {
                    log.error("Error loading document/case: " + documentId, ex);
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(AssistantChatPanel.this, "Akte konnte nicht geöffnet werden: " + ex.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
                    });
                }
                return null;
            }
        }.execute();
    }

    /**
     * Adds cards for the cases, contacts and documents the tools of an answer created to the
     * transcript, so the user can navigate to them.
     */
    private void addCreatedItemsPanel(List<CreatedItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        CreatedItemsPanel panel = new CreatedItemsPanel(items, new CreatedItemsPanel.Navigator() {
            @Override
            public void open(CreatedItem item) {
                openCreatedItem(item);
            }

            @Override
            public void showInCase(CreatedItem item) {
                if (EditorNavigationUtils.checkUnsavedChanges(AssistantChatPanel.this)) {
                    showDocumentInCase(item.getId());
                }
            }
        });
        removePlaceholder();
        pnlMessages.add(panel);
        pnlMessages.revalidate();
        pnlMessages.repaint();
    }

    private void openCreatedItem(CreatedItem item) {
        if (item.getKind() == CreatedItem.Kind.DOCUMENT) {
            openDocumentById(item.getId());
            return;
        }
        if (!EditorNavigationUtils.checkUnsavedChanges(this)) {
            return;
        }
        new SwingWorker<Object, Void>() {
            @Override
            protected Object doInBackground() throws Exception {
                JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(ClientSettings.getInstance().getLookupProperties());
                if (item.getKind() == CreatedItem.Kind.CASE) {
                    return locator.lookupArchiveFileServiceRemote().getArchiveFile(item.getId());
                }
                return locator.lookupAddressServiceRemote().getAddress(item.getId());
            }

            @Override
            protected void done() {
                String what = item.getKind() == CreatedItem.Kind.CASE ? "Akte" : "Kontakt";
                try {
                    Object bean = get();
                    if (bean == null) {
                        JOptionPane.showMessageDialog(AssistantChatPanel.this, what + " " + item.getTitle() + " wurde nicht gefunden.", "Hinweis", JOptionPane.INFORMATION_MESSAGE);
                    } else if (bean instanceof ArchiveFileBean) {
                        EditorNavigationUtils.showCase((ArchiveFileBean) bean, null);
                    } else {
                        EditorNavigationUtils.showContact((AddressBean) bean);
                    }
                } catch (Exception ex) {
                    log.error("Error opening " + item.getKind() + " " + item.getId(), ex);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(AssistantChatPanel.this, what + " konnte nicht geöffnet werden: " + cause.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private String formatParamTooltip(String argumentsJson) {
        try {
            org.json.simple.JsonObject args = (org.json.simple.JsonObject) org.json.simple.Jsoner.deserialize(argumentsJson);
            StringBuilder sb = new StringBuilder("<html>");
            for (Map.Entry<String, Object> entry : args.entrySet()) {
                sb.append("<b>").append(entry.getKey()).append("</b>: ")
                  .append(entry.getValue()).append("<br>");
            }
            sb.append("</html>");
            return sb.toString();
        } catch (Exception ex) {
            return argumentsJson;
        }
    }

    /**
     * Applies rounded FlatLineBorder and gray-tone colors to a message bubble.
     */
    private void styleMessageBubble(AiChatMessageMarkdownPanel panel, boolean isUser) {
        AiChatTranscript.styleMessageBubble(panel, isUser);
    }

    /**
     * Finds the last AiChatMessageMarkdownPanel in pnlMessages,
     * skipping rigid areas and wrapper panels.
     */
    private AiChatMessageMarkdownPanel findLastMessagePanel() {
        for (int i = pnlMessages.getComponentCount() - 1; i >= 0; i--) {
            Component comp = pnlMessages.getComponent(i);
            if (comp instanceof AiChatMessageMarkdownPanel) {
                return (AiChatMessageMarkdownPanel) comp;
            }
            // check inside wrapper panels (e.g. truncated user message wrappers)
            if (comp instanceof JPanel) {
                JPanel panel = (JPanel) comp;
                for (int j = panel.getComponentCount() - 1; j >= 0; j--) {
                    if (panel.getComponent(j) instanceof AiChatMessageMarkdownPanel) {
                        return (AiChatMessageMarkdownPanel) panel.getComponent(j);
                    }
                }
            }
        }
        return null;
    }

    /**
     * Wraps a long user message in a collapsible panel that shows a truncated
     * preview with a "mehr anzeigen" link. Returns null if the message is short
     * enough to display in full.
     */
    private JPanel wrapUserMessage(AiChatMessageMarkdownPanel fullPanel, String content, JDialog owner) {
        return AiChatTranscript.wrapLongUserMessage(fullPanel, content, owner, pnlMessages);
    }

    private List<ParameterData> getParameters() {
        List<ParameterData> parameters = new ArrayList<>();
        for (int i = 0; i < this.capability.getParameters().size(); i++) {
            ParameterData d = new ParameterData();
            d.setId(this.capability.getParameters().get(i).getId());
            Component component = this.pnlParameters.getComponent(2 * i + 1);
            if (component instanceof JTextField) {
                String value = ((JTextField) component).getText();
                d.setValue(value);
            } else if (component instanceof JComboBox) {
                String value = ((JComboBox) component).getEditor().getItem().toString();
                d.setValue(value);
            }
            parameters.add(d);
        }
        return parameters;
    }

    private List<InputData> getTranscribeInputs(byte[] wavContent) {
        ArrayList<InputData> inputs = new ArrayList<>();
        InputData i = new InputData();
        i.setFileName("Sounddatei.wav");
        i.setType("file");
        i.setBase64(true);
        i.setData(wavContent);
        inputs.add(i);
        return inputs;
    }

    private boolean startRecording() {
        try {
            String selectedDeviceName = (String) this.cmbDevices.getSelectedItem();
            targetDataLine = AudioUtils.openMicrophone(selectedDeviceName);
            targetDataLine.start();

            byteArrayOutputStream = new ByteArrayOutputStream();

            isRecording = true;
            cmdTranscribe.setOpaque(true);
            cmdTranscribe.setBackground(DefaultColorTheme.COLOR_LOGO_GREEN);

            new Thread(() -> {
                try {
                    byte[] buffer = new byte[4096];
                    while (isRecording) {
                        int bytesRead = targetDataLine.read(buffer, 0, buffer.length);
                        byteArrayOutputStream.write(buffer, 0, bytesRead);
                    }
                } catch (Exception e) {
                    log.error("Unable to read microphone audio stream", e);
                    ThreadUtils.showErrorDialog(this, "Aufnahmefehler: " + e.getMessage(), DesktopUtils.POPUP_TITLE_ERROR);
                }
            }).start();
            return true;
        } catch (Exception ex) {
            log.error("Unable to start recording microphone audio stream", ex);
            ThreadUtils.showErrorDialog(this, "Aufnahme konnte nicht gestartet werden: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR);
            return false;
        }
    }

    private void stopRecording() throws IOException {
        isRecording = false;

        if (targetDataLine != null) {
            targetDataLine.stop();
            targetDataLine.close();
        }
        byteArrayOutputStream.flush();
        byte[] dictatePart = byteArrayOutputStream.toByteArray();

        this.cmdTranscribe.setIcon(new ImageIcon(getClass().getResource("/icons16/material/baseline_hourglass_top_black_48dp.png")));
        this.cmdTranscribe.setOpaque(true);
        this.cmdTranscribe.setBackground(Color.ORANGE);
        try {

            List<ParameterData> params = new ArrayList<>();
            if (transcribeCapability.getParameters() != null && !transcribeCapability.getParameters().isEmpty()) {
                params = getParameters();
            }

            final List<ParameterData> fParams = params;

            AtomicReference<AiRequestStatus> resultRef = new AtomicReference<>();

            SwingWorker<Void, Void> worker = new SwingWorker<>() {

                @Override
                protected Void doInBackground() throws Exception {
                    cmdTranscribe.setIcon(new ImageIcon(getClass().getResource("/icons16/material/baseline_hourglass_top_black_48dp.png")));
                    cmdTranscribe.setOpaque(true);
                    cmdTranscribe.setBackground(Color.ORANGE);

                    List<InputData> inputs = getTranscribeInputs(AudioUtils.generateWAV(dictatePart));

                    ClientSettings settings = ClientSettings.getInstance();
                    try {
                        JLawyerServiceLocator locator = JLawyerServiceLocator.getInstance(settings.getLookupProperties());

                        AiRequestStatus status = locator.lookupIntegrationServiceRemote().submitAssistantRequest(
                            transcribeConfig,
                            transcribeCapability.getRequestType(),
                            transcribeCapability.getActionId(),
                            transcribeCapability.getModelRef(),
                            null,
                            null,
                            transcribeCapability.isAsyncRecommended(),
                            fParams,
                            inputs,
                            null,
                            null,
                            null
                        );

                        resultRef.set(status);

                    } catch (Throwable t) {
                        log.error("Error processing AI transcription request", t);
                        AiRequestStatus status = new AiRequestStatus();
                        status.setStatus("failed");
                        status.setStatusDetails(t.getMessage());
                        resultRef.set(status);
                    }
                    return null;
                }

                @Override
                protected void done() {
                    cmdTranscribe.setIcon(new ImageIcon(getClass().getResource("/icons16/material/baseline_mic_black_48dp.png")));
                    cmdTranscribe.setOpaque(true);
                    cmdTranscribe.setBackground(cmdTranscribeOriginalBackground);

                    AiRequestStatus status = resultRef.get();
                    if (status != null) {
                        String resultText = "";
                        if (status.isError()) {
                            resultText = status.getStatus() + ": " + status.getStatusDetails();
                            log.error("Transcription failed: " + status.getStatusDetails());
                            ThreadUtils.showErrorDialog(AssistantChatPanel.this, "Transkription fehlgeschlagen: " + status.getStatusDetails(), DesktopUtils.POPUP_TITLE_ERROR);
                        } else {
                            StringBuilder resultString = new StringBuilder();
                            for (OutputData o : status.getResponse().getOutputData()) {
                                if (o.getType().equalsIgnoreCase(OutputData.TYPE_STRING)) {
                                    resultString.append(o.getStringData());
                                }
                            }
                            resultText = resultString.toString();
                        }

                        if (!resultText.isEmpty() && !status.isError()) {
                            String currentText = taPrompt.getText();
                            if (!currentText.isEmpty() && !currentText.endsWith(" ") && !currentText.endsWith("\n")) {
                                currentText += " ";
                            }
                            taPrompt.setText(currentText + resultText);
                            taPrompt.requestFocusInWindow();
                            taPrompt.setCaretPosition(taPrompt.getText().length());
                        }
                    }
                }
            };

            worker.execute();

        } catch (Exception ex) {
            log.error("Error during transcription", ex);
            ThreadUtils.showErrorDialog(this, "Transkriptionsfehler: " + ex.getMessage(), DesktopUtils.POPUP_TITLE_ERROR);
        }
    }
}
