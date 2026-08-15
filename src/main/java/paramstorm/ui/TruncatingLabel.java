package paramstorm.ui;

import javax.swing.JLabel;
import java.awt.FontMetrics;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * JLabel tự cắt chữ theo bề rộng thực tế (pixel, đo bằng FontMetrics) và thêm "...".
 * Tính lại mỗi khi component đổi kích thước, nên vẫn đúng khi kéo divider đổi bề rộng sidebar.
 */
final class TruncatingLabel extends JLabel {
    private String full = "";

    TruncatingLabel() {
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                applyTruncation();
            }
        });
    }

    void setFullText(String text) {
        full = text;
        applyTruncation();
    }

    private void applyTruncation() {
        FontMetrics fm = getFontMetrics(getFont());
        int avail = getWidth() - getInsets().left - getInsets().right;
        if (avail <= 0 || fm.stringWidth(full) <= avail) {
            setText(full);
            setToolTipText(null);
            return;
        }
        String ellipsis = "...";
        int ellipsisWidth = fm.stringWidth(ellipsis);
        int lo = 0;
        int hi = full.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (fm.stringWidth(full.substring(0, mid)) + ellipsisWidth <= avail) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        setText(full.substring(0, lo) + ellipsis);
        setToolTipText(full);
    }
}
