package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser JSON tối giản, tự viết (không phụ thuộc thư viện ngoài): chỉ quan tâm bóc vị trí
 * (span) của từng leaf value (string/number/true/false/null) ở mọi tầng lồng nhau, đặt tên
 * theo path kiểu "user.name", "user.tags[0]". Object/array container không phải là leaf.
 *
 * <p>Mutate hoạt động bằng cách cắt-ghép chuỗi ngay trên raw JSON gốc (giống RequestParts/
 * MultipartBody), không dựng lại cả cây rồi serialize — nên phần JSON không đụng tới giữ
 * nguyên 100% định dạng gốc.
 */
final class JsonLeafParser {

    /**
     * @param path        tên hiển thị, vd "user.tags[0]"
     * @param memberStart vị trí bắt đầu của "cả member" (key mở ngoặc kép, hoặc chính value
     *                    nếu là phần tử mảng) — dùng để xoá cả entry (kèm dấu phẩy) khi REMOVE
     * @param valueStart  vị trí bắt đầu literal của value (để REPLACE/APPEND)
     * @param valueEnd    vị trí kết thúc literal của value
     */
    record Leaf(String path, int memberStart, int valueStart, int valueEnd) {
    }

    private final String text;
    private int pos;
    private final List<Leaf> leaves = new ArrayList<>();

    private JsonLeafParser(String text) {
        this.text = text;
    }

    static List<Leaf> parse(String json) {
        JsonLeafParser p = new JsonLeafParser(json);
        p.skipWs();
        if (p.pos < p.text.length()) {
            p.parseValue("", p.pos);
        }
        return p.leaves;
    }

    /** Thay/append/xóa leaf ở path cho trước; path không tồn tại thì trả về body nguyên vẹn. */
    static String mutate(String body, String path, MutationType type, String payload) {
        Leaf target = parse(body).stream().filter(l -> l.path().equals(path)).findFirst().orElse(null);
        if (target == null) {
            return body;
        }
        return switch (type) {
            case REPLACE -> body.substring(0, target.valueStart())
                    + jsonStringLiteral(payload) + body.substring(target.valueEnd());
            case APPEND -> {
                String original = decodeLiteral(body.substring(target.valueStart(), target.valueEnd()));
                yield body.substring(0, target.valueStart())
                        + jsonStringLiteral(original + payload) + body.substring(target.valueEnd());
            }
            case REMOVE -> removeMember(body, target);
        };
    }

    private void parseValue(String path, int memberStart) {
        skipWs();
        if (pos >= text.length()) {
            return;
        }
        char c = text.charAt(pos);
        if (c == '{') {
            parseObject(path);
        } else if (c == '[') {
            parseArray(path);
        } else {
            parseScalar(path, memberStart);
        }
    }

    private void parseObject(String path) {
        pos++; // '{'
        skipWs();
        if (peek() == '}') {
            pos++;
            return;
        }
        while (true) {
            skipWs();
            if (peek() != '"') {
                break; // JSON hỏng, bỏ cuộc giữa chừng thay vì crash
            }
            int memberStart = pos;
            String key = decodeLiteral(readStringLiteral());
            skipWs();
            if (peek() != ':') {
                break;
            }
            pos++; // ':'
            skipWs();
            String childPath = path.isEmpty() ? key : path + "." + key;
            parseValue(childPath, memberStart);
            skipWs();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == '}') {
                pos++;
            }
            break;
        }
    }

    private void parseArray(String path) {
        pos++; // '['
        skipWs();
        if (peek() == ']') {
            pos++;
            return;
        }
        int index = 0;
        while (true) {
            skipWs();
            int memberStart = pos;
            parseValue(path + "[" + index + "]", memberStart);
            index++;
            skipWs();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == ']') {
                pos++;
            }
            break;
        }
    }

    private void parseScalar(String path, int memberStart) {
        int start = pos;
        if (peek() == '"') {
            readStringLiteral();
        } else {
            while (pos < text.length() && "\t\n\r ,}]".indexOf(text.charAt(pos)) < 0) {
                pos++;
            }
        }
        if (pos > start) {
            leaves.add(new Leaf(path, memberStart, start, pos));
        }
    }

    /** Giả định peek() == '"'. Đọc hết chuỗi (kể cả escape), trả về raw literal gồm cả 2 dấu ". */
    private String readStringLiteral() {
        int start = pos;
        pos++; // dấu " mở
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c == '\\' && pos + 1 < text.length()) {
                pos += 2;
                continue;
            }
            pos++;
            if (c == '"') {
                break;
            }
        }
        return text.substring(start, pos);
    }

    private char peek() {
        return pos < text.length() ? text.charAt(pos) : '\0';
    }

    private void skipWs() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    /** Xoá cả member (key+value hoặc phần tử mảng), dọn luôn dấu phẩy liền kề cho khỏi JSON hỏng. */
    private static String removeMember(String body, Leaf target) {
        int start = target.memberStart();
        int end = target.valueEnd();

        int after = end;
        while (after < body.length() && Character.isWhitespace(body.charAt(after))) {
            after++;
        }
        if (after < body.length() && body.charAt(after) == ',') {
            return body.substring(0, start) + body.substring(after + 1);
        }
        int before = start - 1;
        while (before >= 0 && Character.isWhitespace(body.charAt(before))) {
            before--;
        }
        if (before >= 0 && body.charAt(before) == ',') {
            return body.substring(0, before) + body.substring(end);
        }
        return body.substring(0, start) + body.substring(end);
    }

    /** Escape 1 chuỗi thường thành JSON string literal hợp lệ (có 2 dấu " bao quanh). */
    static String jsonStringLiteral(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 2);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /** Chuỗi có dấu " bao quanh -> unescape lấy nội dung thật; number/true/false/null -> giữ nguyên token. */
    static String decodeLiteral(String rawToken) {
        if (rawToken.length() < 2 || rawToken.charAt(0) != '"' || rawToken.charAt(rawToken.length() - 1) != '"') {
            return rawToken;
        }
        String inner = rawToken.substring(1, rawToken.length() - 1);
        StringBuilder sb = new StringBuilder(inner.length());
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (c == '\\' && i + 1 < inner.length()) {
                char next = inner.charAt(++i);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (i + 4 < inner.length()) {
                            sb.append((char) Integer.parseInt(inner.substring(i + 1, i + 5), 16));
                            i += 4;
                        }
                    }
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
