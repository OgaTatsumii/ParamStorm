package paramstorm.ui;

import paramstorm.core.Flag;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.text.NumberFormat;

/** Renderer tô màu cho 3 cột Status / Diff% / Flag — phần nhận diện của ParamStorm. */
final class CellRenderers {

    private CellRenderers() {
    }

    /** Status: chữ đậm, màu theo dải 2xx/3xx/4xx/5xx. Chỉ đổi foreground, giữ nền của theme. */
    static final class Status extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            int code = value instanceof Integer i ? i : 0;
            setText(code == 0 ? "-" : String.valueOf(code));
            setFont(getFont().deriveFont(Font.BOLD));
            setHorizontalAlignment(SwingConstants.LEFT);
            if (selected) {
                setForeground(table.getSelectionForeground());
            } else {
                setForeground(Palette.forStatus(code));
            }
            return this;
        }
    }

    /** Flag: tag bo góc nhẹ cho HIT / OUTLIER; ERROR và NONE để trống. */
    static final class FlagTag extends JPanel implements TableCellRenderer {

        private final JLabel label = new JLabel();
        private Color tagBg;

        FlagTag() {
            super(new FlowLayout(FlowLayout.LEFT, 0, 0));
            setOpaque(true);
            label.setBorder(BorderFactory.createEmptyBorder(1, 6, 1, 6));
            label.setOpaque(false);
            add(label);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            Flag flag = value instanceof Flag f ? f : Flag.NONE;
            setBackground(selected ? table.getSelectionBackground() : table.getBackground());

            switch (flag) {
                case HIT -> {
                    label.setText("HIT");
                    label.setForeground(Palette.HIT_FG);
                    tagBg = Palette.HIT_BG;
                }
                case OUTLIER -> {
                    label.setText("OUTLIER");
                    label.setForeground(Palette.OUT_FG);
                    tagBg = Palette.OUT_BG;
                }
                case REFLECTED -> {
                    label.setText("XSS?");
                    label.setForeground(Palette.HIT_FG);
                    tagBg = Palette.HIT_BG;
                }
                case OOB -> {
                    label.setText("OOB");
                    label.setForeground(Color.WHITE);
                    tagBg = Palette.ERR_TEXT;
                }
                case ERROR -> {
                    label.setText("ERR");
                    label.setForeground(Palette.ERR_TEXT);
                    tagBg = null;
                }
                default -> {
                    label.setText("");
                    tagBg = null;
                }
            }
            label.setFont(label.getFont().deriveFont(Font.BOLD, 10f));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (tagBg == null || label.getText().isEmpty()) {
                return;
            }
            // Chỉ vẽ nền tag; chữ do label (child component) tự vẽ ở paintChildren.
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(tagBg);
            Rectangle b = label.getBounds();
            g2.fillRoundRect(b.x, b.y + 1, b.width, Math.max(b.height - 2, 1), 2, 2);
            g2.dispose();
        }
    }

    /** Diff%: thanh mini tỉ lệ với |diff| (tối đa 100%) + chữ "+X%". */
    static final class Diff extends JPanel implements TableCellRenderer {

        private static final int TRACK_WIDTH = 38;
        private static final int BAR_HEIGHT = 4;

        /** Chỉ giữ text/font/màu; phần vẽ do paintComponent lo (không add làm child). */
        private final JLabel label = new JLabel();
        private double percent;

        Diff() {
            super(null);
            setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            percent = value instanceof Double d ? d : 0;
            setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            label.setText(format(percent));
            label.setForeground(selected ? table.getSelectionForeground() : Palette.DIM);
            label.setFont(table.getFont());
            return this;
        }

        /** 0 thì hiện "+0" mờ, không thanh; khác 0 thì bỏ đuôi ".0" cho gọn. */
        private static String format(double percent) {
            if (percent == 0) {
                return "+0";
            }
            String text = String.format("%+.1f", percent);
            return (text.endsWith(".0") ? text.substring(0, text.length() - 2) : text) + "%";
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int barY = (getHeight() - BAR_HEIGHT) / 2;
            double magnitude = Math.min(Math.abs(percent), 100);
            if (magnitude > 0) {
                g2.setColor(Palette.LINE);
                g2.fillRoundRect(4, barY, TRACK_WIDTH, BAR_HEIGHT, 2, 2);
                g2.setColor(Palette.DIFF_BAR);
                g2.fillRoundRect(4, barY, (int) Math.round(TRACK_WIDTH * magnitude / 100), BAR_HEIGHT, 2, 2);
            }

            int textX = magnitude > 0 ? 4 + TRACK_WIDTH + 6 : 4;
            g2.setColor(label.getForeground());
            g2.setFont(label.getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(label.getText(), textX, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    /** Số căn phải, có dấu phân cách nghìn. */
    static final class Number extends DefaultTableCellRenderer {

        private final NumberFormat format = NumberFormat.getIntegerInstance();

        Number() {
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        protected void setValue(Object value) {
            setText(value instanceof java.lang.Number n ? format.format(n) : "");
        }
    }

    /** Cột "#": căn phải, chữ mờ. */
    static final class Index extends DefaultTableCellRenderer {

        Index() {
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            setForeground(selected ? table.getSelectionForeground() : Palette.MUTE);
            return this;
        }
    }
}
