package paramstorm.core;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Chèn THÊM một param hoàn toàn mới vào request (khác {@link RequestMutator} chỉ sửa param đã có) —
 * phục vụ test mass-assignment: lấy các param gom được ở project rồi bơm sang request khác xem
 * server có âm thầm nhận không.
 *
 * <p>Vị trí chèn tự động theo dạng request:
 * <ul>
 *   <li>body JSON -&gt; thêm một field {@code "name":"value"} ở tầng ngoài cùng;</li>
 *   <li>body form-urlencoded -&gt; nối {@code &name=value} (value được URL-encode);</li>
 *   <li>còn lại -&gt; nối {@code name=value} vào query string của request line.</li>
 * </ul>
 */
public final class ParamInjector {

    /** Nơi param mới được chèn vào — {@link #detect} chọn tự động theo request. */
    public enum Target { QUERY, FORM, JSON }

    /** Đoán vị trí chèn hợp lý nhất cho request này. */
    public Target detect(RequestParts req) {
        String contentType = contentTypeOf(req).toLowerCase();
        String body = req.body().trim();
        if (contentType.contains("json") || body.startsWith("{")) {
            return Target.JSON;
        }
        if (contentType.contains("x-www-form-urlencoded") || (!body.isEmpty() && looksLikeForm(body))) {
            return Target.FORM;
        }
        return Target.QUERY;
    }

    /** Chèn param mới ở vị trí tự đoán, trả về raw request đã dựng lại (Content-Length cập nhật nếu có). */
    public String inject(RequestParts req, String name, String value) {
        return inject(req, name, value, detect(req));
    }

    /** Chèn param mới ở đúng vị trí chỉ định. */
    public String inject(RequestParts req, String name, String value, Target target) {
        return switch (target) {
            case JSON -> req.withBody(insertJsonField(req.body(), name, value)).toRaw();
            case FORM -> req.withBody(appendPair(req.body(), name, value)).toRaw();
            case QUERY -> injectQuery(req, name, value);
        };
    }

    private String injectQuery(RequestParts req, String name, String value) {
        String[] parts = req.requestLine().split(" ");
        if (parts.length < 2) {
            return req.toRaw();
        }
        String target = parts[1];
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        String query = q < 0 ? "" : target.substring(q + 1);
        String newQuery = appendPair(query, name, value);
        parts[1] = newQuery.isEmpty() ? path : path + "?" + newQuery;
        return req.withRequestLine(String.join(" ", parts)).toRaw();
    }

    /** Nối "name=urlEncode(value)" vào chuỗi kiểu "a=1&b=2" (giữ nguyên phần cũ). */
    private static String appendPair(String source, String name, String value) {
        String pair = urlEncode(name) + "=" + urlEncode(value);
        if (source == null || source.isEmpty()) {
            return pair;
        }
        return source.endsWith("&") ? source + pair : source + "&" + pair;
    }

    /**
     * Thêm field vào tầng ngoài cùng của JSON object bằng cách chèn chuỗi ngay sau dấu '{' đầu tiên
     * (giữ nguyên định dạng phần còn lại, giống JsonLeafParser). Không có '{' (body rỗng / không phải
     * object) thì dựng một object mới {@code {"name":"value"}}.
     */
    private static String insertJsonField(String body, String name, String value) {
        String member = JsonLeafParser.jsonStringLiteral(name) + ":" + JsonLeafParser.jsonStringLiteral(value);
        int brace = body.indexOf('{');
        if (brace < 0) {
            return "{" + member + "}";
        }
        int after = brace + 1;
        int scan = after;
        while (scan < body.length() && Character.isWhitespace(body.charAt(scan))) {
            scan++;
        }
        boolean emptyObject = scan >= body.length() || body.charAt(scan) == '}';
        String tail = emptyObject ? member : member + ",";
        return body.substring(0, after) + tail + body.substring(after);
    }

    private static boolean looksLikeForm(String body) {
        // "a=1&b=2" hoặc "a=1": có '=' và không phải JSON/XML/multipart.
        return body.indexOf('=') >= 0 && body.charAt(0) != '{' && body.charAt(0) != '<';
    }

    private static String contentTypeOf(RequestParts req) {
        for (String header : req.headers()) {
            int colon = header.indexOf(':');
            if (colon > 0 && header.substring(0, colon).trim().equalsIgnoreCase("Content-Type")) {
                return header.substring(colon + 1).trim();
            }
        }
        return "";
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
