package paramstorm.ui;

import paramstorm.core.PayloadStore;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Sidebar tab "Payloads": chọn preset, sửa payload, thêm custom, import .txt.
 * Tập payload đang dùng = union(preset đang chọn) ∪ custom, đã loại trùng, giữ thứ tự.
 */
final class PayloadPanel extends JPanel {

    private final PayloadStore store;
    private final JPanel setsBox = new JPanel();
    private final JTextArea customArea = new JTextArea();
    private final JLabel customHeading = new JLabel("CUSTOM PAYLOADS · 0 lines");
    private final JLabel totalsLabel = new JLabel();
    private final IntSupplier requestCount;

    PayloadPanel(PayloadStore store, IntSupplier requestCount) {
        super(new BorderLayout());
        this.store = store;
        this.requestCount = requestCount;

        setsBox.setLayout(new BoxLayout(setsBox, BoxLayout.Y_AXIS));
        setsBox.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.add(heading("PRESET SETS"));
        content.add(setsBox);
        content.add(buildCustomSection());
        content.add(buildImportSection());
        content.add(Box.createVerticalGlue());

        add(new JScrollPane(content), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        rebuildSets();
        updateTotals();
    }

    private static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 11f));
        label.setForeground(Palette.MUTE);
        label.setBorder(BorderFactory.createEmptyBorder(8, 10, 2, 10));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    /** Vẽ lại toàn bộ danh sách preset (gọi khi payload trong set thay đổi). */
    private void rebuildSets() {
        setsBox.removeAll();
        for (String name : store.groupNames()) {
            setsBox.add(buildSetCard(name));
            setsBox.add(Box.createVerticalStrut(5));
        }
        setsBox.revalidate();
        setsBox.repaint();
    }

    private JPanel buildSetCard(String name) {
        List<String> payloads = store.payloadsOf(name);

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createLineBorder(Palette.BORDER));
        card.setBackground(Palette.FIELD);
        card.setAlignmentX(LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        JCheckBox include = new JCheckBox();
        include.setSelected(store.isGroupEnabled(name));
        include.setOpaque(false);
        include.addActionListener(e -> {
            store.setGroupEnabled(name, include.isSelected());
            updateTotals();
        });

        JLabel title = new JLabel(name);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 12f));
        JLabel count = new JLabel(String.valueOf(payloads.size()));
        count.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        count.setForeground(Palette.MUTE);
        JLabel caret = new JLabel(">");
        caret.setForeground(Palette.MUTE);

        JPanel header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        left.setOpaque(false);
        left.add(include);
        left.add(title);
        left.add(count);
        header.add(left, BorderLayout.CENTER);
        header.add(caret, BorderLayout.EAST);

        JPanel body = buildSetBody(name);
        body.setVisible(false);

        header.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                boolean open = !body.isVisible();
                body.setVisible(open);
                caret.setText(open ? "v" : ">");
                card.revalidate();
            }
        });

        card.add(header, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildSetBody(String name) {
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.LINE));

        List<String> payloads = store.payloadsOf(name);
        for (int i = 0; i < payloads.size(); i++) {
            list.add(buildPayloadRow(name, i + 1, payloads.get(i)));
        }
        list.add(buildAddRow(name));
        return list;
    }

    private JPanel buildPayloadRow(String setName, int ordinal, String payload) {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        JLabel number = new JLabel(String.format("%02d", ordinal));
        number.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        number.setForeground(Palette.MUTE);

        JLabel text = new JLabel(payload);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));

        JButton delete = new JButton("x");
        delete.setFont(delete.getFont().deriveFont(Font.BOLD, 10f));
        delete.setForeground(Palette.ERR_TEXT);
        delete.setMargin(new Insets(0, 3, 0, 3));
        delete.setToolTipText("Xoa payload nay");
        delete.addActionListener(e -> {
            store.removePayload(setName, payload);
            rebuildSets();
            updateTotals();
        });

        row.add(number, BorderLayout.WEST);
        row.add(text, BorderLayout.CENTER);
        row.add(delete, BorderLayout.EAST);
        return row;
    }

    private JPanel buildAddRow(String setName) {
        JTextField input = new JTextField();
        input.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        input.setToolTipText("Them vao " + setName);
        JButton add = new JButton("+");
        add.setMargin(new Insets(0, 6, 0, 6));

        Runnable commit = () -> {
            String value = input.getText().trim();
            if (!value.isEmpty()) {
                store.addPayload(setName, value);
                input.setText("");
                rebuildSets();
                updateTotals();
            }
        };
        input.addActionListener(e -> commit.run());
        add.addActionListener(e -> commit.run());

        JPanel row = new JPanel(new BorderLayout(4, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(3, 6, 4, 6));
        row.add(input, BorderLayout.CENTER);
        row.add(add, BorderLayout.EAST);
        return row;
    }

    private JPanel buildCustomSection() {
        customArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        customArea.setRows(6);
        customArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onCustomChanged(); }
            @Override public void removeUpdate(DocumentEvent e) { onCustomChanged(); }
            @Override public void changedUpdate(DocumentEvent e) { onCustomChanged(); }
        });

        customHeading.setFont(customHeading.getFont().deriveFont(Font.PLAIN, 11f));
        customHeading.setForeground(Palette.MUTE);

        JPanel panel = new JPanel(new BorderLayout(0, 2));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 10, 4, 10));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(customHeading, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(customArea);
        scroll.setPreferredSize(new Dimension(200, 96));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildImportSection() {
        JButton drop = new JButton("Load tu file .txt (bam hoac keo-tha)");
        drop.setFont(drop.getFont().deriveFont(Font.PLAIN, 11f));
        drop.setForeground(Palette.DIM);
        drop.setBorder(BorderFactory.createDashedBorder(Palette.BORDER, 1, 3, 2, true));
        drop.setContentAreaFilled(false);
        drop.addActionListener(e -> chooseFile());
        drop.setTransferHandler(new FileDropHandler());

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(0, 10, 8, 10));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(drop, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFooter() {
        JButton preview = new JButton("Preview set");
        preview.setBorderPainted(false);
        preview.setContentAreaFilled(false);
        preview.setForeground(Palette.ACCENT);
        preview.addActionListener(e -> showPreview());

        totalsLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        totalsLabel.setForeground(Palette.DIM);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        footer.add(preview, BorderLayout.WEST);
        footer.add(totalsLabel, BorderLayout.EAST);
        return footer;
    }

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Text files", "txt"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            importFile(chooser.getSelectedFile());
        }
    }

    private void importFile(File file) {
        try {
            List<String> lines = Files.readAllLines(file.toPath()).stream()
                    .filter(line -> !line.isBlank())
                    .toList();
            StringBuilder sb = new StringBuilder(customArea.getText());
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
            lines.forEach(line -> sb.append(line).append('\n'));
            customArea.setText(sb.toString());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Khong doc duoc file: " + ex.getMessage(),
                    "ParamStorm", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onCustomChanged() {
        customHeading.setText("CUSTOM PAYLOADS · " + customLines().size() + " lines");
        updateTotals();
    }

    private List<String> customLines() {
        List<String> out = new ArrayList<>();
        for (String line : customArea.getText().split("\n")) {
            if (!line.isBlank()) {
                out.add(line.trim());
            }
        }
        return out;
    }

    /** Tập payload đang dùng: preset đang chọn + custom, loại trùng, giữ thứ tự. */
    List<String> activePayloads() {
        Set<String> merged = new LinkedHashSet<>(store.activePayloads());
        merged.addAll(customLines());
        return new ArrayList<>(merged);
    }

    private void updateTotals() {
        int n = activePayloads().size();
        int r = Math.max(requestCount.getAsInt(), 0);
        totalsLabel.setText(n + " x " + r + " -> " + (n * r) + " reqs");
    }

    /** Gọi khi số request nạp vào thay đổi, để footer tính lại. */
    void refreshTotals() {
        updateTotals();
    }

    private void showPreview() {
        List<String> payloads = activePayloads();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < payloads.size(); i++) {
            sb.append(String.format("%03d  %s%n", i + 1, payloads.get(i)));
        }

        JTextArea area = new JTextArea(sb.toString());
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setEditable(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(460, 420));

        JButton copy = new JButton("Copy");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(String.join("\n", payloads)), null));

        JOptionPane pane = new JOptionPane(scroll, JOptionPane.PLAIN_MESSAGE,
                JOptionPane.DEFAULT_OPTION, null, new Object[]{copy, "Close"});
        JDialog dialog = pane.createDialog(this, "Active payload set - " + payloads.size() + " unique");
        dialog.setResizable(true);
        dialog.setVisible(true);
        dialog.dispose();
    }

    /** Kéo-thả file .txt vào ô import. */
    private final class FileDropHandler extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport support) {
            return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean importData(TransferSupport support) {
            if (!canImport(support)) {
                return false;
            }
            try {
                List<File> files = (List<File>) support.getTransferable()
                        .getTransferData(DataFlavor.javaFileListFlavor);
                files.forEach(PayloadPanel.this::importFile);
                return true;
            } catch (Exception ex) {
                return false;
            }
        }
    }
}
