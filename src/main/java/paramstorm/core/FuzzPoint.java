package paramstorm.core;

/**
 * Một điểm có thể fuzz: vị trí + tên param + value gốc.
 *
 * <p>Param thường (query/body/...) thì {@code start}/{@code end} = -1 và mutate theo tên param.
 * {@link ParamLocation#SELECTION} thì {@code start}/{@code end} là khoảng offset [start, end)
 * trong raw request, và {@code encoding} quyết định cách mã hoá payload để không phá cú pháp.
 */
public record FuzzPoint(ParamLocation location, String name, String originalValue,
                        int start, int end, PayloadEncoding encoding) {

    /** Param thường: không có offset, không encode riêng. */
    public FuzzPoint(ParamLocation location, String name, String originalValue) {
        this(location, name, originalValue, -1, -1, PayloadEncoding.RAW);
    }

    /** Vùng bôi đen, chèn raw. */
    public static FuzzPoint selection(int start, int end, String selectedText) {
        return selection(start, end, selectedText, PayloadEncoding.RAW);
    }

    /** Vùng bôi đen với kiểu mã hoá cho trước. */
    public static FuzzPoint selection(int start, int end, String selectedText, PayloadEncoding encoding) {
        return new FuzzPoint(ParamLocation.SELECTION, "<selection>", selectedText, start, end, encoding);
    }

    public boolean isSelection() {
        return start >= 0;
    }
}
