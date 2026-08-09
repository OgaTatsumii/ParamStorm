package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import burp.api.montoya.ui.editor.EditorOptions;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import paramstorm.core.Flag;
import paramstorm.core.FuzzResult;
import paramstorm.core.PayloadStore;
import paramstorm.core.QueryParamExtractor;
import paramstorm.core.RequestParts;
import paramstorm.engine.FuzzEngine;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Tab chính của ParamStorm: toolbar + sidebar + bảng kết quả + editor request/response. */
public final class ParamStormTab {

    private static final int SIDEBAR_WIDTH = 260;

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout());

    private final ResultsTableModel tableModel = new ResultsTableModel();
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<ResultsTableModel> sorter = new TableRowSorter<>(tableModel);
    private final FilterState filter = new FilterState();

    private final AccentButton startButton = new AccentButton("Start Fuzz", true);
    private final AccentButton clearButton = new AccentButton("Clear", false);
    private final JCheckBox onlyFlagged = new JCheckBox("Only HIT / OUTLIER");
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final StatsBar statsBar = new StatsBar();
    private final JLabel countLabel = new JLabel();
    private final JButton requestChip = new JButton();
    private final JComboBox<String> statusCombo = new JComboBox<>(new String[]{"All", "2xx", "3xx", "4xx", "5xx"});
    private final JTextField searchField = new JTextField();

    private final PayloadStore payloadStore = PayloadStore.withDefaults();
    private final RequestsPanel requestsPanel;
    private final PayloadPanel payloadPanel;

    private final HttpRequestEditor requestEditor;
    private final HttpResponseEditor responseEditor;

    private final List<HttpRequestResponse> loaded = new ArrayList<>();

    public ParamStormTab(MontoyaApi api) {
        this.api = api;
        this.requestEditor = api.userInterface().createHttpRequestEditor(EditorOptions.READ_ONLY);
        this.responseEditor = api.userInterface().createHttpResponseEditor(EditorOptions.READ_ONLY);
        this.requestsPanel = new RequestsPanel(this::onRequestSelected);
        this.payloadPanel = new PayloadPanel(payloadStore, requestsPanel::requestCount);

        requestsPanel.setCounter(this::countFor);

        JSplitPane bodySplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildSidebar(), buildResultsPanel());
        bodySplit.setDividerLocation(SIDEBAR_WIDTH);
        bodySplit.setResizeWeight(0);

        JSplitPane editorsSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                requestEditor.uiComponent(), responseEditor.uiComponent());
        editorsSplit.setResizeWeight(0.5);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, bodySplit, editorsSplit);
        mainSplit.setResizeWeight(0.72);

        root.add(buildToolbar(), BorderLayout.NORTH);
        root.add(mainSplit, BorderLayout.CENTER);

        refreshStats();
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
        requestsPanel.installRenderer();
    }

    // ---------------------------------------------------------------- toolbar

    private JPanel buildToolbar() {
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        // Burp tắt render HTML trong JLabel, nên ghép 2 label thay vì dùng <font>.
        JLabel titlePlain = new JLabel("Param");
        titlePlain.setFont(titlePlain.getFont().deriveFont(Font.BOLD, 13f));
        JLabel titleAccent = new JLabel("Storm");
        titleAccent.setFont(titleAccent.getFont().deriveFont(Font.BOLD, 13f));
        titleAccent.setForeground(Palette.ACCENT);

        JPanel title = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        title.setOpaque(false);
        title.add(titlePlain);
        title.add(titleAccent);
        title.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, Palette.BORDER),
                BorderFactory.createEmptyBorder(0, 0, 0, 10)));

        startButton.addActionListener(e -> startFuzz());
        clearButton.addActionListener(e -> clearResults());
        onlyFlagged.addActionListener(e -> {
            filter.onlyFlagged = onlyFlagged.isSelected();
            applyFilter();
        });

        progress.setPreferredSize(new Dimension(150, 6));
        progress.setMaximumSize(new Dimension(150, 6));
        progress.setForeground(Palette.ACCENT);

        bar.add(title);
        bar.add(Box.createHorizontalStrut(10));
        bar.add(startButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(clearButton);
        bar.add(Box.createHorizontalStrut(8));
        bar.add(onlyFlagged);
        bar.add(Box.createHorizontalGlue());
        bar.add(progress);
        bar.add(Box.createHorizontalStrut(10));
        bar.add(statsBar);
        return bar;
    }

    // ---------------------------------------------------------------- sidebar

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

    /** Tab đang chọn: gạch chân 2px màu accent. */
    private void paintTabs(JToggleButton active, JToggleButton inactive) {
        active.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, Palette.ACCENT));
        inactive.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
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
            requestsPanel.selectAll();
            onRequestSelected(null);
        });

        statusCombo.addActionListener(e -> {
            filter.statusClass = String.valueOf(statusCombo.getSelectedItem()).toLowerCase();
            applyFilter();
        });

        searchField.setToolTipText("Loc payload...");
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
        bar.add(searchField);
        bar.add(Box.createHorizontalGlue());
        bar.add(countLabel);
        return bar;
    }

    private JTable buildTable() {
        table.setRowSorter(sorter);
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

    /** Renderer màu cho các cột đặc thù; gọi lại sau khi theme của Burp chạy. */
    private void installRenderers() {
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

    private void onRequestSelected(String key) {
        filter.requestKey = key;
        if (key == null) {
            requestChip.setVisible(false);
        } else {
            requestChip.setText("x " + labelFor(key));
            requestChip.setVisible(true);
        }
        applyFilter();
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
        long totalTime = 0;
        for (int view = 0; view < visible; view++) {
            FuzzResult r = tableModel.rowAt(table.convertRowIndexToModel(view));
            switch (r.flag()) {
                case HIT -> hits++;
                case OUTLIER -> outliers++;
                case ERROR -> errors++;
                default -> { }
            }
            totalTime += r.timeMs();
        }
        long avg = visible == 0 ? 0 : totalTime / visible;
        statsBar.update(visible, hits, outliers, errors, avg);
        countLabel.setText(visible + " results");
    }

    // ------------------------------------------------------------- behaviours

    /** Gọi từ context menu (đảm bảo chạy trên EDT). */
    public void addRequests(List<HttpRequestResponse> items) {
        SwingUtilities.invokeLater(() -> {
            for (HttpRequestResponse rr : items) {
                String key = "req" + loaded.size();
                loaded.add(rr);
                int points = new QueryParamExtractor()
                        .extract(RequestParts.parse(rr.request().toString())).size();
                requestsPanel.addEntry(new RequestsPanel.Entry(
                        key, rr.request().method(), hostOf(rr), rr.request().path(), points));
            }
            payloadPanel.refreshTotals();
            requestsPanel.refreshCounts();
        });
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
        refreshStats();
        requestsPanel.refreshCounts();
    }

    private void showSelectedRow() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return;
        }
        FuzzResult r = tableModel.rowAt(table.convertRowIndexToModel(viewRow));
        requestEditor.setRequest(HttpRequest.httpRequest(r.rawRequest()));
        responseEditor.setResponse(HttpResponse.httpResponse(ByteArray.byteArray(r.rawResponse())));
    }

    private void startFuzz() {
        List<HttpRequestResponse> snapshot = new ArrayList<>(loaded);
        List<String> payloads = payloadPanel.activePayloads();
        if (snapshot.isEmpty() || payloads.isEmpty()) {
            return;
        }
        // Request không có query param sẽ không sinh ra dòng nào — báo trước cho rõ.
        long skipped = requestsPanel.entries().stream()
                .filter(e -> e.fuzzPoints() == 0)
                .count();
        if (skipped == snapshot.size()) {
            JOptionPane.showMessageDialog(root,
                    "Khong request nao co query param de fuzz.\n"
                            + "Milestone 1 chi ho tro query string (?a=1).\n"
                            + "Cookie / header / body se co o Milestone 2.",
                    "ParamStorm", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (skipped > 0) {
            api.logging().logToOutput("ParamStorm: bo qua " + skipped
                    + " request khong co query param (chi ho tro query o Milestone 1)");
        }

        startButton.setEnabled(false);
        startButton.setText("Fuzzing...");
        progress.setValue(0);

        new Thread(() -> {
            FuzzEngine engine = new FuzzEngine(api, 15, 0);
            int totalAll = 0;
            for (HttpRequestResponse rr : snapshot) {
                totalAll += FuzzEngine.variantCount(rr.request().toString(), payloads);
            }
            int overallTotal = Math.max(totalAll, 1);
            int[] overallDone = {0};

            for (int i = 0; i < snapshot.size(); i++) {
                HttpRequestResponse rr = snapshot.get(i);
                String key = "req" + i;
                engine.run(key, rr.request().toString(), rr.httpService(), payloads,
                        result -> SwingUtilities.invokeLater(() -> {
                            tableModel.add(result);
                            refreshStats();
                        }),
                        (done, total) -> {
                            int pct = (int) (100.0 * (++overallDone[0]) / overallTotal);
                            SwingUtilities.invokeLater(() -> progress.setValue(Math.min(pct, 100)));
                        });
                // outlier chỉ chấm xong sau cả nhóm -> vẽ lại cờ
                SwingUtilities.invokeLater(() -> {
                    tableModel.refreshFlags();
                    refreshStats();
                    requestsPanel.refreshCounts();
                });
            }
            SwingUtilities.invokeLater(() -> {
                progress.setValue(100);
                startButton.setEnabled(true);
                startButton.setText("Start Fuzz");
            });
        }, "paramstorm-fuzz").start();
    }

    /** Nút tự vẽ nền để giữ được màu kể cả sau khi theme của Burp chạy. */
    private static final class AccentButton extends JButton {

        private final boolean primary;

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

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color base = primary ? Palette.ACCENT : Palette.ACCENT_SOFT;
            if (!isEnabled()) {
                base = Palette.MUTE;
            } else if (getModel().isPressed()) {
                base = base.darker();
            } else if (getModel().isRollover()) {
                base = primary ? Palette.ACCENT.brighter() : Palette.ACCENT_SOFT.brighter();
            }

            g2.setColor(base);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 3, 3);
            if (!primary) {
                g2.setColor(Palette.ACCENT);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 3, 3);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Thống kê nhiều màu, ghép từ các JLabel (Burp tắt HTML trong label). */
    private static final class StatsBar extends JPanel {

        private final JLabel done = new JLabel();
        private final JLabel hit = new JLabel();
        private final JLabel outlier = new JLabel();
        private final JLabel err = new JLabel();
        private final JLabel avg = new JLabel();

        StatsBar() {
            super(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            setOpaque(false);
            done.setFont(done.getFont().deriveFont(Font.BOLD));
            hit.setForeground(Palette.STATUS_2XX);
            outlier.setForeground(Palette.OUT_FG);
            err.setForeground(Palette.ERR_TEXT);
            avg.setForeground(Palette.DIM);

            add(new JLabel("Done: "));
            add(done);
            add(separator());
            add(hit);
            add(separator());
            add(outlier);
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

        void update(int total, int hits, int outliers, int errors, long avgMs) {
            done.setText(String.valueOf(total));
            hit.setText(hits + " hit");
            outlier.setText(outliers + " outlier");
            err.setText(errors + " err");
            avg.setText("avg " + avgMs + " ms");
        }
    }

    /** Trạng thái lọc; 4 chiều kết hợp bằng AND. */
    private final class FilterState {
        String requestKey;
        String statusClass = "all";
        String query = "";
        boolean onlyFlagged;

        RowFilter<ResultsTableModel, Integer> toRowFilter() {
            List<RowFilter<ResultsTableModel, Integer>> active = new ArrayList<>();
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
                        return value == Flag.HIT || value == Flag.OUTLIER;
                    }
                });
            }
            return active.isEmpty() ? null : RowFilter.andFilter(active);
        }
    }
}
