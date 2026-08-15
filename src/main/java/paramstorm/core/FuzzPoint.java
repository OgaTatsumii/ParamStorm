package paramstorm.core;

/**
 * Một điểm có thể fuzz: vị trí + tên param + value gốc.
 *
 * <p>Với param thường (query/body/...) thì {@code start}/{@code end} = -1 và mutate theo tên param.
 * Với {@link ParamLocation#SELECTION} thì {@code start}/{@code end} là khoảng offset [start, end)
 * trong raw request cần thay — dùng cho tính năng bôi đen một đoạn để fuzz.
 */
public record FuzzPoint(ParamLocation location, String name, String originalValue, int start, int end) {

    /** Param thường: không có offset. */
    public FuzzPoint(ParamLocation location, String name, String originalValue) {
        this(location, name, originalValue, -1, -1);
    }

    /** Điểm fuzz theo vùng bôi đen trong raw request. */
    public static FuzzPoint selection(int start, int end, String selectedText) {
        return new FuzzPoint(ParamLocation.SELECTION, "<selection>", selectedText, start, end);
    }

    public boolean isSelection() {
        return start >= 0;
    }
}
