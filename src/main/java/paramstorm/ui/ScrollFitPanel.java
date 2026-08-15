package paramstorm.ui;

import javax.swing.JPanel;
import javax.swing.Scrollable;
import java.awt.Dimension;
import java.awt.Rectangle;

/**
 * JPanel ép chiều rộng bằng đúng viewport của JScrollPane (không phình theo preferred
 * width của con). Thiếu cái này thì một dòng text dài sẽ kéo rộng cả list thay vì bị
 * TruncatingLabel cắt, vì Swing chỉ co JLabel khi container cha đã bị ép về đúng bề rộng
 * khả dụng trước.
 */
final class ScrollFitPanel extends JPanel implements Scrollable {
    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 16;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 64;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }
}
