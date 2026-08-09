package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.editor.EditorOptions;
import burp.api.montoya.ui.editor.RawEditor;
import paramstorm.core.FuzzResult;
import paramstorm.engine.FuzzEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Tab chính: trái = cây request, phải = bảng kết quả. Nút Start bắn fuzz. */
public final class ParamStormTab {

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout());
    private final DefaultMutableTreeNode treeRoot = new DefaultMutableTreeNode("Requests");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(treeRoot);
    private final JTree tree = new JTree(treeModel);
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"#", "Req", "Param", "Payload", "Status", "Length", "Words", "Time(ms)", "Flag"}, 0);
    private final JTable table = new JTable(tableModel);
    private final List<HttpRequestResponse> loaded = new ArrayList<>();
    /** Kết quả theo đúng thứ tự dòng của bảng, để viewer tra ngược khi chọn dòng. */
    private final List<FuzzResult> results = new ArrayList<>();
    private final RawEditor requestViewer;
    private final RawEditor responseViewer;

    public ParamStormTab(MontoyaApi api) {
        this.api = api;
        this.requestViewer = api.userInterface().createRawEditor(EditorOptions.READ_ONLY);
        this.responseViewer = api.userInterface().createRawEditor(EditorOptions.READ_ONLY);

        JButton start = new JButton("▶ Start Fuzz");
        start.addActionListener(e -> startFuzz());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(start);

        // Chọn dòng nào thì viewer hiện request/response của dòng đó (kiểu Repeater).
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

    private static JPanel titled(String title, Component content) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void showSelectedRow() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= results.size()) {
            return;
        }
        FuzzResult r = results.get(row);
        requestViewer.setContents(ByteArray.byteArray(r.rawRequest()));
        responseViewer.setContents(ByteArray.byteArray(r.rawResponse()));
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

    private void startFuzz() {
        List<HttpRequestResponse> snapshot = new ArrayList<>(loaded);
        if (snapshot.isEmpty()) {
            return;
        }
        // chạy nền để không đơ UI
        new Thread(() -> {
            FuzzEngine engine = new FuzzEngine(api, 15, 0);
            int[] counter = {0};
            for (HttpRequestResponse rr : snapshot) {
                engine.run(
                        rr.request().toString(),
                        rr.httpService(),
                        result -> addResultRow(++counter[0], result));
            }
        }, "paramstorm-fuzz").start();
    }

    private void addResultRow(int index, FuzzResult r) {
        String flag = r.isOutlier() ? "◆ outlier" : (r.isHit() ? "⚑ hit" : "");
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
                r.timeMs(),
                flag
            });
        });
    }
}
