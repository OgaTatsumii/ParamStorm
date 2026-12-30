package paramstorm.ui;

import paramstorm.core.ParamLibrary;
import paramstorm.core.ParamLocation;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Sidebar tab "Param Store": kho param UNIQUE (theo tên). Nạp bằng cách chọn 1 request rồi tick
 * các param của nó để đưa vào kho; value của từng param chỉnh được ngay tại đây (dùng khi inject).
 */
final class ParamLibraryPanel extends JPanel {

    /** Lề ngang chung cho mọi section -> các khối thẳng hàng nhau. */
    private static final int PAD = 12;

    /** 1 request đã nạp (để chọn làm nguồn param). */
    record Ref(String key, String label) { }

    /** 1 param bóc được từ request nguồn: tên + value mẫu + vị trí. */
    record Hit(String name, String value, ParamLocation location) { }

    /** Nguồn dữ liệu do tab cung cấp: danh sách request đã nạp + param của từng request. */
    interface Source {
        List<Ref> requests();
        List<Hit> paramsOf(String key);
    }

    private final ParamLibrary library;
    private final Source source;
    /** Báo cho tab biết kho param đổi (thêm/xoá/sửa value/bật-tắt) để lưu project. */
    private final Runnable onChanged;

    private final JComboBox<String> requestCombo = new JComboBox<>();
    private final List<String> requestKeys = new java.util.ArrayList<>();
    private final JPanel pickerBox = new ScrollFitPanel();
    private final Map<JCheckBox, Hit> pickerHits = new LinkedHashMap<>();

    private final JPanel listBox = new ScrollFitPanel();
    private final JLabel countLabel = new JLabel();

    ParamLibraryPanel(ParamLibrary library, Runnable onCollectAll, Source source, Runnable onChanged) {
        super(new BorderLayout());
        this.library = library;
        this.source = source;
        this.onChanged = onChanged == null ? () -> { } : onChanged;

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(buildAddFromRequest(onCollectAll));
        top.add(buildAddByName());

        add(top, BorderLayout.NORTH);
        add(buildStore(), BorderLayout.CENTER);

        refreshRequests();
        rebuild();
    }

    // ---------------------------------------------------- Nạp từ request đã chọn

