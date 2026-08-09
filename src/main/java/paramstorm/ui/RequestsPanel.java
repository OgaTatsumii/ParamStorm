package paramstorm.ui;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * Sidebar tab "Requests": dòng đầu là "All requests", dưới là từng request đã nạp.
 * Chọn một dòng sẽ đặt bộ lọc theo requestKey (null = tất cả).
 */
final class RequestsPanel extends JPanel {

    /**
     * Một request đã nạp vào tool.
     *
     * @param fuzzPoints số param bóc được; 0 nghĩa là không có gì để fuzz
     */
    record Entry(String key, String method, String lib, String path, int fuzzPoints) {
    }

    private final DefaultListModel<Entry> model = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(model);
    private final Consumer<String> onSelect;
    private ToIntFunction<String> counter = key -> 0;

    private static final Entry ALL = new Entry(null, "ALL", "All requests", "Xem tat ca ket qua", -1);

    RequestsPanel(Consumer<String> onSelect) {
        super(new BorderLayout());
        this.onSelect = onSelect;

        model.addElement(ALL);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new EntryRenderer());
        list.setSelectedIndex(0);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                Entry selected = list.getSelectedValue();
                onSelect.accept(selected == null ? null : selected.key());
            }
        });

        add(new JScrollPane(list), BorderLayout.CENTER);
    }

    /** Nguồn đếm số dòng kết quả cho mỗi request (null key = tổng). */
    void setCounter(ToIntFunction<String> counter) {
        this.counter = counter;
    }

    /** Cài lại renderer sau khi theme của Burp chạy (theme ghi đè renderer mặc định). */
    void installRenderer() {
        list.setCellRenderer(new EntryRenderer());
    }

    void addEntry(Entry entry) {
        model.addElement(entry);
    }

    List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (int i = 1; i < model.size(); i++) {
            out.add(model.get(i));
        }
        return out;
    }

    int requestCount() {
        return model.size() - 1;
    }

    void selectAll() {
        list.setSelectedIndex(0);
    }

    void refreshCounts() {
        list.repaint();
    }

    /** Dòng: chip method + tên lib + số kết quả, dòng dưới là path. */
    private final class EntryRenderer extends JPanel implements ListCellRenderer<Entry> {

        private final JLabel chip = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel count = new JLabel();
        private final JLabel path = new JLabel();

        EntryRenderer() {
            super(new BorderLayout(0, 1));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, Palette.LINE),
                    BorderFactory.createEmptyBorder(5, 8, 5, 8)));

            chip.setOpaque(true);
            chip.setForeground(Color.WHITE);
            chip.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
            chip.setBorder(BorderFactory.createEmptyBorder(1, 5, 1, 5));
            name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));
            count.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            count.setForeground(Palette.MUTE);
            path.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            path.setForeground(Palette.MUTE);

            JPanel top = new JPanel(new BorderLayout(6, 0));
            top.setOpaque(false);
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
            left.setOpaque(false);
            left.add(chip);
            left.add(name);
            top.add(left, BorderLayout.CENTER);
            top.add(count, BorderLayout.EAST);

            add(top, BorderLayout.NORTH);
            add(path, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> jList, Entry value,
                                                      int index, boolean selected, boolean focused) {
            chip.setText(value.method());
            chip.setBackground(value.key() == null ? Palette.STATUS_3XX : Palette.STATUS_2XX);
            name.setText(value.lib());

            // Không có param nào thì nói thẳng, đừng để người dùng ngồi đoán vì sao bảng trống.
            if (value.fuzzPoints() == 0) {
                count.setText("no params");
                count.setForeground(Palette.STATUS_4XX);
                path.setText("Khong co query param de fuzz");
                path.setForeground(Palette.STATUS_4XX);
            } else {
                count.setText(String.valueOf(counter.applyAsInt(value.key())));
                count.setForeground(Palette.MUTE);
                path.setText(ellipsize(value.path(), 34));
                path.setForeground(Palette.MUTE);
            }

            setBackground(selected ? Palette.SELECTION : jList.getBackground());
            Color fg = selected ? Palette.SEL_TEXT : jList.getForeground();
            name.setForeground(fg);
            setOpaque(true);
            return this;
        }

        private String ellipsize(String text, int max) {
            return text.length() <= max ? text : "..." + text.substring(text.length() - max + 3);
        }
    }
}
