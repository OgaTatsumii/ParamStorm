package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Phân tích các cặp marker §...§ (kiểu Intruder) trong raw request.
 * Trả về chuỗi đã gỡ marker + danh sách khoảng [start, end) của từng vị trí trong chuỗi sạch đó.
 */
public final class MarkerParser {

    /** Ký tự marker, giống Intruder của Burp. */
    public static final char MARKER = '§'; // §

    private MarkerParser() {
    }

    /** @param clean chuỗi đã gỡ marker; @param ranges mỗi phần tử là {start, end} trong chuỗi clean */
    public record Marked(String clean, List<int[]> ranges) {
    }

    public static Marked parse(String marked) {
        StringBuilder clean = new StringBuilder(marked.length());
        List<int[]> ranges = new ArrayList<>();
        Integer openAt = null;
        for (int i = 0; i < marked.length(); i++) {
            char c = marked.charAt(i);
            if (c == MARKER) {
                if (openAt == null) {
                    openAt = clean.length();
                } else {
                    ranges.add(new int[]{openAt, clean.length()});
                    openAt = null;
                }
            } else {
                clean.append(c);
            }
        }
        // marker lẻ (mở mà chưa đóng) thì bỏ qua, coi như chưa đánh dấu xong
        return new Marked(clean.toString(), ranges);
    }

    /** Chèn cặp §...§ quanh đoạn [start, end) của text. */
    public static String wrap(String text, int start, int end) {
        int s = Math.max(0, Math.min(start, text.length()));
        int e = Math.max(s, Math.min(end, text.length()));
        return text.substring(0, s) + MARKER + text.substring(s, e) + MARKER + text.substring(e);
    }

    public static String stripMarkers(String text) {
        return text.replace(String.valueOf(MARKER), "");
    }

    public static boolean hasMarkers(String text) {
        return text.indexOf(MARKER) >= 0;
    }
}