    private JPanel buildAddFromRequest(Runnable onCollectAll) {
        requestCombo.addActionListener(e -> refreshPicker());
        requestCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));

        pickerBox.setOpaque(false);
        pickerBox.setLayout(new BoxLayout(pickerBox, BoxLayout.Y_AXIS));
        pickerBox.setBorder(BorderFactory.createEmptyBorder(5, 7, 5, 7));
        JScrollPane pickerScroll = new JScrollPane(pickerBox);
        pickerScroll.setBorder(BorderFactory.createLineBorder(Palette.LINE));
        pickerScroll.getViewport().setBackground(Palette.FIELD);
        pickerScroll.setPreferredSize(new Dimension(10, 104));
        pickerScroll.setMinimumSize(new Dimension(10, 104));
        pickerScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 104));

        JButton addSelected = pill("Add selected", true);
        addSelected.setToolTipText("Add the ticked params to the store");
        addSelected.addActionListener(e -> addPicked());

        JButton allLoaded = pill("All loaded", false);
        allLoaded.setToolTipText("Add every param from every loaded request");
        allLoaded.addActionListener(e -> {
            if (onCollectAll != null) {
                onCollectAll.run();
            }
        });

        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        actions.add(addSelected, BorderLayout.WEST);
        actions.add(allLoaded, BorderLayout.EAST);

        return section("Add from request", requestCombo, strut(7), pickerScroll, strut(8), actions);
    }

    // ------------------------------------------- Thêm thủ công theo tên (hidden)

    private JPanel buildAddByName() {
        JTextField nameField = new JTextField();
        nameField.setToolTipText("Param name to try (hidden-param guess)");
        nameField.setPreferredSize(new Dimension(10, 25));

        JTextField valueField = new JTextField();
        valueField.setToolTipText("Value to inject (blank -> canary)");
        valueField.setPreferredSize(new Dimension(76, 25));

        JButton add = pill("+", false);
        add.setToolTipText("Add this param to the store");
        add.setPreferredSize(new Dimension(34, 25));

        Runnable doAdd = () -> {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                library.addParam(name, valueField.getText().trim(), null);
                nameField.setText("");
                valueField.setText("");
                rebuild();
                onChanged.run();
                nameField.requestFocusInWindow();
            }
        };
        add.addActionListener(e -> doAdd.run());
        nameField.addActionListener(e -> doAdd.run());
        valueField.addActionListener(e -> doAdd.run());

        JPanel right = new JPanel(new BorderLayout(6, 0));
        right.setOpaque(false);
        right.add(valueField, BorderLayout.WEST);
        right.add(add, BorderLayout.EAST);

        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 25));
        row.add(nameField, BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);

        return section("Add by name", row);
    }

    // -------------------------------------------------------- Kho param unique

    private JPanel buildStore() {
        listBox.setOpaque(false);
        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        listBox.setBorder(BorderFactory.createEmptyBorder(8, PAD, 8, PAD));

        JButton clear = linkButton("Clear");
        clear.setToolTipText("Remove every stored param");
        clear.addActionListener(e -> {
            library.clear();
            rebuild();
            onChanged.run();
        });

        countLabel.setFont(countLabel.getFont().deriveFont(Font.PLAIN, 11f));
        countLabel.setForeground(Palette.MUTE);

        JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        east.setOpaque(false);
        east.add(countLabel);
        east.add(clear);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.setBorder(BorderFactory.createEmptyBorder(10, PAD, 8, PAD - 4));
        head.add(sectionLabel("Stored params"), BorderLayout.WEST);
        head.add(east, BorderLayout.EAST);

        JScrollPane listScroll = new JScrollPane(listBox);
        listScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.LINE));
        listScroll.getViewport().setOpaque(false);
        listScroll.setOpaque(false);

        JPanel store = new JPanel(new BorderLayout());
        store.setOpaque(false);
        store.add(head, BorderLayout.NORTH);
        store.add(listScroll, BorderLayout.CENTER);
        return store;
    }

    /** Nạp lại combo request (giữ lựa chọn cũ nếu còn). */
    void refreshRequests() {
        String prev = requestKeys.isEmpty() || requestCombo.getSelectedIndex() < 0
                ? null : requestKeys.get(requestCombo.getSelectedIndex());
        requestKeys.clear();
        requestCombo.removeAllItems();
        for (Ref r : source.requests()) {
            requestKeys.add(r.key());
            requestCombo.addItem(r.label());
        }
        if (requestKeys.isEmpty()) {
            refreshPicker();
            return;
        }
        int idx = prev == null ? 0 : Math.max(0, requestKeys.indexOf(prev));
        requestCombo.setSelectedIndex(idx);   // kéo theo refreshPicker()
    }

    /** Hiện param của request đang chọn thành danh sách tick để thêm vào kho. */
    private void refreshPicker() {
        pickerBox.removeAll();
        pickerHits.clear();
        int idx = requestCombo.getSelectedIndex();
        if (idx >= 0 && idx < requestKeys.size()) {
            List<Hit> hits = source.paramsOf(requestKeys.get(idx));
            if (hits.isEmpty()) {
                pickerBox.add(mutedLabel("No fuzzable param in this request"));
            }
            for (Hit h : hits) {
                JCheckBox cb = new JCheckBox(h.name());
                cb.setOpaque(false);
                cb.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
                cb.setAlignmentX(LEFT_ALIGNMENT);
                String val = h.value() == null || h.value().isBlank() ? "(no value)" : h.value();
                cb.setToolTipText(shortLoc(h.location()) + "  =  " + val);
                pickerHits.put(cb, h);
                pickerBox.add(cb);
            }
        } else {
            pickerBox.add(mutedLabel("Load a request first"));
        }
        pickerBox.revalidate();
        pickerBox.repaint();
    }

    private void addPicked() {
        int added = 0;
        for (Map.Entry<JCheckBox, Hit> e : pickerHits.entrySet()) {
            if (e.getKey().isSelected()) {
                Hit h = e.getValue();
                library.addParam(h.name(), h.value(), h.location());
                added++;
            }
        }
        if (added > 0) {
            rebuild();
            onChanged.run();
        }
    }

    /** Vẽ lại kho param + đồng bộ combo request. */
    void rebuild() {
        refreshRequests();
        listBox.removeAll();
        boolean first = true;
        for (ParamLibrary.Entry entry : library.entries()) {
            if (!first) {
                listBox.add(Box.createVerticalStrut(6));
            }
            listBox.add(buildStoredRow(entry));
            first = false;
        }
        if (library.isEmpty()) {
            listBox.add(mutedLabel("Empty - pick a request above and add its params"));
        }
        updateCount();
        listBox.revalidate();
        listBox.repaint();
    }

    private void updateCount() {
        countLabel.setText(library.enabledEntries().size() + " / " + library.size() + " on");
    }

    private JPanel buildStoredRow(ParamLibrary.Entry entry) {
        JCheckBox checkbox = new JCheckBox(entry.name(), entry.isEnabled());
        checkbox.setOpaque(false);
        checkbox.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        checkbox.setToolTipText(metaText(entry));
        checkbox.addActionListener(e -> {
            library.setEnabled(entry.name(), checkbox.isSelected());
            updateCount();
            onChanged.run();
        });

        JButton remove = new JButton("\u2715");
        remove.setToolTipText("Remove this param");
        remove.setForeground(Palette.MUTE);
        remove.setFont(remove.getFont().deriveFont(Font.BOLD, 11f));
        remove.setMargin(new Insets(0, 4, 0, 4));
        remove.setFocusPainted(false);
        remove.setContentAreaFilled(false);
        remove.setBorderPainted(false);
        remove.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        remove.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseEntered(java.awt.event.MouseEvent e) { remove.setForeground(Palette.ERR_TEXT); }
            @Override public void mouseExited(java.awt.event.MouseEvent e) { remove.setForeground(Palette.MUTE); }
        });
        remove.addActionListener(e -> {
            library.remove(entry.name());
            rebuild();
            onChanged.run();
        });

        JLabel loc = new JLabel(metaText(entry));
        loc.setForeground(Palette.MUTE);
        loc.setFont(loc.getFont().deriveFont(Font.PLAIN, 10f));

        JPanel head = new JPanel(new BorderLayout(6, 0));
        head.setOpaque(false);
        head.add(checkbox, BorderLayout.CENTER);
        head.add(remove, BorderLayout.EAST);

        JTextField valueField = new JTextField(entry.sampleValue());
        valueField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        valueField.setToolTipText("Value injected for this param (blank -> canary)");
        valueField.getDocument().addDocumentListener(new DocumentListener() {
            private void sync() { library.setValue(entry.name(), valueField.getText()); onChanged.run(); }
            @Override public void insertUpdate(DocumentEvent e) { sync(); }
            @Override public void removeUpdate(DocumentEvent e) { sync(); }
            @Override public void changedUpdate(DocumentEvent e) { sync(); }
        });

        JLabel valLabel = new JLabel("val");
        valLabel.setForeground(Palette.MUTE);
        valLabel.setFont(valLabel.getFont().deriveFont(Font.PLAIN, 10f));
        JPanel valRow = new JPanel(new BorderLayout(6, 0));
        valRow.setOpaque(false);
        valRow.setBorder(BorderFactory.createEmptyBorder(5, 2, 1, 2));
        valRow.add(valLabel, BorderLayout.WEST);
        valRow.add(valueField, BorderLayout.CENTER);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(loc, BorderLayout.NORTH);
        body.add(valRow, BorderLayout.CENTER);

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Palette.LINE),
                BorderFactory.createEmptyBorder(6, 8, 8, 6)));
        card.setBackground(Palette.FIELD);
        card.setAlignmentX(LEFT_ALIGNMENT);
        card.add(head, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
        return card;
    }

    private static String metaText(ParamLibrary.Entry entry) {
        StringJoiner locs = new StringJoiner(" / ");
        for (ParamLocation loc : entry.locations()) {
            locs.add(shortLoc(loc));
        }
        String where = locs.length() == 0 ? "manual" : locs.toString();
        return where + " \u00b7 seen " + entry.seenCount();
    }

    private static String shortLoc(ParamLocation loc) {
        if (loc == null) {
            return "manual";
        }
        return switch (loc) {
            case QUERY -> "query";
            case FORM_BODY -> "form";
            case JSON_BODY -> "json";
            case MULTIPART_FIELD -> "multipart";
            default -> loc.name().toLowerCase();
        };
    }

    // --------------------------------------------------------------- helpers

    /** Khối đồng nhất: header muted + nội dung, lề ngang PAD, 1px line dưới đáy. */
    private static JPanel section(String title, Component... body) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                BorderFactory.createEmptyBorder(10, PAD, 12, PAD)));
        JLabel header = sectionLabel(title);
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 7, 0));
        p.add(header);
        for (Component c : body) {
            if (c instanceof JComponent jc) {
                jc.setAlignmentX(LEFT_ALIGNMENT);
            }
            p.add(c);
        }
        return p;
    }

    private static Component strut(int h) {
        return Box.createVerticalStrut(h);
    }

    private static JLabel sectionLabel(String text) {
        JLabel l = new JLabel(text.toUpperCase());
        l.setAlignmentX(LEFT_ALIGNMENT);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 10.5f));
        l.setForeground(Palette.MUTE);
        return l;
    }

    private static JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(Palette.MUTE);
        l.setAlignmentX(LEFT_ALIGNMENT);
        l.setFont(l.getFont().deriveFont(Font.PLAIN, 11.5f));
        l.setBorder(BorderFactory.createEmptyBorder(6, 2, 6, 2));
        return l;
    }

    /** Link chữ muted (vd Clear) - nhẹ, không viền. */
    private static JButton linkButton(String text) {
        JButton b = new JButton(text);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setMargin(new Insets(0, 2, 0, 2));
        b.setForeground(Palette.DIM);
        b.setFont(b.getFont().deriveFont(Font.PLAIN, 11f));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseEntered(java.awt.event.MouseEvent e) { b.setForeground(Palette.ACCENT); }
            @Override public void mouseExited(java.awt.event.MouseEvent e) { b.setForeground(Palette.DIM); }
        });
        return b;
    }

    private static JButton pill(String text, boolean filled) {
        return new PillButton(text, filled);
    }

    /** Nút bo tròn mềm, cùng ngôn ngữ với AccentButton của tab. */
    private static final class PillButton extends JButton {

        private final boolean filled;

        PillButton(String text, boolean filled) {
            super(text);
            this.filled = filled;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(5, 13, 5, 13));
            setFont(getFont().deriveFont(Font.BOLD, 11f));
            setForeground(filled ? Color.WHITE : Palette.ACCENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color base = filled ? Palette.ACCENT : Palette.ACCENT_SOFT;
            if (!isEnabled()) {
                base = Palette.MUTE;
            } else if (getModel().isPressed()) {
                base = base.darker();
            } else if (getModel().isRollover()) {
                base = filled ? Palette.ACCENT.brighter() : Palette.ACCENT_SOFT.brighter();
            }
            g2.setColor(base);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            if (!filled) {
                g2.setColor(Palette.ACCENT);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
