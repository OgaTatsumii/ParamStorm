package paramstorm.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * Sidebar tab "Requests": mỗi request là 1 card có checkbox riêng (có bắn hay không khi
 * Fuzz) + click vào dòng để lọc bảng kết quả theo request đó và mở rộng xem param.
 * Trong phần mở rộng, tick chọn param cụ thể muốn fuzz; không tick param nào nghĩa là
 * fuzz toàn bộ param bóc được của request đó (hành vi mặc định).
 */
final class RequestsPanel extends JPanel {

    /** Một request đã nạp vào tool, cùng danh sách tên param (query) bóc được. */
    record Entry(String key, String method, String lib, String path, List<String> paramNames) {
        int fuzzPoints() {
            return paramNames.size();
        }
    }

    private final JPanel listBox = new ScrollFitPanel();
    private final JCheckBox selectAll = new JCheckBox("All requests", true);
    private final Consumer<String> onSelect;
    private final Consumer<String> onRemove;
    private ToIntFunction<String> counter = key -> 0;

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Boolean> included = new LinkedHashMap<>();
    private final Map<String, Set<String>> selectedParams = new LinkedHashMap<>();
    private final Map<String, JCheckBox> includeCheckboxes = new LinkedHashMap<>();
    private final Map<String, JLabel> countLabels = new LinkedHashMap<>();
    private final Map<String, JPanel> cardsByKey = new LinkedHashMap<>();
    private String selectedKey;
    /** Báo cho tab biết có thay đổi (include / chọn param) để lưu project. */
    private Runnable onChanged = () -> { };

    RequestsPanel(Consumer<String> onSelect, Consumer<String> onRemove) {
        super(new BorderLayout());
        this.onSelect = onSelect;
        this.onRemove = onRemove;

        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        listBox.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        selectAll.setOpaque(false);
        selectAll.setFont(selectAll.getFont().deriveFont(Font.BOLD, 11f));
        selectAll.addActionListener(e -> {
            boolean on = selectAll.isSelected();
            for (String key : entries.keySet()) {
                included.put(key, on);
                JCheckBox cb = includeCheckboxes.get(key);
                if (cb != null) {
                    cb.setSelected(on);
                }
            }
            onChanged.run();
        });

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        header.add(selectAll, BorderLayout.WEST);

        add(header, BorderLayout.NORTH);
        add(new JScrollPane(listBox), BorderLayout.CENTER);
    }

    /** Nguồn đếm số dòng kết quả cho mỗi request. */
    void setCounter(ToIntFunction<String> counter) {
        this.counter = counter;
    }

    void setOnChanged(Runnable r) {
        this.onChanged = r == null ? () -> { } : r;
    }

    void addEntry(Entry entry) {
        addEntry(entry, true, Set.of());
    }

    /** Nạp 1 request kèm trạng thái include + param đã chọn (dùng khi khôi phục project). */
    void addEntry(Entry entry, boolean includedFlag, java.util.Collection<String> selParams) {
        entries.put(entry.key(), entry);
        included.put(entry.key(), includedFlag);
        selectedParams.put(entry.key(), new LinkedHashSet<>(selParams == null ? Set.of() : selParams));

        listBox.add(buildCard(entry));
        listBox.add(Box.createVerticalStrut(5));
        listBox.revalidate();
        listBox.repaint();
    }

    boolean isIncluded(String key) {
        return Boolean.TRUE.equals(included.get(key));
    }

    /** Xoá sạch mọi request (dùng khi chuyển project). */
    void clearAll() {
        entries.clear();
        included.clear();
        selectedParams.clear();
        includeCheckboxes.clear();
        countLabels.clear();
        cardsByKey.clear();
        selectedKey = null;
        selectAll.setSelected(true);
        listBox.removeAll();
        listBox.revalidate();
        listBox.repaint();
    }

    /** Remove a loaded request (and its card). Clears the filter if it was the selected one. */
    void removeEntry(String key) {
        if (!entries.containsKey(key)) {
            return;
        }
        entries.remove(key);
        included.remove(key);
        selectedParams.remove(key);
        includeCheckboxes.remove(key);
        countLabels.remove(key);
        cardsByKey.remove(key);
        if (key.equals(selectedKey)) {
            selectedKey = null;
            onSelect.accept(null);   // drop the request filter
        }
        rebuildList();
        if (onRemove != null) {
            onRemove.accept(key);    // let the tab drop results + selection points
        }
    }

    private void rebuildList() {
        listBox.removeAll();
        for (Entry e : entries.values()) {
            listBox.add(buildCard(e));
            listBox.add(Box.createVerticalStrut(5));
        }
        listBox.revalidate();
        listBox.repaint();
        refreshCounts();
        refreshHighlight();
    }

    List<Entry> entries() {
        return new ArrayList<>(entries.values());
    }

    int requestCount() {
        return entries.size();
    }

