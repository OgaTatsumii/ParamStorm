package paramstorm.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.HttpRequestResponse;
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

    public ParamStormTab(MontoyaApi api) {
        this.api = api;

        JButton start = new JButton("▶ Start Fuzz");
        start.addActionListener(e -> startFuzz());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(start);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(tree), new JScrollPane(table));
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
        SwingUtilities.invokeLater(() -> tableModel.addRow(new Object[]{
                index,
                r.requestLabel(),
                r.point() == null ? "" : r.point().name(),
                r.payload(),
                r.status(),
                r.length(),
                r.words(),
                r.timeMs(),
                flag
        }));
    }
}
