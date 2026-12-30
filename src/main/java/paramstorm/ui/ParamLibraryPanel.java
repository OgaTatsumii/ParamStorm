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

    private final JComboBox<String> requestCombo = new JComboBox<>();
    private final List<String> requestKeys = new java.util.ArrayList<>();
    private final JPanel pickerBox = new ScrollFitPanel();
    private final Map<JCheckBox, Hit> pickerHits = new LinkedHashMap<>();

    private final JPanel listBox = new ScrollFitPanel();
    private final JLabel countLabel = new JLabel();

    ParamLibraryPanel(ParamLibrary library, Runnable onCollectAll, Source source) {
        super(new BorderLayout());
        this.library = library;
        this.source = source;

        // ---- Nạp: chọn request -> tick param -> Add ----
        requestCombo.addActionListener(e -> refreshPicker());
        pickerBox.setLayout(new BoxLayout(pickerBox, BoxLayout.Y_AXIS));
        pickerBox.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        JScrollPane pickerScroll = new JScrollPane(pickerBox);
        pickerScroll.setPreferredSize(new Dimension(0, 120));
        pickerScroll.setBorder(BorderFactory.createLineBorder(Palette.BORDER));

        JButton addSelected = flatAccent("Add selected to store");
        addSelected.addActionListener(e -> addPicked());

        JPanel addFrom = new JPanel();
        addFrom.setLayout(new BoxLayout(addFrom, BoxLayout.Y_AXIS));
        addFrom.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.BORDER),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        addFrom.add(sectionLabel("Add from request"));
        requestCombo.setAlignmentX(LEFT_ALIGNMENT);
        requestCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        addFrom.add(requestCombo);
        addFrom.add(Box.createVerticalStrut(5));
        pickerScroll.setAlignmentX(LEFT_ALIGNMENT);
        addFrom.add(pickerScroll);
        addFrom.add(Box.createVerticalStrut(5));
        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        addRow.setOpaque(false);
        addRow.setAlignmentX(LEFT_ALIGNMENT);
        addRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        addRow.add(addSelected);
        JButton collectAll = flatAccent("All loaded");
        collectAll.setToolTipText("Add every param from every loaded request");
        collectAll.addActionListener(e -> {
            if (onCollectAll != null) {
                onCollectAll.run();
            }
        });
        addRow.add(collectAll);
        addFrom.add(addRow);

        // ---- Thêm thủ công theo tên (đoán hidden param) ----
        JPanel manual = buildManualRow();

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(addFrom);
        top.add(manual);

        // ---- Kho param unique ----
        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        listBox.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        JButton clear = flatAccent("Clear");
        clear.addActionListener(e -> {
            library.clear();
            rebuild();
        });
        JPanel storeHead = new JPanel(new BorderLayout());
        storeHead.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                BorderFactory.createEmptyBorder(6, 10, 6, 8)));
        JLabel storeTitle = sectionLabel("Stored params");
        storeHead.add(storeTitle, BorderLayout.WEST);
        countLabel.setFont(countLabel.getFont().deriveFont(Font.PLAIN, 11f));
        countLabel.setForeground(Palette.MUTE);
        JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        east.setOpaque(false);
        east.add(countLabel);
        east.add(clear);
        storeHead.add(east, BorderLayout.EAST);

        JPanel store = new JPanel(new BorderLayout());
        store.add(storeHead, BorderLayout.NORTH);
        store.add(new JScrollPane(listBox), BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);
        add(store, BorderLayout.CENTER);

        refreshRequests();
        rebuild();
    }

    private JPanel buildManualRow() {
        JTextField nameField = new JTextField();
        nameField.setToolTipText("Add a param name to try (hidden-param guess)");
        JTextField valueField = new JTextField();
        valueField.setToolTipText("Value to inject (blank -> canary)");
        valueField.setColumns(6);
        JButton add = flatAccent("+");
        Runnable doAdd = () -> {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                library.addParam(name, valueField.getText().trim(), null);
                nameField.setText("");
                valueField.setText("");
                rebuild();
            }
        };
        add.addActionListener(e -> doAdd.run());
        nameField.addActionListener(e -> doAdd.run());
        valueField.addActionListener(e -> doAdd.run());

        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
        JPanel fields = new JPanel(new BorderLayout(6, 0));
        fields.setOpaque(false);
        fields.add(nameField, BorderLayout.CENTER);
        fields.add(valueField, BorderLayout.EAST);
        row.add(sectionLabel("Add by name"), BorderLayout.NORTH);
        row.add(fields, BorderLayout.CENTER);
        row.add(add, BorderLayout.EAST);
        return row;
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
        }
    }

    /** Vẽ lại kho param + đồng bộ combo request. */
    void rebuild() {
        refreshRequestsQuietly();
        listBox.removeAll();
        for (ParamLibrary.Entry entry : library.entries()) {
            listBox.add(buildStoredRow(entry));
            listBox.add(Box.createVerticalStrut(4));
        }
        if (library.isEmpty()) {
            listBox.add(mutedLabel("Empty - pick a request above and add its params"));
        }
        countLabel.setText(library.enabledEntries().size() + " / " + library.size() + " on");
        listBox.revalidate();
        listBox.repaint();
    }

    /** rebuild() cũng cần combo mới nhưng không được vòng lặp; tách riêng để gọi an toàn. */
    private void refreshRequestsQuietly() {
        refreshRequests();
    }

    private JPanel buildStoredRow(ParamLibrary.Entry entry) {
        JCheckBox checkbox = new JCheckBox(entry.name(), entry.isEnabled());
        checkbox.setOpaque(false);
        checkbox.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        checkbox.setToolTipText(metaText(entry));
        checkbox.addActionListener(e -> {
            library.setEnabled(entry.name(), checkbox.isSelected());
            countLabel.setText(library.enabledEntries().size() + " / " + library.size() + " on");
        });

        JButton remove = new JButton("\u2715");
        remove.setToolTipText("Remove this param");
        remove.setForeground(Palette.ERR_TEXT);
        remove.setFont(remove.getFont().deriveFont(Font.BOLD, 11f));
        remove.setMargin(new Insets(0, 4, 0, 4));
        remove.setFocusPainted(false);
        remove.setContentAreaFilled(false);
        remove.setBorderPainted(false);
        remove.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        remove.addActionListener(e -> {
            library.remove(entry.name());
            rebuild();
        });

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(checkbox, BorderLayout.CENTER);
        head.add(remove, BorderLayout.EAST);

        JTextField valueField = new JTextField(entry.sampleValue());
        valueField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        valueField.setToolTipText("Value injected for this param (blank -> canary)");
        valueField.getDocument().addDocumentListener(new DocumentListener() {
            private void sync() { library.setValue(entry.name(), valueField.getText()); }
            @Override public void insertUpdate(DocumentEvent e) { sync(); }
            @Override public void removeUpdate(DocumentEvent e) { sync(); }
            @Override public void changedUpdate(DocumentEvent e) { sync(); }
        });

        JLabel valLabel = new JLabel("val ");
        valLabel.setForeground(Palette.MUTE);
        valLabel.setFont(valLabel.getFont().deriveFont(Font.PLAIN, 11f));
        JPanel valRow = new JPanel(new BorderLayout(4, 0));
        valRow.setOpaque(false);
        valRow.setBorder(BorderFactory.createEmptyBorder(3, 20, 0, 0));
        valRow.add(valLabel, BorderLayout.WEST);
        valRow.add(valueField, BorderLayout.CENTER);

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Palette.BORDER),
                BorderFactory.createEmptyBorder(4, 6, 6, 4)));
        card.setBackground(Palette.FIELD);
        card.setAlignmentX(LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        card.add(head, BorderLayout.NORTH);
        card.add(valRow, BorderLayout.CENTER);
        return card;
    }

    private static String metaText(ParamLibrary.Entry entry) {
        StringJoiner locs = new StringJoiner("/");
        for (ParamLocation loc : entry.locations()) {
            locs.add(shortLoc(loc));
        }
        String where = locs.length() == 0 ? "manual" : locs.toString();
        return where + " - seen " + entry.seenCount();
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

    private static JLabel sectionLabel(String text) {
        JLabel l = new JLabel(text);
        l.setAlignmentX(LEFT_ALIGNMENT);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 11f));
        l.setForeground(Palette.MUTE);
        return l;
    }

    private static JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(Palette.MUTE);
        l.setAlignmentX(LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        return l;
    }

    private static JButton flatAccent(String text) {
        JButton b = new JButton(text);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setForeground(Palette.ACCENT);
        b.setFont(b.getFont().deriveFont(Font.BOLD, 11f));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }
}