    /** Request đang được tick để bắn khi Start Fuzz, theo thứ tự nạp vào. */
    List<Entry> includedEntries() {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (Boolean.TRUE.equals(included.get(e.key()))) {
                out.add(e);
            }
        }
        return out;
    }

    /** Param được chọn riêng cho request này; rỗng = fuzz toàn bộ param bóc được. */
    Set<String> selectedParamsFor(String key) {
        return selectedParams.getOrDefault(key, Set.of());
    }

    /** Bỏ highlight lọc theo request (gọi khi người dùng xoá chip filter). */
    void clearFilterHighlight() {
        selectedKey = null;
        refreshHighlight();
    }

    void refreshCounts() {
        for (Map.Entry<String, JLabel> e : countLabels.entrySet()) {
            e.getValue().setText(String.valueOf(counter.applyAsInt(e.getKey())));
        }
    }

    private void refreshHighlight() {
        for (Map.Entry<String, JPanel> e : cardsByKey.entrySet()) {
            boolean selected = e.getKey().equals(selectedKey);
            e.getValue().setBackground(selected ? Palette.SELECTION : Palette.FIELD);
        }
    }

    private JPanel buildCard(Entry entry) {
        String key = entry.key();
        boolean hasParams = entry.fuzzPoints() > 0;

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createLineBorder(Palette.BORDER));
        card.setBackground(Palette.FIELD);
        card.setAlignmentX(LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        cardsByKey.put(key, card);

        JCheckBox include = new JCheckBox();
        include.setSelected(Boolean.TRUE.equals(included.getOrDefault(key, true)));
        include.setOpaque(false);
        include.setToolTipText("Include this request when fuzzing");
        include.addActionListener(e -> {
            included.put(key, include.isSelected());
            if (!include.isSelected()) {
                selectAll.setSelected(false);
            }
            onChanged.run();
        });
        includeCheckboxes.put(key, include);

        JLabel chip = new JLabel(entry.method());
        chip.setOpaque(true);
        chip.setForeground(Color.WHITE);
        chip.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
        chip.setBorder(BorderFactory.createEmptyBorder(1, 5, 1, 5));
        chip.setBackground(Palette.STATUS_2XX);

        TruncatingLabel name = new TruncatingLabel();
        name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));
        name.setFullText(entry.lib());

        JPanel titleRow = new JPanel(new BorderLayout(5, 0));
        titleRow.setOpaque(false);
        titleRow.add(chip, BorderLayout.WEST);
        titleRow.add(name, BorderLayout.CENTER);

        JLabel count = new JLabel();
        count.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        count.setForeground(Palette.MUTE);
        countLabels.put(key, count);

        JLabel caret = new JLabel(hasParams ? ">" : "");
        caret.setForeground(Palette.MUTE);

        JButton remove = new JButton("\u2715");   // multiplication X ("remove")
        remove.setToolTipText("Remove this request");
        remove.setForeground(Palette.ERR_TEXT);
        remove.setFont(remove.getFont().deriveFont(Font.BOLD, 11f));
        remove.setMargin(new Insets(0, 4, 0, 4));
        remove.setFocusPainted(false);
        remove.setContentAreaFilled(false);
        remove.setBorderPainted(false);
        remove.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        remove.addActionListener(e -> removeEntry(key));

        JPanel trailing = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        trailing.setOpaque(false);
        trailing.add(count);
        trailing.add(caret);
        trailing.add(remove);

        JPanel header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 8));
        header.add(include, BorderLayout.WEST);
        header.add(titleRow, BorderLayout.CENTER);
        header.add(trailing, BorderLayout.EAST);

        TruncatingLabel pathLabel = new TruncatingLabel();
        pathLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        pathLabel.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 8));
        if (hasParams) {
            pathLabel.setForeground(Palette.MUTE);
            pathLabel.setFullText(entry.path());
        } else {
            pathLabel.setForeground(Palette.STATUS_4XX);
            pathLabel.setFullText("No fuzzable param found");
        }

        JPanel body = buildParamBody(entry);
        body.setVisible(false);

        JPanel centerStack = new JPanel();
        centerStack.setOpaque(false);
        centerStack.setLayout(new BoxLayout(centerStack, BoxLayout.Y_AXIS));
        centerStack.add(pathLabel);
        centerStack.add(body);

        MouseAdapter selectAndExpand = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                selectedKey = key;
                refreshHighlight();
                onSelect.accept(key);
                if (hasParams) {
                    boolean open = !body.isVisible();
                    body.setVisible(open);
                    caret.setText(open ? "v" : ">");
                    card.revalidate();
                }
            }
        };
        header.addMouseListener(selectAndExpand);
        pathLabel.addMouseListener(selectAndExpand);

        card.add(header, BorderLayout.NORTH);
        card.add(centerStack, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildParamBody(Entry entry) {
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Palette.LINE));

        JLabel hint = new JLabel("Leave unchecked to fuzz all params");
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 10f));
        hint.setForeground(Palette.MUTE);
        hint.setBorder(BorderFactory.createEmptyBorder(4, 10, 2, 6));
        list.add(hint);

        for (String param : entry.paramNames()) {
            list.add(buildParamRow(entry.key(), param));
        }
        return list;
    }

    private JPanel buildParamRow(String requestKey, String param) {
        JCheckBox checkbox = new JCheckBox(param);
        checkbox.setOpaque(false);
        checkbox.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        checkbox.setSelected(selectedParams.getOrDefault(requestKey, Set.of()).contains(param));
        checkbox.addActionListener(e -> {
            Set<String> set = selectedParams.computeIfAbsent(requestKey, k -> new LinkedHashSet<>());
            if (checkbox.isSelected()) {
                set.add(param);
            } else {
                set.remove(param);
            }
            onChanged.run();
        });

        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 6));
        row.add(checkbox, BorderLayout.CENTER);
        return row;
    }
}
