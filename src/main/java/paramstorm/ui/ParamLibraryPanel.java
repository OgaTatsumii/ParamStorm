package paramstorm.ui;

import paramstorm.core.ParamLibrary;
import paramstorm.core.ParamLocation;

import javax.swing.*;
import java.awt.*;
import java.util.StringJoiner;

/**
 * Sidebar tab "Params": kho param gom được từ các request đã nạp. Mỗi dòng là 1 param có checkbox
 * bật/tắt (có bơm khi chạy chế độ Param inject hay không), kèm vị trí từng thấy, số lần thấy và
 * giá trị mẫu. Dùng để test mass assignment — bơm các param này sang request khác.
 */
final class ParamLibraryPanel extends JPanel {

    private final ParamLibrary library;
    private final JPanel listBox = new ScrollFitPanel();
    private final JCheckBox selectAll = new JCheckBox("All params", true);
    private final JLabel countLabel = new JLabel();

    ParamLibraryPanel(ParamLibrary library, Runnable onCollect) {
        super(new BorderLayout());
        this.library = library;

        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        listBox.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        selectAll.setOpaque(false);
        selectAll.setFont(selectAll.getFont().deriveFont(Font.BOLD, 11f));
        selectAll.setToolTipText("Enable/disable every param for injection");
        selectAll.addActionListener(e -> {
            library.setAllEnabled(selectAll.isSelected());
            rebuild();
        });

        JButton collect = flatAccent("Collect from loaded");
        collect.setToolTipText("Scan every request loaded into ParamStorm and add their params here");
        collect.addActionListener(e -> {
            if (onCollect != null) {
                onCollect.run();   // the tab collects, then calls rebuild()
            }
        });

        JButton clear = flatAccent("Clear");
        clear.addActionListener(e -> {
            library.clear();
            rebuild();
        });

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actions.setOpaque(false);
        actions.add(collect);
        actions.add(clear);

        countLabel.setFont(countLabel.getFont().deriveFont(Font.PLAIN, 11f));
        countLabel.setForeground(Palette.MUTE);

        JPanel top = new JPanel(new BorderLayout());
        top.add(selectAll, BorderLayout.WEST);
        top.add(countLabel, BorderLayout.EAST);

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        header.add(top, BorderLayout.NORTH);
        header.add(actions, BorderLayout.CENTER);
        header.add(buildAddRow(), BorderLayout.SOUTH);

        add(header, BorderLayout.NORTH);
        add(new JScrollPane(listBox), BorderLayout.CENTER);
        rebuild();
    }

    /** Ô thêm param thủ công (đoán tên từ wordlist) — không có giá trị mẫu thì bơm bằng canary. */
    private JPanel buildAddRow() {
        JTextField nameField = new JTextField();
        nameField.setToolTipText("Add a param name to try (no sample value -> injected with a canary)");
        JButton add = flatAccent("+ Add");
        Runnable doAdd = () -> {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                library.addManual(name, "");
                nameField.setText("");
                rebuild();
            }
        };
        add.addActionListener(e -> doAdd.run());
        nameField.addActionListener(e -> doAdd.run());

        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.add(nameField, BorderLayout.CENTER);
        row.add(add, BorderLayout.EAST);
        return row;
    }

    /** Vẽ lại danh sách theo trạng thái hiện tại của kho. */
    void rebuild() {
        listBox.removeAll();
        for (ParamLibrary.Entry entry : library.entries()) {
            listBox.add(buildRow(entry));
            listBox.add(Box.createVerticalStrut(4));
        }
        if (library.isEmpty()) {
            JLabel empty = new JLabel("No params yet - load requests, then Collect from loaded");
            empty.setForeground(Palette.MUTE);
            empty.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
            listBox.add(empty);
        }
        countLabel.setText(library.enabledEntries().size() + " / " + library.size() + " enabled");
        listBox.revalidate();
        listBox.repaint();
    }

    private JPanel buildRow(ParamLibrary.Entry entry) {
        JCheckBox checkbox = new JCheckBox(entry.name(), entry.isEnabled());
        checkbox.setOpaque(false);
        checkbox.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        checkbox.addActionListener(e -> {
            library.setEnabled(entry.name(), checkbox.isSelected());
            countLabel.setText(library.enabledEntries().size() + " / " + library.size() + " enabled");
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

        TruncatingLabel meta = new TruncatingLabel();
        meta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        meta.setForeground(Palette.MUTE);
        meta.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 6));
        meta.setFullText(metaText(entry));

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Palette.BORDER),
                BorderFactory.createEmptyBorder(4, 6, 5, 4)));
        card.setBackground(Palette.FIELD);
        card.setAlignmentX(LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        card.add(head, BorderLayout.NORTH);
        card.add(meta, BorderLayout.CENTER);
        return card;
    }

    private static String metaText(ParamLibrary.Entry entry) {
        StringJoiner locs = new StringJoiner("/");
        for (ParamLocation loc : entry.locations()) {
            locs.add(shortLoc(loc));
        }
        String where = locs.length() == 0 ? "manual" : locs.toString();
        String sample = entry.sampleValue().isBlank() ? "(canary)" : "=" + entry.sampleValue();
        return where + " - seen " + entry.seenCount() + "  " + sample;
    }

    private static String shortLoc(ParamLocation loc) {
        return switch (loc) {
            case QUERY -> "query";
            case FORM_BODY -> "form";
            case JSON_BODY -> "json";
            case MULTIPART_FIELD -> "multipart";
            default -> loc.name().toLowerCase();
        };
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
