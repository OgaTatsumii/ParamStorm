package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.editor.EditorOptions;
import burp.api.montoya.ui.editor.RawEditor;
import paramstorm.core.FuzzResult;
import paramstorm.engine.FuzzEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Tab chính: trái = cây request, phải = bảng kết quả + viewer request/response. */
public final class ParamStormTab {

    private static final int COL_DELTA = 7;
    private static final int COL_FLAG = 9;
    private static final String FLAG_HIT = "⚑ hit";
    private static final String FLAG_OUTLIER = "◆ outlier";

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout());
    private final DefaultMutableTreeNode treeRoot = new DefaultMutableTreeNode("Requests");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(treeRoot);
    private final JTree tree = new JTree(treeModel);
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"#", "Req", "Param", "Payload", "Status", "Length", "Words", "Δ%", "Time(ms)", "Flag"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(tableModel);
    private final JCheckBox onlyFlagged = new JCheckBox("Chỉ hit & outlier");
    private final JLabel statusLabel = new JLabel("Sẵn sàng");
    private final List<HttpRequestResponse> loaded = new ArrayList<>();
    /** Kết quả theo đúng thứ tự dòng của model, để viewer và refresh tra ngược. */
    private final List<FuzzResult> results = new ArrayList<>();
    private final RawEditor requestViewer;
    private final RawEditor responseViewer;

    public ParamStormTab(MontoyaApi api) {
        this.api = api;
        this.requestViewer = api.userInterface().createRawEditor(EditorOptions.READ_ONLY);
        this.responseViewer = api.userInterface().createRawEditor(EditorOptions.READ_ONLY);

        JButton start = new JButton("▶ Start Fuzz");
        start.addActionListener(e -> startFuzz());
        JButton clear = new JButton("Clear");
        clear.addActionListener(e -> clearResults());

        onlyFlagged.addActionListener(e -> applyFilter());

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(start);
        bar.add(clear);
        bar.add(onlyFlagged);
        bar.add(statusLabel);

        table.setRowSorter(sorter);
        table.setDefaultRenderer(Object.class, new FlagRowRenderer());
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelectedRow();
            }
        });

        JSplitPane viewers = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                titled("Request", requestViewer.uiComponent()),
                titled("Response", responseViewer.uiComponent()));
        viewers.setResizeWeight(0.5);

        JSplitPane tableAndViewers = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), viewers);
        tableAndViewers.setResizeWeight(0.55);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(tree), tableAndViewers);
        split.setDividerLocation(280);

        root.add(bar, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
    }

    public Component uiComponent() {
        return root;
    }

    /** Gọi từ context menu (đảm bảo chạy trên EDT). */
    public void addRequests(List<HttpRequestResponse> items) {
        SwingUtilities.invokeLater(() -> {
            for (HttpRequestResponse rr : items) {
                loaded.add(rr);
                treeRoot.add(new DefaultMutableTreeNode(
                        rr.request().method() + " " + rr.request().path()));
            }
            treeModel.reload();
        });
    }

    private static JPanel titled(String title, Component content) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void clearResults() {
        results.clear();
        tableModel.setRowCount(0);
        requestViewer.setContents(ByteArray.byteArray(""));
        responseViewer.setContents(ByteArray.byteArray(""));
        statusLabel.setText("Sẵn sàng");
    }

    private void applyFilter() {
        if (onlyFlagged.isSelected()) {
            sorter.setRowFilter(new RowFilter<>() {
                @Override
                public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                    Object flag = entry.getValue(COL_FLAG);
                    return flag != null && !flag.toString().isEmpty();
                }
            });
        } else {
            sorter.setRowFilter(null);
        }
    }

    private void showSelectedRow() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        if (modelRow < 0 || modelRow >= results.size()) {
            return;
        }
        FuzzResult r = results.get(modelRow);
        requestViewer.setContents(ByteArray.byteArray(r.rawRequest()));
        responseViewer.setContents(ByteArray.byteArray(r.rawResponse()));
    }

    private void startFuzz() {
        List<HttpRequestResponse> snapshot = new ArrayList<>(loaded);
        if (snapshot.isEmpty()) {
            return;
        }
        statusLabel.setText("Đang fuzz...");
        // chạy nền để không đơ UI
        new Thread(() -> {
            FuzzEngine engine = new FuzzEngine(api, 15, 0);
            int[] counter = {0};
            for (HttpRequestResponse rr : snapshot) {
                engine.run(
                        rr.request().toString(),
                        rr.httpService(),
                        result -> addResultRow(++counter[0], result));
                // Outlier chỉ được chấm sau khi cả nhóm chạy xong -> vẽ lại cờ.
                SwingUtilities.invokeLater(this::refreshFlags);
            }
            SwingUtilities.invokeLater(() -> statusLabel.setText("Xong: " + results.size() + " request"));
        }, "paramstorm-fuzz").start();
    }

    private void addResultRow(int index, FuzzResult r) {
        SwingUtilities.invokeLater(() -> {
            results.add(r);
            tableModel.addRow(new Object[]{
                    index,
                    r.requestLabel(),
                    r.point() == null ? "" : r.point().name(),
                    r.payload(),
                    r.status(),
                    r.length(),
                    r.words(),
                    formatDelta(r.lengthDeltaPercent()),
                    r.timeMs(),
                    flagOf(r)
            });
        });
    }

    /** Cập nhật lại cột Δ% và Flag từ results (outlier được chấm sau khi bắn xong). */
    private void refreshFlags() {
        for (int row = 0; row < results.size() && row < tableModel.getRowCount(); row++) {
            FuzzResult r = results.get(row);
            tableModel.setValueAt(formatDelta(r.lengthDeltaPercent()), row, COL_DELTA);
            tableModel.setValueAt(flagOf(r), row, COL_FLAG);
        }
        applyFilter();
    }

    private static String flagOf(FuzzResult r) {
        if (r.isOutlier()) {
            return FLAG_OUTLIER;
        }
        return r.isHit() ? FLAG_HIT : "";
    }

    private static String formatDelta(double percent) {
        return String.format("%+.0f", percent);
    }

    /** Tô màu dòng: đỏ = hit, xanh = outlier. Tự chọn tông theo theme sáng/tối của Burp. */
    private final class FlagRowRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            Component c = super.getTableCellRendererComponent(t, value, selected, focused, row, column);
            if (selected) {
                return c;
            }
            int modelRow = t.convertRowIndexToModel(row);
            Object flag = modelRow < tableModel.getRowCount()
                    ? tableModel.getValueAt(modelRow, COL_FLAG) : null;
            boolean dark = isDark(t.getBackground());

            if (FLAG_OUTLIER.equals(flag)) {
                c.setBackground(dark ? new Color(0x2F3A2F) : new Color(0xDCF5DC));
                c.setForeground(dark ? new Color(0x9DE89D) : new Color(0x1B6B1B));
            } else if (FLAG_HIT.equals(flag)) {
                c.setBackground(dark ? new Color(0x3A2F2F) : new Color(0xFBDDD2));
                c.setForeground(dark ? new Color(0xFF9D7A) : new Color(0xA33207));
            } else {
                c.setBackground(t.getBackground());
                c.setForeground(t.getForeground());
            }
            return c;
        }

        private boolean isDark(Color bg) {
            if (bg == null) {
                return false;
            }
            double luminance = (0.299 * bg.getRed() + 0.587 * bg.getGreen() + 0.114 * bg.getBlue()) / 255;
            return luminance < 0.5;
        }
    }
}
