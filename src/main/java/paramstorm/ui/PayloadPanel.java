package paramstorm.ui;

import paramstorm.core.PayloadStore;
import paramstorm.engine.OobSession;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Sidebar tab "Payloads": chọn preset, sửa payload, import .txt thành preset mới.
 * Import quy ước: dòng đầu file = tên preset, các dòng sau = payload của preset đó.
 */
final class PayloadPanel extends JPanel {

    private final PayloadStore store;
    private final JPanel setsBox = new ScrollFitPanel();     // normal presets
    private final JPanel oobBox = new ScrollFitPanel();      // OOB presets
    private final JLabel totalsLabel = new JLabel();
    private final IntSupplier requestCount;
    /** When set (OOB enabled), OOBHOST is shown as this real collaborator domain in previews. */
    private String oobDisplayHost;
    private final Runnable onPresetsChanged;
    /** Chặn callback trong lúc dựng panel: lúc đó tab chứa nó còn đang lắp dở. */
    private boolean built;
    /** True when the "OOB Presets" sub-tab is showing, so Preview reflects OOB payloads. */
    private boolean oobSubTabActive;

    PayloadPanel(PayloadStore store, IntSupplier requestCount, Runnable onPresetsChanged) {
        super(new BorderLayout());
        this.store = store;
        this.requestCount = requestCount;
        this.onPresetsChanged = onPresetsChanged;

        setsBox.setLayout(new BoxLayout(setsBox, BoxLayout.Y_AXIS));
        setsBox.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        oobBox.setLayout(new BoxLayout(oobBox, BoxLayout.Y_AXIS));
        oobBox.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // Two sub-tabs: "Presets" and "OOB Presets", each with its own enable/disable header.
        JPanel normalCard = new JPanel(new BorderLayout());
        normalCard.add(buildCategoryHeader("PRESET SETS", false), BorderLayout.NORTH);
        normalCard.add(new JScrollPane(setsBox), BorderLayout.CENTER);

        JPanel oobCard = new JPanel(new BorderLayout());
        oobCard.add(buildCategoryHeader("OOB PRESET SETS", true), BorderLayout.NORTH);
        oobCard.add(new JScrollPane(oobBox), BorderLayout.CENTER);

        CardLayout cards = new CardLayout();
        JPanel cardHolder = new JPanel(cards);
        cardHolder.add(normalCard, "normal");
        cardHolder.add(oobCard, "oob");

        JToggleButton normalTab = subTab("Presets", true);
        JToggleButton oobTab = subTab("OOB Presets", false);
        ButtonGroup tabGroup = new ButtonGroup();
        tabGroup.add(normalTab);
        tabGroup.add(oobTab);
        normalTab.addActionListener(e -> {
            oobSubTabActive = false;
            cards.show(cardHolder, "normal");
            paintSubTabs(normalTab, oobTab);
        });
        oobTab.addActionListener(e -> {
            oobSubTabActive = true;
            cards.show(cardHolder, "oob");
            paintSubTabs(oobTab, normalTab);
        });
        paintSubTabs(normalTab, oobTab);

        JPanel tabBar = new JPanel(new GridLayout(1, 2));
        tabBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER));
        tabBar.add(normalTab);
        tabBar.add(oobTab);

        JPanel presetsSection = new JPanel(new BorderLayout());
        presetsSection.add(tabBar, BorderLayout.NORTH);
        presetsSection.add(cardHolder, BorderLayout.CENTER);

        // GridBagLayout với weighty chia tỉ lệ không gian dư cho cả 2 khối; nếu dùng
        // BorderLayout(CENTER=presets, SOUTH=import) thì SOUTH luôn bị ép về preferred-height,
        // toàn bộ chỗ trống dư ra dồn hết cho presets -> khối Upload lúc nào cũng nhỏ xíu.
        JPanel content = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.weightx = 1;

        gbc.gridy = 0;
        gbc.weighty = 0.6;
        content.add(presetsSection, gbc);

        gbc.gridy = 1;
        gbc.weighty = 0.4;
        content.add(buildImportSection(), gbc);

        add(content, BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        rebuildSets();
        updateTotals();
        built = true;
    }

    /** Show (or hide) a real collaborator domain in OOB payload previews. */
    void setOobDisplayHost(String host) {
        this.oobDisplayHost = host;
        rebuildSets();
    }

    /** Substitute the OOBHOST placeholder with the real domain for display only. */
    private String display(String payload) {
        return oobDisplayHost == null ? payload : payload.replace(OobSession.HOST, oobDisplayHost);
    }

    /** Flat, borderless toggle that reads as a tab (no 3D button chrome). */
    private JToggleButton subTab(String text, boolean selected) {
        JToggleButton b = new JToggleButton(text, selected);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setFont(b.getFont().deriveFont(Font.BOLD, 12f));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** Active sub-tab: accent text + accent underline; inactive: muted, no underline. */
    private void paintSubTabs(JToggleButton active, JToggleButton inactive) {
        active.setForeground(Palette.ACCENT);
        active.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, Palette.ACCENT));
        inactive.setForeground(Palette.DIM);
        inactive.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
    }

    /** Header row for one category: title + Select all / Deselect all scoped to that category. */
    private JPanel buildCategoryHeader(String title, boolean oob) {
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 11f));
        label.setForeground(Palette.MUTE);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        actions.add(linkButton("Enable all", true, oob));
        actions.add(linkButton("Disable all", false, oob));

        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(6, 10, 4, 6));
        row.add(label, BorderLayout.WEST);
        row.add(actions, BorderLayout.EAST);
        return row;
    }

    /** "Enable all" / "Disable all" link toggling every preset in one category (normal or OOB). */
    private JButton linkButton(String text, boolean enable, boolean oob) {
        JButton b = new JButton(text);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setForeground(Palette.ACCENT);
        b.setFont(b.getFont().deriveFont(Font.PLAIN, 11f));
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> {
            for (String name : (oob ? store.oobGroupNames() : store.groupNames())) {
                store.setGroupEnabled(name, enable);
            }
            rebuildSets();
            updateTotals();
        });
        return b;
    }

    /**
     * Vẽ lại danh sách preset của cả 2 tab (gọi khi preset/payload thay đổi).
     * Đây cũng là chỗ duy nhất mọi thay đổi cấu trúc preset đi qua, nên báo ra ngoài để
     * ô lọc theo preset cập nhật theo.
     */
    private void rebuildSets() {
        setsBox.removeAll();
        for (String name : store.groupNames()) {
            setsBox.add(buildSetCard(name));
            setsBox.add(Box.createVerticalStrut(5));
        }
        oobBox.removeAll();
        for (String name : store.oobGroupNames()) {
            oobBox.add(buildSetCard(name));
            oobBox.add(Box.createVerticalStrut(5));
        }
        setsBox.revalidate();
        setsBox.repaint();
        oobBox.revalidate();
        oobBox.repaint();
        if (built) {
            onPresetsChanged.run();
        }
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

        TruncatingLabel title = new TruncatingLabel();
        title.setFont(title.getFont().deriveFont(Font.BOLD, 12f));
        title.setFullText(name);

        JLabel count = new JLabel(String.valueOf(payloads.size()));
        count.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        count.setForeground(Palette.MUTE);
        JLabel caret = new JLabel(">");
        caret.setForeground(Palette.MUTE);

        JPanel trailing = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        trailing.setOpaque(false);
        trailing.add(count);
        trailing.add(caret);

        JPanel header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
        header.add(include, BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        header.add(trailing, BorderLayout.EAST);

        JPanel body = buildSetBody(name);
        body.setVisible(false);

        JMenuItem deleteItem = new JMenuItem("Delete preset");
        deleteItem.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Delete preset \"" + name + "\"? This cannot be undone.",
                    "ParamStorm", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                store.removeGroup(name);
                rebuildSets();
                updateTotals();
            }
        });
        JPopupMenu contextMenu = new JPopupMenu();
        contextMenu.add(deleteItem);

        header.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                boolean open = !body.isVisible();
                body.setVisible(open);
                caret.setText(open ? "v" : ">");
                card.revalidate();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }

            private void maybeShowPopup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    contextMenu.show(e.getComponent(), e.getX(), e.getY());
                }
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

        TruncatingLabel text = new TruncatingLabel();
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        text.setFullText(display(payload));   // show real collaborator domain when OOB is on

        JButton delete = new JButton("x");
        delete.setFont(delete.getFont().deriveFont(Font.BOLD, 10f));
        delete.setForeground(Palette.ERR_TEXT);
        delete.setMargin(new Insets(0, 3, 0, 3));
        delete.setToolTipText("Delete this payload");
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
        input.setToolTipText("Add to " + setName);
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

    private JPanel buildImportSection() {
        JButton drop = new DropButton("Upload .txt (drag & drop or click)");
        drop.addActionListener(e -> chooseFile());
        drop.setTransferHandler(new FileDropHandler());

        JLabel hint = new JLabel("First line = preset name, next lines = its payloads");
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 10f));
        hint.setForeground(Palette.MUTE);
        hint.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 0));

        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(10, 10, 8, 10)));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(drop, BorderLayout.CENTER);
        panel.add(hint, BorderLayout.SOUTH);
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

    /** Dòng đầu file = tên preset mới, các dòng sau = payload của preset đó. */
    private void importFile(File file) {
        try {
            List<String> lines = Files.readAllLines(file.toPath()).stream()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .toList();
            if (lines.size() < 2) {
                JOptionPane.showMessageDialog(this,
                        "File needs at least 2 lines: first line is the preset name, "
                                + "the rest are its payloads.",
                        "ParamStorm", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String name = lines.get(0);
            List<String> payloads = lines.subList(1, lines.size());
            store.addGroup(name, payloads);
            rebuildSets();
            updateTotals();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not read file: " + ex.getMessage(),
                    "ParamStorm", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Tập payload đang dùng: toàn bộ preset đang bật, loại trùng, giữ thứ tự. */
    List<String> activePayloads() {
        return new ArrayList<>(store.activePayloads());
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
        // Preview reflects whichever sub-tab is showing: normal payloads, or OOB templates
        // (with OOBHOST substituted by the real collaborator domain when OOB is on).
        boolean oob = oobSubTabActive;
        List<String> payloads = new ArrayList<>();
        if (oob) {
            for (String t : store.activeOobTemplates()) {
                payloads.add(display(t));
            }
        } else {
            payloads.addAll(activePayloads());
        }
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
        String title = (oob ? "Active OOB payload set - " : "Active payload set - ")
                + payloads.size() + " unique";
        JDialog dialog = pane.createDialog(this, title);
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

    /**
     * Nút import tự vẽ nền + viền chấm gạch, giữ được style kể cả sau khi
     * applyThemeToComponent của Burp chạy (theme ghi đè border/background mặc định của JButton).
     */
    private static final class DropButton extends JButton {
        DropButton(String text) {
            super(text);
            setFont(getFont().deriveFont(Font.PLAIN, 11f));
            setForeground(Palette.DIM);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(20, 8, 20, 8));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Palette.FIELD);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
            g2.setColor(Palette.BORDER);
            g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 0,
                    new float[]{4f, 3f}, 0));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
