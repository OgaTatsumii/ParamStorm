package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.core.Range;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import burp.api.montoya.ui.editor.EditorOptions;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import paramstorm.core.Flag;
import paramstorm.core.FuzzPoint;
import paramstorm.core.FuzzResult;
import paramstorm.core.MarkerParser;
import paramstorm.core.ParamExtractor;
import paramstorm.core.ParamLibrary;
import paramstorm.core.ParamLocation;
import paramstorm.core.PayloadEncoding;
import paramstorm.core.PayloadStore;
import paramstorm.core.Project;
import paramstorm.core.ProjectCodec;
import paramstorm.core.ProjectStore;
import paramstorm.core.RequestParts;
import paramstorm.engine.FuzzEngine;
import paramstorm.engine.OobSession;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Tab chính của ParamStorm: toolbar + sidebar + bảng kết quả + editor request/response. */
public final class ParamStormTab {

    private static final int SIDEBAR_WIDTH = 260;
    /** Mục "không lọc" trong ô chọn preset; đặt tên khó trùng với tên preset do user import. */
    private static final String ALL_PRESETS = "All presets";

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout());

    private final ResultsTableModel tableModel = new ResultsTableModel();
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<ResultsTableModel> sorter = new CyclingSorter(tableModel);
    private final FilterState filter = new FilterState();

    private final AccentButton startButton = new AccentButton("Start Fuzz", true);
    private final AccentButton cancelButton = new AccentButton("Cancel", false);
    private final AccentButton clearButton = new AccentButton("Clear", false);
    private final AccentButton onlyFlagged = new AccentButton("Only flagged", false);
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final JSpinner threadSpinner = new JSpinner(new SpinnerNumberModel(15, 1, 64, 1));
    private final JSpinner rateSpinner = new JSpinner(new SpinnerNumberModel(20, 1, 1000, 1));
    private final JCheckBox unlimitedToggle = new JCheckBox("Unlimited (no rate limit)", true);
    private final JSpinner latencySpinner = new JSpinner(new SpinnerNumberModel(300, 1, 60000, 50));
    private final JCheckBox oobToggle = new JCheckBox("Use Burp Collaborator (OOB)");
    private OobSession oobSession;
    private final JTextArea logArea = new JTextArea();
    private final JPanel logPanel = new JPanel(new BorderLayout());
    /** Lớp phủ: nội dung chính nằm dưới, panel Log + rail nổi đè lên trên (không đẩy co layout). */
    /** doLayout() chạy đồng bộ mỗi lần validate -> căn lại overlay ngay khi nav đổi bề rộng
     *  (không chờ componentResized nên không còn khoảng trống/giật khi thu-mở Dashboard). */
    private final JLayeredPane layered = new JLayeredPane() {
        @Override public void doLayout() { relayoutOverlay(); }
    };
    private Component overlayBase;
    private LogRail logRail;
    private LogScrim logScrim;
    private static final int LOG_WIDTH = 360;
    private static final int RAIL_WIDTH = 24;
    /** 0 = đóng, 1 = mở hẳn; animate bằng Timer cho mượt. */
    private double logFraction;
    private double logTarget;
    private Timer logTimer;
    /** Vị trí dọc của rail theo tỉ lệ chiều cao (0=trên, 1=dưới) — người dùng kéo để đặt lại. */
    private double logRailY = 0.5;
    /** Có lỗi mới ghi khi panel Log đang đóng -> chấm đỏ trên rail cho người dùng để ý. */
    private boolean logUnseenError;
    private final JLabel rateLabel = new JLabel();
    private volatile long fuzzStartMs;
    private final StatsBar statsBar = new StatsBar();
    private final JLabel countLabel = new JLabel();
    private final JButton requestChip = new JButton();
    private final JComboBox<String> statusCombo = new JComboBox<>(new String[]{"All", "2xx", "3xx", "4xx", "5xx"});
    private final JComboBox<String> flagCombo =
            new JComboBox<>(new String[]{"All flags", "HIT", "OUTLIER", "XSS?", "OOB", "ERROR", "None"});
    private final JCheckBox uniqueLengthToggle = new JCheckBox("Unique length");
    private final JComboBox<String> presetCombo = new JComboBox<>();
    /** Bật khi đang nạp lại item cho presetCombo, để bỏ qua ActionEvent do chính việc nạp sinh ra. */
    private boolean syncingPresets;
    private final JTextField searchField = new JTextField();

    /** Giá trị bơm khi một param chưa có giá trị mẫu nào. */
    private static final String INJECT_CANARY = "paramstorm1";

    // ---- Dashboard: nav trái + CardLayout cho Fuzz / Param Store / Settings ----
    /** Mục đang xem: "fuzz" | "store" | "settings". */
    private String currentView = "fuzz";
    private final CardLayout mainCards = new CardLayout();
    private final JPanel mainCardsPanel = new JPanel(mainCards);
    private final CardLayout leftCards = new CardLayout();
    private final JPanel leftCardsPanel = new JPanel(leftCards);
    private final CardLayout actionCards = new CardLayout();
    private final JPanel actionCardsPanel = new JPanel(actionCards);
    private final java.util.Map<String, JComponent> navItems = new LinkedHashMap<>();
    private JPanel navPanel;
    private JPanel navBrand;
    private JButton navToggle;
    private boolean navCollapsed;
    private static final int NAV_WIDTH = 188;
    private static final int NAV_WIDTH_MIN = 52;

    // ---- Param Store (inject) action bar ----
    private final AccentButton runInjectButton = new AccentButton("Run Inject", true);
    private final AccentButton injectCancelButton = new AccentButton("Cancel", false);
    private final JComboBox<String> injectTargetCombo = new JComboBox<>();
    /** Key request tương ứng từng item của injectTargetCombo; phần tử đầu (null) = tất cả. */
    private final List<String> injectTargetKeys = new ArrayList<>();
    private final JProgressBar injectProgress = new JProgressBar(0, 100);
    private final JLabel injectStat = new JLabel();
    /** Collaborator được bật tự động do preset OOB (để biết khi nào được phép tự tắt lại). */
    private boolean oobAutoSet;

    private final PayloadStore payloadStore = PayloadStore.withDefaults();
    private final ParamLibrary paramLibrary = new ParamLibrary();
    private final RequestsPanel requestsPanel;
    private final PayloadPanel payloadPanel;
    private final ParamLibraryPanel paramLibraryPanel;

    private final HttpRequestEditor requestEditor;
    private final HttpResponseEditor responseEditor;
    private final AccentButton sendButton = new AccentButton("Send", true);
    private final AccentButton organizerButton = new AccentButton("Send to Organizer", false);
    private final AccentButton addMarkerButton = new AccentButton("Add §", false);
    private final AccentButton clearMarkerButton = new AccentButton("Clear §", false);
    private final JComboBox<String> encodingCombo =
            new JComboBox<>(new String[]{"Auto", "Raw", "Query", "Form", "JSON", "XML"});
    private HttpService currentService;
    private volatile FuzzEngine runningEngine;

    private final Map<String, HttpRequestResponse> loaded = new LinkedHashMap<>();
    /** requestKey -> điểm bôi đen thủ công; request nào có ở đây thì chỉ fuzz đúng vùng đó. */
    private final Map<String, FuzzPoint> selectionPoints = new LinkedHashMap<>();
    private int requestCounter;

    // ---- Project management: nhiều project (requests + params), lưu qua Burp, export/import file ----
    private ProjectStore projectStore;
    private final JComboBox<String> projectCombo = new JComboBox<>();
    private final List<String> projectIds = new ArrayList<>();
    private final JLabel projectSummary = new JLabel();
    private final JLabel projectSaved = new JLabel();
    /** Đang nạp lại projectCombo -> bỏ qua ActionEvent do chính việc nạp sinh ra. */
    private boolean syncingProjectCombo;
    /** Đang áp project (clear + dựng lại) -> không auto-save giữa chừng. */
    private boolean applyingProject;
    /** Debounce lưu project khi sửa value param liên tục. */
    private Timer projectSaveTimer;

    public ParamStormTab(MontoyaApi api) {
        this.api = api;
        this.requestEditor = api.userInterface().createHttpRequestEditor();
        this.responseEditor = api.userInterface().createHttpResponseEditor(EditorOptions.READ_ONLY);
        this.requestsPanel = new RequestsPanel(this::onRequestSelected, this::onRequestRemoved);
        this.payloadPanel = new PayloadPanel(payloadStore, requestsPanel::requestCount,
                this::refreshPresetChoices);
        this.paramLibraryPanel = new ParamLibraryPanel(paramLibrary, this::collectParamsFromLoaded,
                new ParamLibraryPanel.Source() {
                    @Override public List<ParamLibraryPanel.Ref> requests() {
                        List<ParamLibraryPanel.Ref> out = new ArrayList<>();
                        for (String key : loaded.keySet()) {
                            out.add(new ParamLibraryPanel.Ref(key, labelFor(key)));
                        }
                        return out;
                    }
                    @Override public List<ParamLibraryPanel.Hit> paramsOf(String key) {
                        HttpRequestResponse rr = loaded.get(key);
                        if (rr == null) {
                            return List.of();
                        }
                        List<ParamLibraryPanel.Hit> out = new ArrayList<>();
                        for (FuzzPoint p : new ParamExtractor()
                                .extract(RequestParts.parse(rr.request().toString()))) {
                            if (isStoreLocation(p.location())) {
                                out.add(new ParamLibraryPanel.Hit(p.name(), p.originalValue(), p.location()));
                            }
                        }
                        return out;
                    }
                }, this::scheduleProjectSave);

        requestsPanel.setCounter(this::countFor);
        requestsPanel.setOnChanged(this::scheduleProjectSave);
        refreshPresetChoices();
        oobToggle.addActionListener(e -> {
            oobAutoSet = false;   // người dùng tự bật/tắt -> không cho preset tự tắt lại nữa
            onOobToggled();
        });

        sendButton.setEnabled(false);
        sendButton.addActionListener(e -> sendManually());
        organizerButton.setEnabled(false);
        organizerButton.addActionListener(e -> sendToOrganizer());
        addMarkerButton.setToolTipText("Select a span in the request, then click to mark it as §...§."
                + " Start Fuzz then fuzzes the marked positions.");
        addMarkerButton.addActionListener(e -> addMarker());
        clearMarkerButton.addActionListener(e -> clearMarkers());
        encodingCombo.setToolTipText("How to encode marker payloads. Auto = detect by position"
                + " (query / form / JSON / XML).");
        encodingCombo.setMaximumSize(new Dimension(90, 24));

        JPanel editorsToolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        editorsToolbar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.BORDER));
        editorsToolbar.add(sendButton);
        editorsToolbar.add(organizerButton);
        editorsToolbar.add(new JLabel("  |  "));
        editorsToolbar.add(addMarkerButton);
        editorsToolbar.add(clearMarkerButton);
        editorsToolbar.add(new JLabel("Encode:"));
        editorsToolbar.add(encodingCombo);

        JSplitPane editorsSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                requestEditor.uiComponent(), responseEditor.uiComponent());
        editorsSplit.setResizeWeight(0.5);

        JPanel editorsPanel = new JPanel(new BorderLayout());
        editorsPanel.add(editorsToolbar, BorderLayout.NORTH);
        editorsPanel.add(editorsSplit, BorderLayout.CENTER);
        bindSendShortcut(editorsPanel);

        // Vùng kết quả + editor dùng CHUNG cho cả Fuzz và Param Store; chỉ sidebar trái + thanh action
        // đổi theo mục đang xem (lọc theo cờ inject để Fuzz chỉ thấy kết quả fuzz, Store chỉ thấy inject).
        JSplitPane rightSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, buildResultsPanel(), editorsPanel);
        rightSplit.setResizeWeight(0.72);

        leftCardsPanel.add(buildSidebar(), "fuzz");
        leftCardsPanel.add(paramLibraryPanel, "store");
        leftCardsPanel.setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));
        leftCardsPanel.setMinimumSize(new Dimension(SIDEBAR_WIDTH, 0));

        actionCardsPanel.add(buildFuzzActions(), "fuzz");
        actionCardsPanel.add(buildInjectActions(), "store");

        JPanel workRight = new JPanel(new BorderLayout());
        workRight.add(actionCardsPanel, BorderLayout.NORTH);
        workRight.add(rightSplit, BorderLayout.CENTER);

        JPanel workCard = new JPanel(new BorderLayout());
        workCard.add(leftCardsPanel, BorderLayout.WEST);
        workCard.add(workRight, BorderLayout.CENTER);

        mainCardsPanel.add(workCard, "work");
        mainCardsPanel.add(buildProjectCard(), "project");
        mainCardsPanel.add(buildSettingsCard(), "settings");

        // Lớp phủ: nội dung chính ở lớp dưới (full); panel Log + rail ở lớp trên (nổi đè, không đẩy layout).
        overlayBase = mainCardsPanel;
        logRail = new LogRail();
        logScrim = new LogScrim();
        layered.add(mainCardsPanel, JLayeredPane.DEFAULT_LAYER);
        layered.add(logScrim, Integer.valueOf(50));
        layered.add(buildLogPanel(), JLayeredPane.PALETTE_LAYER);
        layered.add(logRail, JLayeredPane.MODAL_LAYER);
        // Căn overlay nằm trong layered.doLayout() (ghi đè ở field) nên chạy đồng bộ mỗi lần validate.

        JPanel shell = new JPanel(new BorderLayout());
        shell.add(buildNav(), BorderLayout.WEST);
        shell.add(layered, BorderLayout.CENTER);
        root.add(shell, BorderLayout.CENTER);

        // Project: nạp registry (sống qua reload) rồi dựng lại project đang active.
        projectStore = new ProjectStore(new BurpProjectPersistence(api.persistence().extensionData()));
        api.extension().registerUnloadingHandler(this::saveActiveNow);
        applyProject(projectStore.active());
        refreshProjectBar();

        selectView("fuzz");
        refreshStats();
        log("ParamStorm ready.");
    }

    /**
     * Căn lại lớp phủ theo logFraction (0=đóng, 1=mở): panel Log trượt từ phải vào, rail là cái
     * tay cầm bám mép trái của panel (đóng -> rail nằm sát mép phải khung).
     */
    private void relayoutOverlay() {
        int w = layered.getWidth();
        int h = layered.getHeight();
        if (overlayBase != null) {
            overlayBase.setBounds(0, 0, w, h);
        }
        int visible = (int) Math.round(LOG_WIDTH * logFraction);
        int panelX = w - visible;                 // mở dần -> mép trái panel đi từ w về w-LOG_WIDTH
        if (logScrim != null) {
            logScrim.setBounds(0, 0, w, h);
            logScrim.setVisible(logFraction > 0.001);
        }
        logPanel.setBounds(panelX, 0, LOG_WIDTH, h);
        logPanel.setVisible(visible > 0);
        if (logRail != null) {
            int tabH = Math.min(96, h);           // rail là cái tay cầm nhỏ, vị trí dọc do người dùng kéo
            int cy = (int) Math.round(h * logRailY);
            int y = Math.max(0, Math.min(h - tabH, cy - tabH / 2));
            logRail.setBounds(panelX - RAIL_WIDTH, y, RAIL_WIDTH, tabH);
        }
    }

    /** Mở/đóng panel Log với animation trượt mượt. */
    private void toggleLog() {
        logTarget = (logTarget < 0.5) ? 1.0 : 0.0;
        if (logTarget > 0.5) {
            logUnseenError = false;
        }
        if (logTimer == null) {
            logTimer = new Timer(15, e -> {
                double diff = logTarget - logFraction;
                if (Math.abs(diff) < 0.012) {
                    logFraction = logTarget;
                    logTimer.stop();
                } else {
                    logFraction += diff * 0.28;   // ease-out
                }
                relayoutOverlay();
                layered.repaint();
            });
        }
        if (!logTimer.isRunning()) {
            logTimer.start();
        }
    }

    /** Panel Log nổi đè bên phải; trượt ra/vào bằng rail (tay cầm) ở mép trái của nó. */
    private JPanel buildLogPanel() {
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        logArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        JLabel title = new JLabel("Activity log");
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        title.setForeground(Palette.ACCENT);

        JButton clear = new JButton("Clear");
        clear.setBorderPainted(false);
        clear.setContentAreaFilled(false);
        clear.setForeground(Palette.ACCENT);
        clear.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        clear.addActionListener(e -> logArea.setText(""));

        JButton close = new JButton("\u2715");
        close.setBorderPainted(false);
        close.setContentAreaFilled(false);
        close.setToolTipText("Hide log");
        close.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        close.addActionListener(e -> toggleLog());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actions.setOpaque(false);
        actions.add(clear);
        actions.add(close);

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(5, 10, 5, 4)));
        header.add(title, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        logPanel.add(header, BorderLayout.NORTH);
        logPanel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        // Opaque để che nội dung dưới; viền trái 1px xám nhạt cho mềm (bóng đổ do scrim lo).
        logPanel.setOpaque(true);
        logPanel.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, Palette.BORDER));
        logPanel.setVisible(false);
        return logPanel;
    }

    /** Ghi 1 dòng log (kèm giờ) vào panel Log và Burp Output. */
    private void log(String msg) {
        appendLog(msg, false);
        api.logging().logToOutput("ParamStorm: " + msg);
    }

    /** Ghi 1 dòng lỗi; chấm đỏ trên rail nếu panel đang đóng. */
    private void logError(String msg) {
        appendLog("[ERROR] " + msg, true);
        api.logging().logToError("ParamStorm: " + msg);
    }

    private void appendLog(String msg, boolean error) {
        String stamp = java.time.LocalTime.now().withNano(0).toString();
        String line = stamp + "  " + msg + "\n";
        SwingUtilities.invokeLater(() -> {
            logArea.append(line);
            logArea.setCaretPosition(logArea.getDocument().getLength());
            if (error && logTarget < 0.5) {
                logUnseenError = true;
                if (logRail != null) {
                    logRail.repaint();
                }
            }
        });
    }

    public Component uiComponent() {
        return root;
    }

    /**
     * Áp theme của Burp rồi cài lại renderer của mình.
     * Bắt buộc theo thứ tự này: applyThemeToComponent ghi đè cell renderer,
     * nên nếu cài renderer trước thì bảng/list sẽ rơi về renderer mặc định.
     */
    public void applyTheme() {
        api.userInterface().applyThemeToComponent(root);
        installRenderers();
        selectView(currentView);   // tô lại nav cho đúng mục (theme vừa ghi đè màu label)
    }

    // ---------------------------------------------------------------- dashboard nav

    /** Cột điều hướng dọc bên trái: brand + nút thu gọn + các mục Fuzz / Param Store / Settings. */
    private JPanel buildNav() {
        navPanel = new JPanel();
        navPanel.setLayout(new BoxLayout(navPanel, BoxLayout.Y_AXIS));
        navPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Palette.BORDER));
        navPanel.setPreferredSize(new Dimension(NAV_WIDTH, 0));

        JLabel titlePlain = new JLabel("Param");
        titlePlain.setFont(titlePlain.getFont().deriveFont(Font.BOLD, 15f));
        JLabel titleAccent = new JLabel("Storm");
        titleAccent.setFont(titleAccent.getFont().deriveFont(Font.BOLD, 15f));
        titleAccent.setForeground(Palette.ACCENT);
        navBrand = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        navBrand.setOpaque(false);
        navBrand.add(titlePlain);
        navBrand.add(titleAccent);

        navToggle = new JButton(new NavIcon(NavIcon.Kind.CHEVRON_LEFT, 14));
        navToggle.setToolTipText("Collapse sidebar");
        navToggle.setBorderPainted(false);
        navToggle.setContentAreaFilled(false);
        navToggle.setFocusPainted(false);
        navToggle.setMargin(new Insets(2, 4, 2, 4));
        navToggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        navToggle.addActionListener(e -> setNavCollapsed(!navCollapsed));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                BorderFactory.createEmptyBorder(12, 14, 12, 8)));
        header.add(navBrand, BorderLayout.CENTER);
        header.add(navToggle, BorderLayout.EAST);
        navPanel.add(header);

        navPanel.add(navItem("fuzz", "Fuzz", NavIcon.Kind.FUZZ));
        navPanel.add(navItem("store", "Param Store", NavIcon.Kind.STORE));
        navPanel.add(navItem("project", "Project", NavIcon.Kind.PROJECT));
        navPanel.add(navItem("settings", "Settings", NavIcon.Kind.SETTINGS));
        return navPanel;
    }

    private JComponent navItem(String id, String label, NavIcon.Kind kind) {
        JLabel item = new JLabel(label, new NavIcon(kind, 16), SwingConstants.LEFT);
        item.putClientProperty("fullText", label);
        item.setIconTextGap(10);
        item.setOpaque(false);
        item.setToolTipText(label);
        item.setFont(item.getFont().deriveFont(Font.BOLD, 13f));
        item.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        item.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        // mousePressed (không phải mouseClicked): click chỉ bắn khi nhấn+nhả đúng một điểm, rê nhẹ
        // là mất event -> "bấm mà không chuyển". Nhấn xuống là chuyển ngay cho chắc.
        item.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { selectView(id); }
        });
        navItems.put(id, item);
        return item;
    }

    /** Thu gọn / mở lại cột nav: thu gọn thì chỉ còn icon (chữ ẩn, tooltip giữ tên mục). */
    private void setNavCollapsed(boolean collapsed) {
        navCollapsed = collapsed;
        navPanel.setPreferredSize(new Dimension(collapsed ? NAV_WIDTH_MIN : NAV_WIDTH, 0));
        navBrand.setVisible(!collapsed);
        navToggle.setIcon(new NavIcon(collapsed ? NavIcon.Kind.CHEVRON_RIGHT : NavIcon.Kind.CHEVRON_LEFT, 14));
        navToggle.setToolTipText(collapsed ? "Expand sidebar" : "Collapse sidebar");
        for (JComponent comp : navItems.values()) {
            JLabel item = (JLabel) comp;
            String full = (String) item.getClientProperty("fullText");
            item.setText(collapsed ? "" : full);
            item.setHorizontalAlignment(collapsed ? SwingConstants.CENTER : SwingConstants.LEFT);
            item.setBorder(BorderFactory.createEmptyBorder(11, collapsed ? 0 : 16, 11, collapsed ? 0 : 16));
        }
        // Revalidate từ gốc để BorderLayout của shell giãn 'layered' ngay trong lần layout này;
        // layered.doLayout() căn lại overlay đồng bộ nên nội dung phải không chừa khoảng trống.
        Container parent = navPanel.getParent();
        if (parent != null) {
            parent.revalidate();
            parent.repaint();
        } else {
            navPanel.revalidate();
            navPanel.repaint();
        }
    }

    /** Chuyển mục: tô sáng nav, đổi card nội dung + sidebar + thanh action, lọc bảng theo cờ inject. */
    private void selectView(String id) {
        currentView = id;
        for (Map.Entry<String, JComponent> e : navItems.entrySet()) {
            boolean on = e.getKey().equals(id);
            e.getValue().setBackground(on ? Palette.ACCENT : Palette.PANEL);
            e.getValue().setForeground(on ? Color.WHITE : Palette.TEXT);
            e.getValue().setOpaque(on);
        }
        if (id.equals("project")) {
            refreshProjectBar();
            mainCards.show(mainCardsPanel, "project");
            return;
        }
        if (id.equals("settings")) {
            mainCards.show(mainCardsPanel, "settings");
            return;
        }
        mainCards.show(mainCardsPanel, "work");
        boolean store = id.equals("store");
        leftCards.show(leftCardsPanel, store ? "store" : "fuzz");
        actionCards.show(actionCardsPanel, store ? "store" : "fuzz");
        if (store) {
            paramLibraryPanel.rebuild();
            refreshInjectTargets();
        }
        filter.injectView = store;
        applyFilter();
    }

    /** Thanh action của mục Fuzz: Start / Cancel / Clear / Only flagged + progress + thống kê. */
    private JPanel buildFuzzActions() {
        startButton.addActionListener(e -> startFuzz());
        cancelButton.setEnabled(false);
        cancelButton.addActionListener(e -> cancelFuzz());
        clearButton.addActionListener(e -> clearResults());
        onlyFlagged.addActionListener(e -> {
            filter.onlyFlagged = !filter.onlyFlagged;
            onlyFlagged.setActive(filter.onlyFlagged);
            applyFilter();
        });
        progress.setPreferredSize(new Dimension(150, 6));
        progress.setMaximumSize(new Dimension(150, 6));
        progress.setForeground(Palette.ACCENT);

        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        bar.add(startButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(cancelButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(clearButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(onlyFlagged);
        bar.add(Box.createHorizontalGlue());
        rateLabel.setToolTipText("Measured throughput while running");
        bar.add(rateLabel);
        bar.add(Box.createHorizontalStrut(10));
        bar.add(progress);
        bar.add(Box.createHorizontalStrut(10));
        bar.add(statsBar);
        return bar;
    }

    /** Thanh action của mục Param Store: Run Inject vào request đích + progress + thống kê inject. */
    private JPanel buildInjectActions() {
        runInjectButton.addActionListener(e -> startInjection());
        injectCancelButton.setEnabled(false);
        injectCancelButton.addActionListener(e -> cancelFuzz());
        injectTargetCombo.setMaximumSize(new Dimension(320, 26));
        injectTargetCombo.setToolTipText("Which loaded request(s) to inject the enabled params into");
        injectProgress.setPreferredSize(new Dimension(150, 6));
        injectProgress.setMaximumSize(new Dimension(150, 6));
        injectProgress.setForeground(Palette.ACCENT);
        injectStat.setForeground(Palette.DIM);
        refreshInjectTargets();

        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        bar.add(runInjectButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(injectCancelButton);
        bar.add(Box.createHorizontalStrut(12));
        JLabel into = new JLabel("Into:");
        into.setForeground(Palette.DIM);
        bar.add(into);
        bar.add(Box.createHorizontalStrut(6));
        bar.add(injectTargetCombo);
        bar.add(Box.createHorizontalGlue());
        bar.add(injectProgress);
        bar.add(Box.createHorizontalStrut(10));
        bar.add(injectStat);
        return bar;
    }

    /** Nạp lại danh sách request đích cho Param Store (mục đầu = tất cả request đã nạp). */
    private void refreshInjectTargets() {
        String previous = injectTargetKeys.isEmpty() ? null
                : injectTargetKeys.get(Math.max(0, injectTargetCombo.getSelectedIndex()));
        injectTargetKeys.clear();
        injectTargetCombo.removeAllItems();
        injectTargetKeys.add(null);
        injectTargetCombo.addItem("All loaded requests (" + loaded.size() + ")");
        for (String key : loaded.keySet()) {
            injectTargetKeys.add(key);
            injectTargetCombo.addItem(labelFor(key));
        }
        int idx = previous == null ? 0 : Math.max(0, injectTargetKeys.indexOf(previous));
        injectTargetCombo.setSelectedIndex(idx);
    }

    // ---------------------------------------------------------------- sidebar (Fuzz)

    private JPanel buildSidebar() {
        CardLayout cards = new CardLayout();
        JPanel content = new JPanel(cards);
        content.add(requestsPanel, "requests");
        content.add(payloadPanel, "payloads");

        JToggleButton requestsTab = new JToggleButton("Requests", true);
        JToggleButton payloadsTab = new JToggleButton("Payloads");
        ButtonGroup group = new ButtonGroup();
        group.add(requestsTab);
        group.add(payloadsTab);
        requestsTab.addActionListener(e -> {
            cards.show(content, "requests");
            paintTabs(requestsTab, payloadsTab);
        });
        payloadsTab.addActionListener(e -> {
            cards.show(content, "payloads");
            paintTabs(payloadsTab, requestsTab);
        });
        paintTabs(requestsTab, payloadsTab);

        JPanel tabs = new JPanel(new GridLayout(1, 2));
        tabs.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER));
        tabs.add(requestsTab);
        tabs.add(payloadsTab);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.add(tabs, BorderLayout.NORTH);
        sidebar.add(content, BorderLayout.CENTER);
        return sidebar;
    }

    /** Tab đang chọn: gạch chân 2px màu accent; các tab còn lại để trống. */
    private void paintTabs(JToggleButton active, JToggleButton... inactive) {
        active.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, Palette.ACCENT));
        for (JToggleButton tab : inactive) {
            tab.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
        }
    }

    // ---------------------------------------------------------- results panel

    private JPanel buildResultsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(buildFilterBar(), BorderLayout.NORTH);
        panel.add(new JScrollPane(buildTable()), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFilterBar() {
        requestChip.setVisible(false);
        requestChip.setFont(requestChip.getFont().deriveFont(Font.PLAIN, 11f));
        requestChip.addActionListener(e -> {
            requestsPanel.clearFilterHighlight();
            onRequestSelected(null);
        });

        statusCombo.addActionListener(e -> {
            filter.statusClass = String.valueOf(statusCombo.getSelectedItem()).toLowerCase();
            applyFilter();
        });

        flagCombo.setToolTipText("Show only results with this flag");
        flagCombo.setMaximumSize(new Dimension(110, 24));
        flagCombo.addActionListener(e -> {
            filter.flag = flagFor(String.valueOf(flagCombo.getSelectedItem()));
            applyFilter();
        });

        uniqueLengthToggle.setToolTipText("Collapse duplicates: keep one result per distinct response length");
        uniqueLengthToggle.addActionListener(e -> {
            filter.uniqueLength = uniqueLengthToggle.isSelected();
            applyFilter();
        });

        presetCombo.setToolTipText("Show only results whose payload belongs to this preset set");
        presetCombo.setMaximumSize(new Dimension(180, 24));
        presetCombo.setPreferredSize(new Dimension(180, 24));
        presetCombo.addActionListener(e -> {
            if (syncingPresets) {
                return;
            }
            filter.preset = selectedPreset();
            applyFilter();
        });

        searchField.setToolTipText("Filter payloads...");
        searchField.setPreferredSize(new Dimension(200, 24));
        searchField.setMaximumSize(new Dimension(240, 24));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onSearch(); }
            @Override public void removeUpdate(DocumentEvent e) { onSearch(); }
            @Override public void changedUpdate(DocumentEvent e) { onSearch(); }
        });

        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)));
        bar.add(new JLabel("Request:"));
        bar.add(Box.createHorizontalStrut(6));
        bar.add(requestChip);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(new JLabel("Status:"));
        bar.add(Box.createHorizontalStrut(6));
        bar.add(statusCombo);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(new JLabel("Flag:"));
        bar.add(Box.createHorizontalStrut(6));
        bar.add(flagCombo);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(new JLabel("Preset:"));
        bar.add(Box.createHorizontalStrut(6));
        bar.add(presetCombo);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(searchField);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(uniqueLengthToggle);
        bar.add(Box.createHorizontalGlue());
        bar.add(countLabel);
        return bar;
    }

    private JTable buildTable() {
        table.setRowSorter(sorter);
        configureSorting();

        // "Unique length" dùng set dựng mới mỗi lần lọc; khi có row mới (streaming) hay cờ được
        // chấm lại, dựng lại filter (sau khi sorter xử lý xong) để set không bị "đầy" từ lần trước.
        tableModel.addTableModelListener(e -> {
            if (filter.uniqueLength) {
                SwingUtilities.invokeLater(this::applyFilter);
            }
        });
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        table.setRowHeight(Math.max(table.getRowHeight(), 24));
        table.setShowVerticalLines(false);
        table.setGridColor(Palette.LINE);
        table.getTableHeader().setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD));

        // cột reqKey chỉ dùng để lọc -> giấu khỏi view
        TableColumn hidden = table.getColumnModel().getColumn(ResultsTableModel.COL_REQ_KEY);
        hidden.setMinWidth(0);
        hidden.setMaxWidth(0);
        hidden.setPreferredWidth(0);

        column(ResultsTableModel.COL_INDEX, 44);
        column(ResultsTableModel.COL_REQ, 190);
        column(ResultsTableModel.COL_PARAM, 60);
        column(ResultsTableModel.COL_PAYLOAD, 190);
        column(ResultsTableModel.COL_STATUS, 62);
        column(ResultsTableModel.COL_LENGTH, 78);
        column(ResultsTableModel.COL_WORDS, 62);
        column(ResultsTableModel.COL_DIFF, 108);
        column(ResultsTableModel.COL_TIME, 74);
        column(ResultsTableModel.COL_FLAG, 84);
        installRenderers();

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelectedRow();
            }
        });
        return table;
    }

    private TableColumn column(int index, int width) {
        TableColumn c = table.getColumnModel().getColumn(index);
        c.setPreferredWidth(width);
        return c;
    }

    // -------------------------------------------------------------- sorting

    /**
     * Sort kiểu bảng của Burp: bấm tiêu đề cột để sắp xếp, giữ thứ tự bắn làm trạng thái gốc.
     * Kiểu dữ liệu từng cột đã khai ở {@link ResultsTableModel#getColumnClass} nên số sort theo
     * số (không phải theo chuỗi); ở đây chỉ chỉnh những cột cần thứ tự riêng.
     */
    private void configureSorting() {
        sorter.setSortable(ResultsTableModel.COL_REQ_KEY, false);   // cột ẩn, không có gì để sort
        // Cờ outlier chỉ chấm xong sau cả nhóm -> refreshFlags() bắn tableRowsUpdated. Nếu bật
        // sortsOnUpdates thì bảng sẽ tự nhảy chỗ ngay dưới tay người đang xem.
        sorter.setSortsOnUpdates(false);
        sorter.setComparator(ResultsTableModel.COL_REQ, String.CASE_INSENSITIVE_ORDER);
        sorter.setComparator(ResultsTableModel.COL_PARAM, String.CASE_INSENSITIVE_ORDER);
        sorter.setComparator(ResultsTableModel.COL_FLAG,
                Comparator.comparingInt((Flag f) -> flagRank(f)));
        table.setUpdateSelectionOnSort(true);
        table.getTableHeader().setToolTipText(
                "Click to sort: ascending -> descending -> original order");
    }

    /** Bấm cột Flag lần đầu (tăng dần) phải đẩy HIT/OUTLIER lên đầu, nên xếp theo độ đáng chú ý. */
    private static int flagRank(Flag flag) {
        return switch (flag) {
            case OOB -> 0;
            case HIT -> 1;
            case OUTLIER -> 2;
            case REFLECTED -> 3;
            case ERROR -> 4;
            case NONE -> 5;
        };
    }

    private SortOrder sortOrderOf(int modelColumn) {
        for (RowSorter.SortKey key : sorter.getSortKeys()) {
            if (key.getColumn() == modelColumn) {
                return key.getSortOrder();
            }
        }
        return SortOrder.UNSORTED;
    }

    /** Renderer màu cho các cột đặc thù; gọi lại sau khi theme của Burp chạy. */
    private void installRenderers() {
        JTableHeader header = table.getTableHeader();
        if (!(header.getDefaultRenderer() instanceof SortIndicatorHeader)) {
            header.setDefaultRenderer(new SortIndicatorHeader(header.getDefaultRenderer()));
        }
        table.getColumnModel().getColumn(ResultsTableModel.COL_INDEX)
                .setCellRenderer(new CellRenderers.Index());
        table.getColumnModel().getColumn(ResultsTableModel.COL_STATUS)
                .setCellRenderer(new CellRenderers.Status());
        table.getColumnModel().getColumn(ResultsTableModel.COL_LENGTH)
                .setCellRenderer(new CellRenderers.Number());
        table.getColumnModel().getColumn(ResultsTableModel.COL_WORDS)
                .setCellRenderer(new CellRenderers.Number());
        table.getColumnModel().getColumn(ResultsTableModel.COL_DIFF)
                .setCellRenderer(new CellRenderers.Diff());
        table.getColumnModel().getColumn(ResultsTableModel.COL_TIME)
                .setCellRenderer(new CellRenderers.Number());
        table.getColumnModel().getColumn(ResultsTableModel.COL_FLAG)
                .setCellRenderer(new CellRenderers.FlagTag());
    }

    // ------------------------------------------------------------- filtering

    private void onSearch() {
        filter.query = searchField.getText().trim();
        applyFilter();
    }

    private String selectedPreset() {
        Object selected = presetCombo.getSelectedItem();
        return selected == null ? ALL_PRESETS : String.valueOf(selected);
    }

    /** Nhãn trong ô Flag -> Flag enum; "All flags" (hoặc không khớp) -> null = không lọc. */
    private static Flag flagFor(String label) {
        return switch (label) {
            case "HIT" -> Flag.HIT;
            case "OUTLIER" -> Flag.OUTLIER;
            case "XSS?" -> Flag.REFLECTED;
            case "OOB" -> Flag.OOB;
            case "ERROR" -> Flag.ERROR;
            case "None" -> Flag.NONE;
            default -> null;
        };
    }

    /**
     * Biến một OOB template (chứa OOBHOST) thành regex khớp payload thật đã thay OOBHOST bằng
     * domain collaborator bất kỳ: mỗi đoạn tĩnh được quote, chỗ OOBHOST thành ".+".
     */
    private static Pattern oobTemplatePattern(String template) {
        String[] parts = template.split(Pattern.quote(OobSession.HOST), -1);
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append(".+");
            }
            regex.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    /**
     * Nạp lại danh sách preset cho ô lọc theo PayloadStore. Gọi lúc dựng tab và mỗi khi sidebar
     * đổi preset (import file, xoá preset, thêm/xoá payload) — preset đang lọc mà bị xoá thì
     * quay về "All presets"; đổi payload bên trong preset thì luật lọc được dựng lại cho khớp.
     */
    private void refreshPresetChoices() {
        String previous = filter.preset;
        List<String> names = payloadStore.groupNames();
        List<String> oob = payloadStore.oobGroupNames();
        List<String> all = new ArrayList<>(names);
        all.addAll(oob);

        syncingPresets = true;
        presetCombo.removeAllItems();
        presetCombo.addItem(ALL_PRESETS);
        names.forEach(presetCombo::addItem);
        oob.forEach(presetCombo::addItem);
        presetCombo.setSelectedItem(all.contains(previous) ? previous : ALL_PRESETS);
        syncingPresets = false;

        filter.preset = selectedPreset();
        applyFilter();
        syncOobToggleFromPresets();
    }

    /**
     * Bật preset OOB ở tab Payloads thì tự tích "Use Burp Collaborator" trong Settings; tắt hết
     * preset OOB thì bỏ tích lại (chỉ khi chính nó được bật tự động, không đụng lựa chọn thủ công).
     */
    private void syncOobToggleFromPresets() {
        boolean oobActive = !payloadStore.activeOobTemplates().isEmpty();
        if (oobActive && !oobToggle.isSelected()) {
            oobToggle.setSelected(true);
            oobAutoSet = true;
            onOobToggled();
            log("OOB preset enabled -> Burp Collaborator auto-enabled in Settings");
        } else if (!oobActive && oobToggle.isSelected() && oobAutoSet) {
            oobToggle.setSelected(false);
            oobAutoSet = false;
            onOobToggled();
            log("OOB preset disabled -> Burp Collaborator auto-disabled in Settings");
        }
    }

    private void onRequestSelected(String key) {
        filter.requestKey = key;
        if (key == null) {
            requestChip.setVisible(false);
        } else {
            requestChip.setText("x " + labelFor(key));
            requestChip.setVisible(true);
            showOriginalRequest(key);
        }
        applyFilter();
    }

    /** Click vào 1 request ở sidebar -> hiện request/response gốc (chưa fuzz) trong viewer. */
    private void showOriginalRequest(String key) {
        HttpRequestResponse rr = loaded.get(key);
        if (rr == null) {
            return;
        }
        currentService = rr.httpService();
        sendButton.setEnabled(true);
        organizerButton.setEnabled(true);
        requestEditor.setRequest(rr.request());
        responseEditor.setResponse(rr.response() != null
                ? rr.response() : HttpResponse.httpResponse(ByteArray.byteArray("")));
    }

    private String labelFor(String key) {
        return requestsPanel.entries().stream()
                .filter(e -> key.equals(e.key()))
                .map(RequestsPanel.Entry::lib)
                .findFirst()
                .orElse(key);
    }

    private void applyFilter() {
        sorter.setRowFilter(filter.toRowFilter());
        refreshStats();
        requestsPanel.refreshCounts();
    }

    private int countFor(String key) {
        if (key == null) {
            return tableModel.getRowCount();
        }
        int n = 0;
        for (FuzzResult r : tableModel.rows()) {
            if (key.equals(r.requestKey())) {
                n++;
            }
        }
        return n;
    }

    /** Thống kê tính trên các dòng đang hiển thị (sau khi lọc). */
    private void refreshStats() {
        int visible = sorter.getViewRowCount();
        int hits = 0;
        int outliers = 0;
        int errors = 0;
        int reflected = 0;
        int oob = 0;
        long totalTime = 0;
        for (int view = 0; view < visible; view++) {
            FuzzResult r = tableModel.rowAt(table.convertRowIndexToModel(view));
            switch (r.flag()) {
                case HIT -> hits++;
                case OUTLIER -> outliers++;
                case ERROR -> errors++;
                default -> { }
            }
            if (r.isReflected()) {
                reflected++;
            }
            if (r.isOob()) {
                oob++;
            }
            totalTime += r.timeMs();
        }
        long avg = visible == 0 ? 0 : totalTime / visible;
        statsBar.update(visible, hits, outliers, reflected, oob, errors, avg);
        countLabel.setText(visible + " results");
    }

    // ------------------------------------------------------------- behaviours

    /** Gọi từ context menu (đảm bảo chạy trên EDT). */
    public void addRequests(List<HttpRequestResponse> items) {
        SwingUtilities.invokeLater(() -> {
            for (HttpRequestResponse rr : items) {
                String key = "req" + (requestCounter++);
                loaded.put(key, rr);
                RequestParts parts = RequestParts.parse(rr.request().toString());
                List<String> paramNames = new ParamExtractor()
                        .extract(parts)
                        .stream().map(p -> p.name()).distinct().toList();
                requestsPanel.addEntry(new RequestsPanel.Entry(
                        key, rr.request().method(), hostOf(rr), rr.request().path(), paramNames));
            }
            payloadPanel.refreshTotals();
            requestsPanel.refreshCounts();
            paramLibraryPanel.refreshRequests();   // param vào kho do người dùng chọn, không tự gom
            refreshInjectTargets();
            scheduleProjectSave();
        });
    }

    /**
     * Nạp 1 request kèm vùng bôi đen [start, end) trong raw request — chỉ fuzz đúng đoạn đó.
     * Gọi từ menu "Send to ParamStorm (fuzz selection)".
     */
    public void addSelectionRequest(SendToContextMenu.Selection sel) {
        SwingUtilities.invokeLater(() -> {
            HttpRequestResponse rr = sel.requestResponse();
            String raw = rr.request().toString();
            int start = Math.max(0, Math.min(sel.start(), raw.length()));
            int end = Math.max(start, Math.min(sel.end(), raw.length()));
            if (end <= start) {
                return;
            }
            String selectedText = raw.substring(start, end);
            String key = "req" + (requestCounter++);
            loaded.put(key, rr);
            PayloadEncoding enc = PayloadEncoding.detect(raw, start);   // auto by position
            selectionPoints.put(key, FuzzPoint.selection(start, end, selectedText, enc));

            // Hiện rõ đây là vùng chọn: tên "[sel]" + preview đoạn đang bôi đen làm "param".
            String preview = selectedText.length() > 24 ? selectedText.substring(0, 24) + "..." : selectedText;
            requestsPanel.addEntry(new RequestsPanel.Entry(
                    key, rr.request().method(), "[sel] " + hostOf(rr), rr.request().path(),
                    List.of(preview.isBlank() ? "<selection>" : preview)));
            payloadPanel.refreshTotals();
            requestsPanel.refreshCounts();
            refreshInjectTargets();
            scheduleProjectSave();
        });
    }

    /** Mục Settings (nav): cấu hình Threads (concurrency), Rate limit (req/s) và OOB. */
    private JPanel buildSettingsCard() {
        threadSpinner.setPreferredSize(new Dimension(80, 26));
        rateSpinner.setPreferredSize(new Dimension(80, 26));
        latencySpinner.setPreferredSize(new Dimension(80, 26));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 8, 6, 8);
        g.anchor = GridBagConstraints.WEST;

        JLabel estimate = new JLabel();
        estimate.setFont(estimate.getFont().deriveFont(Font.BOLD));

        // Row 0: concurrent requests (manual)
        g.gridx = 0; g.gridy = 0;
        form.add(new JLabel("Maximum concurrent requests:"), g);
        g.gridx = 1;
        form.add(threadSpinner, g);

        // Row 1: unlimited toggle
        g.gridx = 0; g.gridy = 1; g.gridwidth = 2;
        form.add(unlimitedToggle, g);
        g.gridwidth = 1;

        // Row 2: rate (manual) + quick presets
        g.gridx = 0; g.gridy = 2;
        form.add(new JLabel("Rate limit (requests / second):"), g);
        g.gridx = 1;
        form.add(rateSpinner, g);

        g.gridx = 1; g.gridy = 3;
        JPanel presets = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        for (int preset : new int[]{10, 15, 20, 30, 50}) {
            JButton b = new JButton(String.valueOf(preset));
            b.setMargin(new Insets(2, 8, 2, 8));
            b.addActionListener(e -> {
                unlimitedToggle.setSelected(false);
                rateSpinner.setValue(preset);
            });
            presets.add(b);
        }
        form.add(presets, g);

        // Row 4: assumed response time (only used for the estimate)
        g.gridx = 0; g.gridy = 4;
        form.add(new JLabel("Assumed response time (ms):"), g);
        g.gridx = 1;
        form.add(latencySpinner, g);

        // Row 5: estimated throughput
        g.gridx = 0; g.gridy = 5; g.gridwidth = 2;
        form.add(estimate, g);

        JLabel hint = new JLabel("Actual speed is capped by both concurrency and the rate limit.");
        hint.setForeground(Palette.MUTE);
        hint.setFont(hint.getFont().deriveFont(Font.ITALIC, 11f));
        g.gridy = 6;
        form.add(hint, g);

        // Out-of-band (Burp Collaborator)
        g.gridy = 7;
        form.add(new JSeparator(), g);
        g.gridy = 8;
        oobToggle.setToolTipText("Also send OOB payloads with a unique Collaborator domain and"
                + " poll for callbacks (blind SSRF / RCE / Log4Shell / XXE). Needs Burp Pro.");
        form.add(oobToggle, g);
        JLabel oobHint = new JLabel("Adds SSRF/JNDI/DNS payloads per parameter; results flagged OOB on a callback.");
        oobHint.setForeground(Palette.MUTE);
        oobHint.setFont(oobHint.getFont().deriveFont(Font.ITALIC, 11f));
        g.gridy = 9;
        form.add(oobHint, g);

        // live estimate wiring (gắn một lần, panel sống suốt phiên)
        Runnable recompute = () -> {
            rateSpinner.setEnabled(!unlimitedToggle.isSelected());
            estimate.setText("Estimated throughput: ~" + estimatedThroughput() + " req/s");
        };
        javax.swing.event.ChangeListener cl = e -> recompute.run();
        threadSpinner.addChangeListener(cl);
        rateSpinner.addChangeListener(cl);
        latencySpinner.addChangeListener(cl);
        unlimitedToggle.addActionListener(e -> recompute.run());
        recompute.run();

        JLabel header = new JLabel("Settings");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 14f));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));

        JPanel wrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        wrap.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 12));
        wrap.add(form);

        JPanel card = new JPanel(new BorderLayout());
        card.add(header, BorderLayout.NORTH);
        card.add(wrap, BorderLayout.CENTER);
        return card;
    }

    /** Create the engine using the threads + rate the user set in Settings. */
    private FuzzEngine newEngine() {
        return new FuzzEngine(api, (int) threadSpinner.getValue(), selectedRate());
    }

    /** Rate cap in req/s; 0 (unlimited) when the Unlimited box is ticked. */
    private double selectedRate() {
        return unlimitedToggle.isSelected() ? 0 : ((Number) rateSpinner.getValue()).doubleValue();
    }

    /**
     * Estimated requests/second from the current settings. Throughput is limited by both
     * concurrency ÷ response-time and the rate cap, so we take the smaller of the two.
     */
    private long estimatedThroughput() {
        int threads = (int) threadSpinner.getValue();
        double latencyMs = ((Number) latencySpinner.getValue()).doubleValue();
        double byConcurrency = latencyMs > 0 ? threads * 1000.0 / latencyMs : threads;
        double effective = unlimitedToggle.isSelected()
                ? byConcurrency
                : Math.min(selectedRate(), byConcurrency);
        return Math.round(effective);
    }

    /** Cập nhật nhãn tốc độ thực đo được (req/s) từ lúc bắt đầu phiên. */
    private void showLiveRate(int done) {
        long elapsed = System.currentTimeMillis() - fuzzStartMs;
        double rps = elapsed > 0 ? done * 1000.0 / elapsed : 0;
        SwingUtilities.invokeLater(() -> rateLabel.setText(String.format("%.1f req/s", rps)));
    }

    /** Điểm fuzz thủ công của 1 request (vùng bôi đen), hoặc rỗng nếu request đó fuzz param bình thường. */
    private List<FuzzPoint> manualPointsFor(String key) {
        FuzzPoint point = selectionPoints.get(key);
        return point == null ? List.of() : List.of(point);
    }

    // -------------------------------------------------- Intruder-style §markers§

    private void setEditorText(String text) {
        requestEditor.setRequest(currentService != null
                ? HttpRequest.httpRequest(currentService, ByteArray.byteArray(text))
                : HttpRequest.httpRequest(text));
    }

    /** Bọc đoạn đang bôi đen trong editor bằng cặp §...§. Bấm nhiều lần để đánh nhiều vị trí. */
    private void addMarker() {
        Range sel = requestEditor.selection().map(s -> s.offsets()).orElse(null);
        if (sel == null || sel.endIndexExclusive() <= sel.startIndexInclusive()) {
            JOptionPane.showMessageDialog(root, "Select a span in the request first.",
                    "ParamStorm", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String text = requestEditor.getRequest().toString();
        setEditorText(MarkerParser.wrap(text, sel.startIndexInclusive(), sel.endIndexExclusive()));
    }

    private void clearMarkers() {
        setEditorText(MarkerParser.stripMarkers(requestEditor.getRequest().toString()));
    }

    /** Encoding chosen in the combo; null means "Auto" (detect by position). */
    private PayloadEncoding selectedEncoding() {
        String v = String.valueOf(encodingCombo.getSelectedItem());
        return switch (v) {
            case "Raw" -> PayloadEncoding.RAW;
            case "Query" -> PayloadEncoding.QUERY;
            case "Form" -> PayloadEncoding.FORM;
            case "JSON" -> PayloadEncoding.JSON;
            case "XML" -> PayloadEncoding.XML;
            default -> null;   // Auto
        };
    }

    /** Fuzz đúng các vị trí §...§ trong editor (sniper: mỗi lần chỉ thay 1 vị trí). */
    private void fuzzMarkers() {
        if (currentService == null) {
            JOptionPane.showMessageDialog(root,
                    "Select a request first (click a result row, or send a request to ParamStorm and open it).",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        MarkerParser.Marked marked = MarkerParser.parse(requestEditor.getRequest().toString());
        if (marked.ranges().isEmpty()) {
            JOptionPane.showMessageDialog(root,
                    "No §...§ positions yet. Select a span and click Add §.",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        List<String> payloads = payloadPanel.activePayloads();
        if (payloads.isEmpty()) {
            JOptionPane.showMessageDialog(root, "No payloads selected in the Payloads tab.",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String cleanRaw = marked.clean();
        PayloadEncoding chosen = selectedEncoding();   // null = Auto (detect per position)
        List<FuzzPoint> points = new ArrayList<>();
        for (int[] r : marked.ranges()) {
            PayloadEncoding enc = chosen != null ? chosen : PayloadEncoding.detect(cleanRaw, r[0]);
            points.add(FuzzPoint.selection(r[0], r[1], cleanRaw.substring(r[0], r[1]), enc));
        }
        HttpService service = currentService;
        String key = "mark" + (requestCounter++);
        HttpRequestResponse base = HttpRequestResponse.httpRequestResponse(
                HttpRequest.httpRequest(service, ByteArray.byteArray(cleanRaw)), null);
        loaded.put(key, base);
        requestsPanel.addEntry(new RequestsPanel.Entry(key, base.request().method(),
                "[" + marked.ranges().size() + " pos] " + service.host(), base.request().path(),
                List.of("§positions§")));
        requestsPanel.refreshCounts();

        runManual(key, cleanRaw, service, payloads, points);
    }

    /** Chạy engine cho đúng 1 request với các điểm thủ công (dùng cho Fuzz § positions). */
    private void runManual(String key, String raw, HttpService service,
                           List<String> payloads, List<FuzzPoint> points) {
        FuzzEngine engine = newEngine();
        runningEngine = engine;
        OobSession oob = activeOob();
        startButton.setEnabled(false);
        cancelButton.setEnabled(true);
        progress.setValue(0);
        fuzzStartMs = System.currentTimeMillis();

        new Thread(() -> {
            int total = Math.max(FuzzEngine.variantCount(raw, payloads, Set.of(), points), 1);
            int[] done = {0};
            engine.run(key, raw, service, payloads, Set.of(), points, oob,
                    result -> SwingUtilities.invokeLater(() -> {
                        tableModel.add(result);
                        refreshStats();
                    }),
                    (d, t) -> {
                        int pct = (int) (100.0 * (++done[0]) / total);
                        SwingUtilities.invokeLater(() -> progress.setValue(Math.min(pct, 100)));
                        showLiveRate(done[0]);
                    });
            SwingUtilities.invokeLater(() -> {
                tableModel.refreshFlags();
                refreshStats();
                requestsPanel.refreshCounts();
            });
            boolean cancelled = engine.isCancelled();
            runningEngine = null;
            SwingUtilities.invokeLater(() -> {
                progress.setValue(cancelled ? progress.getValue() : 100);
                startButton.setEnabled(true);
                cancelButton.setEnabled(false);
                if (oob != null) {
                    startOobPolling(oob);
                }
            });
        }, "paramstorm-markers").start();
    }

    /** Create the Collaborator client once; null (and unticks the toggle) if unavailable. */
    private OobSession ensureOobSession() {
        if (oobSession == null) {
            try {
                oobSession = new OobSession(api.collaborator().createClient());
            } catch (RuntimeException ex) {
                logError("Burp Collaborator unavailable: " + ex.getMessage());
                JOptionPane.showMessageDialog(root,
                        "Burp Collaborator is not available: " + ex.getMessage()
                                + "\nNeeds Burp Pro with a reachable Collaborator server.",
                        "ParamStorm", JOptionPane.WARNING_MESSAGE);
                oobToggle.setSelected(false);
                return null;
            }
        }
        return oobSession;
    }

    /** OOB session for a run (null if the toggle is off); refreshes templates from enabled presets. */
    private OobSession activeOob() {
        if (!oobToggle.isSelected()) {
            return null;
        }
        OobSession s = ensureOobSession();
        if (s != null) {
            s.setTemplates(payloadStore.activeOobTemplates());
        }
        return s;
    }

    /** On toggling OOB on: show a real collaborator domain in the OOB payload previews. */
    private void onOobToggled() {
        if (oobToggle.isSelected()) {
            OobSession s = ensureOobSession();
            payloadPanel.setOobDisplayHost(s != null ? s.sampleDomain() : null);
        } else {
            payloadPanel.setOobDisplayHost(null);
        }
    }

    /** Poll the collaborator for ~60s after a run; mark OOB hits and refresh the table. */
    private void startOobPolling(OobSession oob) {
        new Thread(() -> {
            for (int i = 0; i < 12; i++) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                List<OobSession.Confirmation> hits = oob.poll();
                if (!hits.isEmpty()) {
                    log("OOB: " + hits.size() + " Collaborator interaction(s) received!");
                    for (OobSession.Confirmation c : hits) {
                        FuzzResult r = c.result();
                        log("  [" + c.type() + "] param=" + r.point().name()
                                + "  payload=" + r.payload() + "  via " + c.domain());
                    }
                    SwingUtilities.invokeLater(() -> {
                        tableModel.refreshFlags();
                        refreshStats();
                    });
                }
            }
        }, "paramstorm-oob-poll").start();
    }

    /** Called when a request card's ✕ is clicked: drop its data and results. */
    private void onRequestRemoved(String key) {
        loaded.remove(key);
        selectionPoints.remove(key);
        tableModel.removeByRequestKey(key);
        payloadPanel.refreshTotals();
        refreshInjectTargets();
        refreshStats();
        scheduleProjectSave();
    }

    private static String hostOf(HttpRequestResponse rr) {
        String path = rr.request().path();
        int slash = path.lastIndexOf('/');
        String tail = slash >= 0 && slash < path.length() - 1 ? path.substring(slash + 1) : path;
        return tail.isEmpty() ? rr.request().httpService().host() : tail;
    }

    private void clearResults() {
        tableModel.clear();
        progress.setValue(0);
        requestEditor.setRequest(HttpRequest.httpRequest(""));
        responseEditor.setResponse(HttpResponse.httpResponse(ByteArray.byteArray("")));
        currentService = null;
        sendButton.setEnabled(false);
        organizerButton.setEnabled(false);
        refreshStats();
        requestsPanel.refreshCounts();
    }

    private void showSelectedRow() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return;
        }
        FuzzResult r = tableModel.rowAt(table.convertRowIndexToModel(viewRow));
        HttpRequestResponse origin = loaded.get(r.requestKey());
        if (origin != null) {
            currentService = origin.httpService();
            sendButton.setEnabled(true);
            organizerButton.setEnabled(true);
        }
        requestEditor.setRequest(HttpRequest.httpRequest(r.rawRequest()));
        responseEditor.setResponse(HttpResponse.httpResponse(ByteArray.byteArray(r.rawResponse())));

        // Highlight the payload in both editors (Burp highlights search matches) for quick spotting.
        String needle = r.payload() == null ? "" : r.payload();
        requestEditor.setSearchExpression(needle);
        responseEditor.setSearchExpression(needle);
    }

    /** Gửi thủ công nội dung đang có trong request editor (đã sửa hoặc chưa), kiểu Repeater. */
    private void sendManually() {
        if (currentService == null) {
            return;
        }
        HttpRequest edited;
        try {
            edited = requestEditor.getRequest().withService(currentService);
        } catch (RuntimeException ex) {
            logError("Invalid request: " + ex.getMessage());
            JOptionPane.showMessageDialog(root, "Invalid request: " + ex.getMessage(),
                    "ParamStorm", JOptionPane.ERROR_MESSAGE);
            return;
        }
        sendButton.setEnabled(false);
        sendButton.setText("Sending...");
        new Thread(() -> {
            HttpRequestResponse result = api.http().sendRequest(edited);
            SwingUtilities.invokeLater(() -> {
                responseEditor.setResponse(result.response() != null
                        ? result.response() : HttpResponse.httpResponse(ByteArray.byteArray("")));
                sendButton.setEnabled(true);
                sendButton.setText("Send");
            });
        }, "paramstorm-manual-send").start();
    }

    /** Ctrl+Space bắn request kiểu Repeater, chỉ kích hoạt khi focus đang ở trong khung request/response. */
    private void bindSendShortcut(JComponent scope) {
        KeyStroke keyStroke = KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK);
        scope.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(keyStroke, "paramstorm.send");
        scope.getActionMap().put("paramstorm.send", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendManually();
            }
        });
    }

    /** Gói request + response đang xem thành 1 cặp rồi gửi sang Organizer (khác Ctrl+O mặc định của
     * editor Burp, vì editor request/response ở đây là 2 component tách rời nên Ctrl+O chỉ gửi được request). */
    private void sendToOrganizer() {
        if (currentService == null) {
            return;
        }
        HttpRequest request = requestEditor.getRequest().withService(currentService);
        HttpResponse response = responseEditor.getResponse();
        HttpRequestResponse pair = (response == null || response.toByteArray().length() == 0)
                ? HttpRequestResponse.httpRequestResponse(request, null)
                : HttpRequestResponse.httpRequestResponse(request, response);
        api.organizer().sendToOrganizer(pair);
    }

    /** Vị trí param được phép đưa vào kho (tầng ứng dụng; bỏ header/selection). */
    private static boolean isStoreLocation(ParamLocation loc) {
        return loc == ParamLocation.QUERY
                || loc == ParamLocation.FORM_BODY
                || loc == ParamLocation.JSON_BODY
                || loc == ParamLocation.MULTIPART_FIELD;
    }

    /** Gom toàn bộ param từ mọi request đang nạp (nút "All loaded" ở mục Param Store). */
    private void collectParamsFromLoaded() {
        for (HttpRequestResponse rr : loaded.values()) {
            paramLibrary.collectFrom(RequestParts.parse(rr.request().toString()));
        }
        paramLibraryPanel.rebuild();
        scheduleProjectSave();
        log("Params: library has " + paramLibrary.size() + " param(s) from "
                + loaded.size() + " loaded request(s)");
    }

    // ------------------------------------------------------------- project management

    /** Mục Project (nav): chọn/đổi/ xoá project + Export/Import. Mỗi project giữ requests + params. */
    private JPanel buildProjectCard() {
        JLabel title = new JLabel("Project");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));

        projectCombo.setMaximumSize(new Dimension(280, 28));
        projectCombo.setPreferredSize(new Dimension(240, 28));
        projectCombo.setToolTipText("Active project - switching loads its requests and params");
        projectCombo.addActionListener(e -> {
            if (syncingProjectCombo) {
                return;
            }
            int i = projectCombo.getSelectedIndex();
            if (i < 0 || i >= projectIds.size()) {
                return;
            }
            String id = projectIds.get(i);
            if (id.equals(projectStore.activeId())) {
                return;
            }
            saveActiveNow();
            projectStore.setActive(id);
            applyProject(projectStore.active());
            refreshProjectSummary();
        });

        AccentButton newBtn = new AccentButton("New", false);
        newBtn.addActionListener(e -> newProject());
        AccentButton renameBtn = new AccentButton("Rename", false);
        renameBtn.addActionListener(e -> renameProject());
        AccentButton deleteBtn = new AccentButton("Delete", false);
        deleteBtn.addActionListener(e -> deleteProject());
        AccentButton exportBtn = new AccentButton("Export...", true);
        exportBtn.addActionListener(e -> exportProject());
        AccentButton importBtn = new AccentButton("Import...", false);
        importBtn.addActionListener(e -> importProject());

        JPanel pick = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pick.setOpaque(false);
        JLabel active = new JLabel("Active:");
        active.setForeground(Palette.DIM);
        pick.add(active);
        pick.add(projectCombo);
        pick.add(newBtn);
        pick.add(renameBtn);
        pick.add(deleteBtn);

        JPanel io = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        io.setOpaque(false);
        io.add(exportBtn);
        io.add(importBtn);

        projectSummary.setFont(projectSummary.getFont().deriveFont(Font.BOLD, 12f));
        projectSaved.setForeground(Palette.MUTE);
        projectSaved.setFont(projectSaved.getFont().deriveFont(Font.PLAIN, 11f));

        JTextArea hint = new JTextArea("Requests (from Send to ParamStorm) and the Param Store are saved per project, "
                + "and persist across reloads. Export writes a .json you can share; Import opens it as a new project.");
        hint.setEditable(false);
        hint.setFocusable(false);
        hint.setOpaque(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setBorder(null);
        hint.setForeground(Palette.MUTE);
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 11f));
        hint.setMaximumSize(new Dimension(620, Integer.MAX_VALUE));

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        form.setOpaque(false);
        for (JComponent c : new JComponent[]{title, pick, io, projectSummary, projectSaved, hint}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        form.add(title);
        form.add(Box.createVerticalStrut(14));
        form.add(pick);
        form.add(Box.createVerticalStrut(10));
        form.add(io);
        form.add(Box.createVerticalStrut(16));
        form.add(projectSummary);
        form.add(Box.createVerticalStrut(2));
        form.add(projectSaved);
        form.add(Box.createVerticalStrut(14));
        form.add(hint);

        JPanel card = new JPanel(new BorderLayout());
        card.add(form, BorderLayout.NORTH);
        return card;
    }

    private void newProject() {
        String name = JOptionPane.showInputDialog(root, "New project name:", "New project",
                JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.isBlank()) {
            saveActiveNow();
            Project p = projectStore.create(name.trim());
            applyProject(p);
            refreshProjectBar();
            log("Project: created \"" + p.name() + "\"");
        }
    }

    private void renameProject() {
        Project a = projectStore.active();
        if (a == null) {
            return;
        }
        String name = JOptionPane.showInputDialog(root, "Rename project:", a.name());
        if (name != null && !name.isBlank()) {
            projectStore.rename(a.id(), name.trim());
            refreshProjectBar();
        }
    }

    private void deleteProject() {
        Project a = projectStore.active();
        if (a == null) {
            return;
        }
        int ok = JOptionPane.showConfirmDialog(root,
                "Delete project \"" + a.name() + "\"?\nIts saved requests and params will be removed.",
                "Delete project", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok == JOptionPane.OK_OPTION) {
            projectStore.delete(a.id());
            applyProject(projectStore.active());
            refreshProjectBar();
            log("Project: deleted \"" + a.name() + "\"");
        }
    }

    private void exportProject() {
        saveActiveNow();
        Project a = projectStore.active();
        if (a == null) {
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(safeFileName(a.name()) + ".paramstorm.json"));
        if (fc.showSaveDialog(root) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Files.writeString(fc.getSelectedFile().toPath(),
                    projectStore.exportJson(a.id()), StandardCharsets.UTF_8);
            log("Project: exported \"" + a.name() + "\" to " + fc.getSelectedFile());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(root, "Could not write file:\n" + ex.getMessage(),
                    "Export failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void importProject() {
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(root) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            String text = Files.readString(fc.getSelectedFile().toPath(), StandardCharsets.UTF_8);
            Project incoming = ProjectCodec.fromJson(text);
            saveActiveNow();
            Project added = projectStore.importProject(incoming);
            projectStore.setActive(added.id());
            applyProject(added);
            refreshProjectBar();
            log("Project: imported \"" + added.name() + "\" ("
                    + added.requests().size() + " req, " + added.params().size() + " param)");
        } catch (RuntimeException | IOException ex) {
            JOptionPane.showMessageDialog(root, "Not a valid ParamStorm project file.",
                    "Import failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Nạp lại combo project + tóm tắt. */
    private void refreshProjectBar() {
        if (projectStore == null) {
            return;
        }
        syncingProjectCombo = true;
        projectIds.clear();
        projectCombo.removeAllItems();
        for (Project p : projectStore.list()) {
            projectIds.add(p.id());
            projectCombo.addItem(p.name());
        }
        int idx = projectIds.indexOf(projectStore.activeId());
        if (idx >= 0) {
            projectCombo.setSelectedIndex(idx);
        }
        syncingProjectCombo = false;
        refreshProjectSummary();
    }

    private void refreshProjectSummary() {
        if (projectStore == null) {
            return;
        }
        Project a = projectStore.active();
        if (a == null) {
            return;
        }
        projectSummary.setText(loaded.size() + " requests \u00b7 " + paramLibrary.size() + " params");
        projectSaved.setText("Saved " + new java.text.SimpleDateFormat("HH:mm:ss")
                .format(new java.util.Date(a.updatedAt())));
    }

    /** Lưu snapshot hiện tại vào project đang active (debounce qua {@link #scheduleProjectSave()}). */
    private void saveActiveNow() {
        if (applyingProject || projectStore == null) {
            return;
        }
        Project a = projectStore.active();
        if (a == null) {
            return;
        }
        projectStore.save(captureActiveProject(a.id(), a.name(), a.createdAt()));
        refreshProjectSummary();
    }

    private void scheduleProjectSave() {
        if (applyingProject || projectStore == null) {
            return;
        }
        if (projectSaveTimer == null) {
            projectSaveTimer = new Timer(500, e -> saveActiveNow());
            projectSaveTimer.setRepeats(false);
        }
        projectSaveTimer.restart();
    }

    /** Dựng {@link Project} từ trạng thái hiện tại: loaded requests + include/chọn param + kho param. */
    private Project captureActiveProject(String id, String name, long createdAt) {
        List<Project.Req> reqs = new ArrayList<>();
        for (Map.Entry<String, HttpRequestResponse> e : loaded.entrySet()) {
            String key = e.getKey();
            HttpRequestResponse rr = e.getValue();
            HttpService svc = rr.httpService();
            if (svc == null) {
                continue;
            }
            String reqB64 = Base64.getEncoder().encodeToString(rr.request().toByteArray().getBytes());
            String respB64 = rr.response() == null ? null
                    : Base64.getEncoder().encodeToString(rr.response().toByteArray().getBytes());
            reqs.add(new Project.Req(key, svc.host(), svc.port(), svc.secure(),
                    rr.request().method(), rr.request().path(), reqB64, respB64,
                    requestsPanel.isIncluded(key), new ArrayList<>(requestsPanel.selectedParamsFor(key))));
        }
        List<Project.Param> params = new ArrayList<>();
        for (ParamLibrary.Entry en : paramLibrary.entries()) {
            List<String> locs = new ArrayList<>();
            for (ParamLocation l : en.locations()) {
                locs.add(l.name());
            }
            params.add(new Project.Param(en.name(), en.sampleValue(), locs, en.isEnabled(), en.seenCount()));
        }
        return new Project(id, name, createdAt, System.currentTimeMillis(), reqs, params);
    }

    /** Clear sạch rồi dựng lại UI/dữ liệu từ 1 project (dùng khi switch / import / startup). */
    private void applyProject(Project p) {
        applyingProject = true;
        try {
            loaded.clear();
            selectionPoints.clear();
            requestsPanel.clearAll();
            paramLibrary.clear();
            tableModel.clear();
            requestEditor.setRequest(HttpRequest.httpRequest(""));
            responseEditor.setResponse(HttpResponse.httpResponse(ByteArray.byteArray("")));
            currentService = null;
            sendButton.setEnabled(false);
            organizerButton.setEnabled(false);

            if (p != null) {
                int maxIdx = -1;
                for (Project.Req r : p.requests()) {
                    try {
                        HttpService svc = HttpService.httpService(r.host(), r.port(), r.secure());
                        HttpRequest request = HttpRequest.httpRequest(svc,
                                ByteArray.byteArray(Base64.getDecoder().decode(r.rawRequestB64())));
                        HttpResponse response = null;
                        if (r.rawResponseB64() != null && !r.rawResponseB64().isBlank()) {
                            response = HttpResponse.httpResponse(
                                    ByteArray.byteArray(Base64.getDecoder().decode(r.rawResponseB64())));
                        }
                        HttpRequestResponse rr = HttpRequestResponse.httpRequestResponse(request, response);
                        loaded.put(r.key(), rr);
                        List<String> paramNames = new ParamExtractor()
                                .extract(RequestParts.parse(request.toString()))
                                .stream().map(fp -> fp.name()).distinct().toList();
                        requestsPanel.addEntry(new RequestsPanel.Entry(r.key(), request.method(),
                                hostOf(rr), request.path(), paramNames), r.included(), r.selectedParams());
                        maxIdx = Math.max(maxIdx, indexOfKey(r.key()));
                    } catch (RuntimeException ex) {
                        log("Project: skipped a request that could not be rebuilt");
                    }
                }
                requestCounter = Math.max(requestCounter, maxIdx + 1);

                for (Project.Param pm : p.params()) {
                    List<ParamLocation> locs = new ArrayList<>();
                    for (String s : pm.locations()) {
                        ParamLocation l = parseLocation(s);
                        if (l != null) {
                            locs.add(l);
                        }
                    }
                    paramLibrary.restore(pm.name(), pm.value(), locs, pm.enabled(), pm.seenCount());
                }
            }

            payloadPanel.refreshTotals();
            requestsPanel.refreshCounts();
            paramLibraryPanel.rebuild();
            refreshInjectTargets();
            refreshStats();
        } finally {
            applyingProject = false;
        }
    }

    /** "req12" -> 12; không khớp -> -1 (để tính lại requestCounter tránh trùng key). */
    private static int indexOfKey(String key) {
        if (key != null && key.startsWith("req")) {
            try {
                return Integer.parseInt(key.substring(3));
            } catch (NumberFormatException ignore) {
                return -1;
            }
        }
        return -1;
    }

    private static ParamLocation parseLocation(String s) {
        try {
            return ParamLocation.valueOf(s);
        } catch (IllegalArgumentException | NullPointerException ex) {
            return null;
        }
    }

    private static String safeFileName(String name) {
        String s = name == null ? "project" : name.trim().replaceAll("[^A-Za-z0-9._-]+", "_");
        return s.isBlank() ? "project" : s;
    }

    private void startFuzz() {
        // Auto-recognize: if the editor has §...§ markers, fuzz those exact positions instead.
        if (currentService != null
                && MarkerParser.hasMarkers(requestEditor.getRequest().toString())) {
            fuzzMarkers();
            return;
        }

        List<RequestsPanel.Entry> selected = requestsPanel.includedEntries();
        List<String> payloads = payloadPanel.activePayloads();
        OobSession oob = activeOob();   // null unless Collaborator OOB is enabled

        // Báo rõ lý do thay vì im lặng không chạy.
        if (selected.isEmpty()) {
            JOptionPane.showMessageDialog(root,
                    "No request to fuzz.\n"
                            + "Right-click a request > Extensions > Send to ParamStorm, then tick it\n"
                            + "in the Requests tab (and leave the checkbox on).",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (payloads.isEmpty() && oob == null) {
            JOptionPane.showMessageDialog(root,
                    "No payloads to send.\n"
                            + "Enable at least one preset in the Payloads tab,\n"
                            + "or turn on Burp Collaborator OOB testing in Settings.",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        // Request không bóc được param nào (query/form-body/multipart/JSON) thì bỏ qua — báo trước cho rõ.
        long skipped = selected.stream().filter(e -> e.fuzzPoints() == 0).count();
        if (skipped == selected.size()) {
            JOptionPane.showMessageDialog(root,
                    "No selected request has a fuzzable param.\n"
                            + "Supported: query string, form-urlencoded body, multipart, JSON body,\n"
                            + "and common attack headers (Host, Referer, X-Forwarded-*, ...).",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (skipped > 0) {
            log("skipped " + skipped + " selected request(s) with no fuzzable param");
        }

        startButton.setEnabled(false);
        startButton.setText("Fuzzing...");
        cancelButton.setEnabled(true);
        progress.setValue(0);
        fuzzStartMs = System.currentTimeMillis();
        log("Start fuzz: " + selected.size() + " request(s), " + payloads.size()
                + " payload(s)" + (oob != null ? " + OOB" : ""));

        new Thread(() -> {
            boolean cancelled = false;
            try {
                FuzzEngine engine = newEngine();
                runningEngine = engine;
                int totalAll = 0;
                for (RequestsPanel.Entry entry : selected) {
                    HttpRequestResponse rr = loaded.get(entry.key());
                    Set<String> paramFilter = requestsPanel.selectedParamsFor(entry.key());
                    totalAll += FuzzEngine.variantCount(rr.request().toString(), payloads, paramFilter,
                            manualPointsFor(entry.key()));
                }
                int overallTotal = Math.max(totalAll, 1);
                int[] overallDone = {0};

                for (RequestsPanel.Entry entry : selected) {
                    if (engine.isCancelled()) {
                        break;
                    }
                    HttpRequestResponse rr = loaded.get(entry.key());
                    Set<String> paramFilter = requestsPanel.selectedParamsFor(entry.key());
                    engine.run(entry.key(), rr.request().toString(), rr.httpService(), payloads, paramFilter,
                            manualPointsFor(entry.key()), oob,
                            result -> SwingUtilities.invokeLater(() -> {
                                tableModel.add(result);
                                refreshStats();
                            }),
                            (done, total) -> {
                                int pct = (int) (100.0 * (++overallDone[0]) / overallTotal);
                                SwingUtilities.invokeLater(() -> progress.setValue(Math.min(pct, 100)));
                                showLiveRate(overallDone[0]);
                            });
                    // outlier chỉ chấm xong sau cả nhóm -> vẽ lại cờ
                    SwingUtilities.invokeLater(() -> {
                        tableModel.refreshFlags();
                        refreshStats();
                        requestsPanel.refreshCounts();
                    });
                }
                cancelled = engine.isCancelled();
                log(cancelled ? "Fuzz cancelled." : "Fuzz finished: " + overallDone[0] + " request(s) sent.");
            } catch (RuntimeException ex) {
                logError("Fuzz crashed: " + ex);
            } finally {
                runningEngine = null;
                boolean wasCancelled = cancelled;
                SwingUtilities.invokeLater(() -> {
                    progress.setValue(wasCancelled ? progress.getValue() : 100);
                    startButton.setEnabled(true);
                    startButton.setText("Start Fuzz");
                    cancelButton.setEnabled(false);
                    if (oob != null) {
                        startOobPolling(oob);
                    }
                });
            }
        }, "paramstorm-fuzz").start();
    }

    /**
     * Chế độ Param inject: với mỗi request được tick, bơm THÊM từng param bật trong kho (giá trị mẫu
     * đã thấy, không có thì canary) vào vị trí tự đoán, rồi so baseline + outlier để nổi param nào
     * làm server phản ứng khác — dấu hiệu mass assignment / hidden param.
     */
    private void startInjection() {
        // Request đích: mục đầu của combo (key null) = tất cả request đã nạp; còn lại = đúng 1 request.
        String targetKey = injectTargetKeys.isEmpty() ? null
                : injectTargetKeys.get(Math.max(0, injectTargetCombo.getSelectedIndex()));
        List<String> keys = new ArrayList<>();
        if (targetKey == null) {
            keys.addAll(loaded.keySet());
        } else if (loaded.containsKey(targetKey)) {
            keys.add(targetKey);
        }
        List<ParamLibrary.Entry> params = paramLibrary.enabledEntries();

        if (keys.isEmpty()) {
            JOptionPane.showMessageDialog(root,
                    "No request to inject into.\n"
                            + "Send a request to ParamStorm first (Requests tab in the Fuzz view).",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (params.isEmpty()) {
            JOptionPane.showMessageDialog(root,
                    "No params enabled in the Param Store.\n"
                            + "Load requests (their params are collected automatically),\n"
                            + "or add param names, then tick the ones to inject.",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }

        List<FuzzEngine.Probe> probes = params.stream()
                .map(e -> new FuzzEngine.Probe(e.name(), e.probeValue(INJECT_CANARY)))
                .toList();

        runInjectButton.setEnabled(false);
        runInjectButton.setText("Injecting...");
        injectCancelButton.setEnabled(true);
        injectProgress.setValue(0);
        fuzzStartMs = System.currentTimeMillis();
        log("Start inject: " + keys.size() + " request(s), " + probes.size() + " param(s)");

        new Thread(() -> {
            boolean cancelled = false;
            try {
                FuzzEngine engine = newEngine();
                runningEngine = engine;
                int overallTotal = Math.max(keys.size() * probes.size(), 1);
                int[] overallDone = {0};

                for (String key : keys) {
                    if (engine.isCancelled()) {
                        break;
                    }
                    HttpRequestResponse rr = loaded.get(key);
                    engine.runInjection(key, rr.request().toString(), rr.httpService(), probes,
                            result -> SwingUtilities.invokeLater(() -> {
                                tableModel.add(result);
                                refreshStats();
                                refreshInjectStat();
                            }),
                            (done, total) -> {
                                int pct = (int) (100.0 * (++overallDone[0]) / overallTotal);
                                SwingUtilities.invokeLater(() -> injectProgress.setValue(Math.min(pct, 100)));
                                showLiveRate(overallDone[0]);
                            });
                    SwingUtilities.invokeLater(() -> {
                        tableModel.refreshFlags();
                        refreshStats();
                        refreshInjectStat();
                    });
                }
                cancelled = engine.isCancelled();
                log(cancelled ? "Inject cancelled." : "Inject finished: " + overallDone[0] + " request(s) sent.");
            } catch (RuntimeException ex) {
                logError("Inject crashed: " + ex);
            } finally {
                runningEngine = null;
                boolean wasCancelled = cancelled;
                SwingUtilities.invokeLater(() -> {
                    injectProgress.setValue(wasCancelled ? injectProgress.getValue() : 100);
                    runInjectButton.setEnabled(true);
                    runInjectButton.setText("Run Inject");
                    injectCancelButton.setEnabled(false);
                });
            }
        }, "paramstorm-inject").start();
    }

    /** Thống kê riêng cho mục Param Store: đếm trên các kết quả inject. */
    private void refreshInjectStat() {
        int done = 0;
        int hit = 0;
        int out = 0;
        for (FuzzResult r : tableModel.rows()) {
            if (!r.isInject()) {
                continue;
            }
            done++;
            switch (r.flag()) {
                case HIT -> hit++;
                case OUTLIER -> out++;
                default -> { }
            }
        }
        injectStat.setText("Done: " + done + "  ·  " + hit + " hit  ·  " + out + " outlier");
    }

    private void cancelFuzz() {
        FuzzEngine engine = runningEngine;
        if (engine != null) {
            engine.cancel();
        }
        cancelButton.setEnabled(false);
        injectCancelButton.setEnabled(false);
    }

    /**
     * Sorter 3 trạng thái như bảng của Burp: click 1 = tăng dần, click 2 = giảm dần,
     * click 3 = bỏ sort, về đúng thứ tự đã bắn. TableRowSorter mặc định chỉ lật qua lại
     * tăng/giảm nên không bao giờ quay lại được thứ tự gốc.
     */
    private static final class CyclingSorter extends TableRowSorter<ResultsTableModel> {

        CyclingSorter(ResultsTableModel model) {
            super(model);
        }

        @Override
        public void toggleSortOrder(int column) {
            if (!isSortable(column)) {
                return;
            }
            List<? extends SortKey> keys = getSortKeys();
            if (!keys.isEmpty() && keys.get(0).getColumn() == column) {
                setSortKeys(keys.get(0).getSortOrder() == SortOrder.ASCENDING
                        ? List.of(new SortKey(column, SortOrder.DESCENDING))
                        : List.of());
                return;
            }
            setSortKeys(List.of(new SortKey(column, SortOrder.ASCENDING)));
        }
    }

    /**
     * Bọc renderer header của theme để luôn nhìn ra cột nào đang sort. Theme nào tự vẽ icon
     * mũi tên thì để nguyên; theme của Burp hay lược bớt thứ này (giống chuyện nó nuốt HTML
     * trong JLabel) nên fallback là chèn " ^" / " v" bằng ASCII vào tiêu đề cột.
     */
    private final class SortIndicatorHeader implements TableCellRenderer {

        private final TableCellRenderer delegate;

        SortIndicatorHeader(TableCellRenderer delegate) {
            this.delegate = delegate;
        }

        @Override
        public Component getTableCellRendererComponent(JTable source, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            Component c = delegate.getTableCellRendererComponent(
                    source, value, selected, focused, row, column);
            if (!(c instanceof JLabel label) || label.getIcon() != null) {
                return c;   // theme đã có icon sort -> không chèn thêm, tránh 2 chỉ báo chồng nhau
            }
            SortOrder order = sortOrderOf(source.convertColumnIndexToModel(column));
            if (order == SortOrder.ASCENDING) {
                label.setText(label.getText() + "  ^");
            } else if (order == SortOrder.DESCENDING) {
                label.setText(label.getText() + "  v");
            }
            return c;
        }
    }

    /** Nút tự vẽ nền để giữ được màu kể cả sau khi theme của Burp chạy. */
    private static final class AccentButton extends JButton {

        private final boolean primary;
        private boolean active;   // dùng cho nút bật/tắt (vd Only HIT/OUTLIER)

        AccentButton(String text, boolean primary) {
            super(text);
            this.primary = primary;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(7, 13, 7, 13));
            setFont(getFont().deriveFont(Font.BOLD));
            setForeground(primary ? Color.WHITE : Palette.ACCENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        /** Bật/tắt trạng thái "đang chọn": active = tô đặc accent chữ trắng, tắt = viền. */
        void setActive(boolean on) {
            this.active = on;
            setForeground(on ? Color.WHITE : Palette.ACCENT);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            boolean filled = primary || active;
            Color base = filled ? Palette.ACCENT : Palette.ACCENT_SOFT;
            if (!isEnabled()) {
                base = Palette.MUTE;
            } else if (getModel().isPressed()) {
                base = base.darker();
            } else if (getModel().isRollover()) {
                base = filled ? Palette.ACCENT.brighter() : Palette.ACCENT_SOFT.brighter();
            }

            g2.setColor(base);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 3, 3);
            if (!filled) {
                g2.setColor(Palette.ACCENT);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 3, 3);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Màn mờ xám phủ phần nội dung khi panel Log mở: đổ bóng mềm cạnh trái panel cho có chiều sâu,
     * độ đậm tỉ lệ theo logFraction. Bấm vào vùng mờ -> đóng panel.
     */
    private final class LogScrim extends JComponent {

        LogScrim() {
            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if (logTarget > 0.5) {
                        toggleLog();
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            double f = Math.max(0, Math.min(1, logFraction));
            if (f <= 0) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            int w = getWidth();
            int h = getHeight();

            // Lớp mờ nhẹ toàn vùng (xám ~27% khi mở hẳn).
            g2.setColor(new Color(30, 30, 30, (int) (70 * f)));
            g2.fillRect(0, 0, w, h);

            // Bóng đổ mềm sát mép trái panel -> tạo chiều sâu, không còn đường viền thô.
            int panelX = w - (int) Math.round(LOG_WIDTH * f);
            int sw = 18;
            int x0 = Math.max(0, panelX - sw);
            g2.setPaint(new GradientPaint(
                    x0, 0, new Color(0, 0, 0, 0),
                    panelX, 0, new Color(0, 0, 0, (int) (55 * f))));
            g2.fillRect(x0, 0, panelX - x0, h);
            g2.dispose();
        }
    }

    /**
     * Thanh rail nhỏ ở mép phải, canh giữa dọc — cái "tay cầm" của panel Log: vẽ icon log (3 gạch)
     * + mũi tên chỉ hướng, chấm đỏ khi có lỗi chưa xem. Bấm để trượt panel ra/vào.
     */
    private final class LogRail extends JComponent {

        private boolean hover;
        private int pressLayeredY;   // Y lúc bấm, quy về toạ độ của 'layered'
        private boolean dragged;     // đã kéo đủ xa -> coi là di chuyển, không toggle

        LogRail() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Activity log - click to open, drag to move");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mousePressed(MouseEvent e) {
                    pressLayeredY = getY() + e.getY();
                    dragged = false;
                }
                @Override public void mouseReleased(MouseEvent e) {
                    if (!dragged) {
                        toggleLog();
                    }
                }
            });
            addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
                @Override public void mouseDragged(MouseEvent e) {
                    int curLayeredY = getY() + e.getY();
                    if (!dragged && Math.abs(curLayeredY - pressLayeredY) > 3) {
                        dragged = true;
                    }
                    if (dragged) {
                        int h = layered.getHeight();
                        if (h > 0) {
                            logRailY = Math.max(0.0, Math.min(1.0, curLayeredY / (double) h));
                            relayoutOverlay();
                        }
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            // Nền bo góc trái (vẽ rộng hơn width để góc phải bị cắt -> chỉ còn bo trái).
            Color bg = hover ? Palette.ACCENT : Palette.ACCENT_SOFT;
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, w + 14, h - 1, 14, 14);

            boolean open = logTarget > 0.5;
            Color fg = hover ? Color.WHITE : Palette.ACCENT;
            int cx = w / 2;
            int cy = h / 2;

            // Icon log: 3 gạch ngang (giống list/log).
            g2.setColor(fg);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = -1; i <= 1; i++) {
                int y = cy - 12 + i * 5;
                g2.drawLine(cx - 5, y, cx + 5, y);
            }

            // Mũi tên chỉ hướng: đóng -> '<' (kéo ra), mở -> '>' (đẩy vào).
            int ay = cy + 12;
            if (open) {
                g2.drawLine(cx - 3, ay - 5, cx + 3, ay);
                g2.drawLine(cx + 3, ay, cx - 3, ay + 5);
            } else {
                g2.drawLine(cx + 3, ay - 5, cx - 3, ay);
                g2.drawLine(cx - 3, ay, cx + 3, ay + 5);
            }

            // Chấm đỏ khi có lỗi mới mà panel đang đóng.
            if (logUnseenError && !open) {
                g2.setColor(Palette.ERR_TEXT);
                g2.fillOval(cx + 2, cy - 24, 7, 7);
            }
            g2.dispose();
        }
    }

    /** Thống kê nhiều màu, ghép từ các JLabel (Burp tắt HTML trong label). */
    private static final class StatsBar extends JPanel {

        private final JLabel done = new JLabel();
        private final JLabel hit = new JLabel();
        private final JLabel outlier = new JLabel();
        private final JLabel reflected = new JLabel();
        private final JLabel oob = new JLabel();
        private final JLabel err = new JLabel();
        private final JLabel avg = new JLabel();

        StatsBar() {
            super(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            setOpaque(false);
            done.setFont(done.getFont().deriveFont(Font.BOLD));
            hit.setForeground(Palette.STATUS_2XX);
            outlier.setForeground(Palette.OUT_FG);
            reflected.setForeground(Palette.HIT_FG);
            oob.setForeground(Palette.ERR_TEXT);
            oob.setFont(oob.getFont().deriveFont(Font.BOLD));
            err.setForeground(Palette.ERR_TEXT);
            avg.setForeground(Palette.DIM);

            add(new JLabel("Done: "));
            add(done);
            add(separator());
            add(hit);
            add(separator());
            add(outlier);
            add(separator());
            add(reflected);
            add(separator());
            add(oob);
            add(separator());
            add(err);
            add(separator());
            add(avg);
        }

        private JLabel separator() {
            JLabel dot = new JLabel(" · ");
            dot.setForeground(Palette.MUTE);
            return dot;
        }

        void update(int total, int hits, int outliers, int reflectedN, int oobN, int errors, long avgMs) {
            done.setText(String.valueOf(total));
            hit.setText(hits + " hit");
            outlier.setText(outliers + " outlier");
            reflected.setText(reflectedN + " xss?");
            oob.setText(oobN + " oob");
            err.setText(errors + " err");
            avg.setText("avg " + avgMs + " ms");
        }
    }

    /** Icon vector nhỏ cho nav (tự vẽ để không phụ thuộc font/emoji); màu theo foreground của label. */
    private static final class NavIcon implements javax.swing.Icon {

        enum Kind { PROJECT, FUZZ, STORE, SETTINGS, CHEVRON_LEFT, CHEVRON_RIGHT }

        private final Kind kind;
        private final int size;

        NavIcon(Kind kind, int size) {
            this.kind = kind;
            this.size = size;
        }

        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.translate(x, y);
            g2.setColor(c.getForeground());
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int s = size;
            switch (kind) {
                case PROJECT -> {   // folder: thân + tab nhỏ
                    int left = (int) (s * 0.12), right = (int) (s * 0.88);
                    int top = (int) (s * 0.30), bottom = (int) (s * 0.80);
                    int tabTop = (int) (s * 0.22), tabRight = (int) (s * 0.46);
                    g2.drawLine(left, tabTop, tabRight, tabTop);
                    g2.drawLine(tabRight, tabTop, (int) (s * 0.54), top);
                    g2.drawRoundRect(left, top, right - left, bottom - top,
                            (int) (s * 0.1), (int) (s * 0.1));
                }
                case FUZZ -> {   // tia sét
                    int[] px = {(int) (s * 0.55), (int) (s * 0.28), (int) (s * 0.50),
                            (int) (s * 0.45), (int) (s * 0.72), (int) (s * 0.50)};
                    int[] py = {(int) (s * 0.05), (int) (s * 0.58), (int) (s * 0.58),
                            (int) (s * 0.95), (int) (s * 0.42), (int) (s * 0.42)};
                    g2.fillPolygon(px, py, px.length);
                }
                case STORE -> {   // database: 3 đĩa chồng
                    int w = (int) (s * 0.72), h = (int) (s * 0.22), ox = (int) (s * 0.14);
                    for (int i = 0; i < 3; i++) {
                        int oy = (int) (s * 0.12) + i * (int) (s * 0.28);
                        g2.drawOval(ox, oy, w, h);
                    }
                    g2.drawLine(ox, (int) (s * 0.23), ox, (int) (s * 0.68));
                    g2.drawLine(ox + w, (int) (s * 0.23), ox + w, (int) (s * 0.68));
                }
                case SETTINGS -> {   // sliders: 2 thanh + núm
                    int x1 = (int) (s * 0.15), x2 = (int) (s * 0.85);
                    int ya = (int) (s * 0.33), yb = (int) (s * 0.67);
                    g2.drawLine(x1, ya, x2, ya);
                    g2.drawLine(x1, yb, x2, yb);
                    int r = Math.max(2, (int) (s * 0.14));
                    g2.fillOval((int) (s * 0.62) - r, ya - r, r * 2, r * 2);
                    g2.fillOval((int) (s * 0.34) - r, yb - r, r * 2, r * 2);
                }
                case CHEVRON_LEFT -> {
                    g2.drawLine((int) (s * 0.62), (int) (s * 0.22), (int) (s * 0.36), (int) (s * 0.5));
                    g2.drawLine((int) (s * 0.36), (int) (s * 0.5), (int) (s * 0.62), (int) (s * 0.78));
                }
                case CHEVRON_RIGHT -> {
                    g2.drawLine((int) (s * 0.38), (int) (s * 0.22), (int) (s * 0.64), (int) (s * 0.5));
                    g2.drawLine((int) (s * 0.64), (int) (s * 0.5), (int) (s * 0.38), (int) (s * 0.78));
                }
            }
            g2.dispose();
        }
    }

    /** Trạng thái lọc; các chiều kết hợp bằng AND. */
    private final class FilterState {
        String requestKey;
        String statusClass = "all";
        String preset = ALL_PRESETS;
        String query = "";
        boolean onlyFlagged;
        Flag flag;                 // null = mọi flag
        boolean uniqueLength;      // true = chỉ giữ 1 row cho mỗi Length khác nhau
        boolean injectView;        // true = mục Param Store (chỉ kết quả inject); false = Fuzz

        RowFilter<ResultsTableModel, Integer> toRowFilter() {
            List<RowFilter<ResultsTableModel, Integer>> active = new ArrayList<>();
            // Luôn tách kết quả theo mục đang xem: Fuzz chỉ thấy kết quả fuzz, Param Store chỉ thấy inject.
            active.add(new RowFilter<>() {
                @Override
                public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                    return tableModel.rowAt(entry.getIdentifier()).isInject() == injectView;
                }
            });
            if (requestKey != null) {
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        return requestKey.equals(entry.getStringValue(ResultsTableModel.COL_REQ_KEY));
                    }
                });
            }
            if (!"all".equals(statusClass)) {
                char wanted = statusClass.charAt(0);
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        String status = entry.getStringValue(ResultsTableModel.COL_STATUS);
                        return !status.isEmpty() && status.charAt(0) == wanted;
                    }
                });
            }
            if (!ALL_PRESETS.equals(preset)) {
                // Lọc theo "payload có nằm trong preset này không". Một payload nằm ở nhiều preset
                // (vd "'" có ở cả Special chars, SQLi, XPath) thì hiện ở cả mấy preset đó — bắn thì
                // nó đã bị gộp làm một request rồi, không truy ngược được nó đến từ preset nào.
                // Dòng REMOVE (payload "(remove)") không thuộc preset nào nên sẽ bị ẩn.
                if (payloadStore.isOobGroup(preset)) {
                    // OOB: payload thật đã thay OOBHOST bằng domain collaborator ngẫu nhiên, nên so
                    // khớp theo mẫu — biến mỗi template thành regex (OOBHOST -> .+) rồi đối chiếu.
                    List<Pattern> patterns = new ArrayList<>();
                    for (String template : payloadStore.payloadsOf(preset)) {
                        patterns.add(oobTemplatePattern(template));
                    }
                    active.add(new RowFilter<>() {
                        @Override
                        public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                            String payload = entry.getStringValue(ResultsTableModel.COL_PAYLOAD);
                            for (Pattern p : patterns) {
                                if (p.matcher(payload).matches()) {
                                    return true;
                                }
                            }
                            return false;
                        }
                    });
                } else {
                    Set<String> members = new HashSet<>(payloadStore.payloadsOf(preset));
                    active.add(new RowFilter<>() {
                        @Override
                        public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                            return members.contains(entry.getStringValue(ResultsTableModel.COL_PAYLOAD));
                        }
                    });
                }
            }
            if (!query.isEmpty()) {
                String needle = query.toLowerCase();
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        return entry.getStringValue(ResultsTableModel.COL_PAYLOAD)
                                .toLowerCase().contains(needle);
                    }
                });
            }
            if (onlyFlagged) {
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        Object value = entry.getValue(ResultsTableModel.COL_FLAG);
                        return value instanceof Flag f && f != Flag.NONE;
                    }
                });
            }
            if (flag != null) {
                Flag wanted = flag;
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        return entry.getValue(ResultsTableModel.COL_FLAG) == wanted;
                    }
                });
            }
            // "Unique length" đặt CUỐI: andFilter short-circuit nên nó chỉ nhìn các row đã qua mọi
            // filter trên, và chỉ giữ row đầu tiên cho mỗi Length (set dựng mới mỗi lần lọc).
            if (uniqueLength) {
                Set<Integer> seen = new HashSet<>();
                active.add(new RowFilter<>() {
                    @Override
                    public boolean include(Entry<? extends ResultsTableModel, ? extends Integer> entry) {
                        Object len = entry.getValue(ResultsTableModel.COL_LENGTH);
                        return seen.add(len instanceof Integer i ? i : -1);
                    }
                });
            }
            return active.isEmpty() ? null : RowFilter.andFilter(active);
        }
    }
}
