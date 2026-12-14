package paramstorm.ui;

import paramstorm.core.Flag;
import paramstorm.core.FuzzResult;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Model bảng kết quả. Cột cuối (reqKey) ẩn khỏi view, chỉ dùng để lọc theo request. */
final class ResultsTableModel extends AbstractTableModel {

    static final int COL_INDEX = 0;
    static final int COL_REQ = 1;
    static final int COL_PARAM = 2;
    static final int COL_PAYLOAD = 3;
    static final int COL_STATUS = 4;
    static final int COL_LENGTH = 5;
    static final int COL_WORDS = 6;
    static final int COL_DIFF = 7;
    static final int COL_TIME = 8;
    static final int COL_FLAG = 9;
    static final int COL_REQ_KEY = 10;   // hidden

    private static final String[] COLUMNS = {
            "#", "Req", "Param", "Payload", "Status", "Length", "Words", "Diff%", "Time", "Flag", "reqKey"
    };

    private final List<FuzzResult> rows = new ArrayList<>();

    void add(FuzzResult r) {
        rows.add(r);
        int i = rows.size() - 1;
        fireTableRowsInserted(i, i);
    }

    void clear() {
        int n = rows.size();
        rows.clear();
        if (n > 0) {
            fireTableRowsDeleted(0, n - 1);
        }
    }

    /** Drop all result rows belonging to a removed request. */
    void removeByRequestKey(String key) {
        if (rows.removeIf(r -> key.equals(r.requestKey()))) {
            fireTableDataChanged();
        }
    }

    FuzzResult rowAt(int modelRow) {
        return rows.get(modelRow);
    }

    List<FuzzResult> rows() {
        return rows;
    }

    /** Cờ được chấm lại sau khi cả nhóm chạy xong (outlier), nên cần vẽ lại. */
    void refreshFlags() {
        if (!rows.isEmpty()) {
            fireTableRowsUpdated(0, rows.size() - 1);
        }
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return switch (column) {
            case COL_INDEX, COL_STATUS, COL_LENGTH, COL_WORDS -> Integer.class;
            case COL_TIME -> Long.class;
            case COL_DIFF -> Double.class;
            case COL_FLAG -> Flag.class;
            default -> String.class;
        };
    }

    /**
     * Rút gọn request line thành dạng ".../font-awesome/..." cho vừa cột.
     * Lấy thư mục có ý nghĩa nhất trong path (bỏ tiền tố /ajax/libs và tên file).
     */
    private static String shortLabel(String requestLine) {
        String[] parts = requestLine.split(" ");
        if (parts.length < 2) {
            return requestLine;
        }
        String path = parts[1];
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        String[] segments = path.split("/");
        for (int i = segments.length - 2; i >= 0; i--) {
            String s = segments[i];
            if (!s.isEmpty() && !s.equals("ajax") && !s.equals("libs") && !s.matches("[\\d.]+")) {
                return ".../" + s + "/...";
            }
        }
        return path;
    }

    @Override
    public Object getValueAt(int row, int column) {
        FuzzResult r = rows.get(row);
        return switch (column) {
            case COL_INDEX -> row + 1;
            case COL_REQ -> shortLabel(r.requestLabel());
            case COL_PARAM -> r.point() == null ? "" : r.point().name();
            case COL_PAYLOAD -> r.payload();
            case COL_STATUS -> r.status();
            case COL_LENGTH -> r.length();
            case COL_WORDS -> r.words();
            case COL_DIFF -> r.lengthDeltaPercent();
            case COL_TIME -> r.timeMs();
            case COL_FLAG -> r.flag();
            case COL_REQ_KEY -> r.requestKey();
            default -> "";
        };
    }
}
