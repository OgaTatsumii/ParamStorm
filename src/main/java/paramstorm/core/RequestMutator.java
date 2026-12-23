package paramstorm.core;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Dựng lại raw request sau khi thay/append/xóa một param, ở QUERY / FORM_BODY / multipart / JSON. */
public final class RequestMutator {

    public String mutate(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        return switch (point.location()) {
            case QUERY -> mutateQuery(req, point, type, payload);
            case FORM_BODY -> mutateFormBody(req, point, type, payload);
            case MULTIPART_FIELD -> mutateMultipart(req, point, type, payload, false);
            case MULTIPART_FILENAME -> mutateMultipart(req, point, type, payload, true);
            case JSON_BODY -> mutateJsonBody(req, point, type, payload);
            case HEADER -> mutateHeader(req, point, type, payload);
            case SELECTION -> mutateSelection(req, point, type, payload);
            default -> throw new IllegalArgumentException("Chưa hỗ trợ vị trí: " + point.location());
        };
    }

    /**
     * Thay/append/xóa value của 1 header (header manipulation). Chèn RAW — không encode,
     * để payload CRLF thật sự test được header injection.
     */
    private String mutateHeader(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        List<String> rebuilt = new ArrayList<>();
        boolean done = false;
        for (String line : req.headers()) {
            int colon = line.indexOf(':');
            String name = colon > 0 ? line.substring(0, colon).trim() : line;
            if (done || !name.equalsIgnoreCase(point.name())) {
                rebuilt.add(line);
                continue;
            }
            done = true;   // chỉ sửa header trùng tên đầu tiên
            switch (type) {
                case REPLACE -> rebuilt.add(name + ": " + payload);
                case APPEND -> rebuilt.add(name + ": " + point.originalValue() + payload);
                case REMOVE -> { /* bỏ hẳn header này */ }
            }
        }
        return req.withHeaders(rebuilt).toRaw();
    }

    /**
     * Thay/append/xóa đúng đoạn bôi đen [start, end) trong raw request (kiểu marker Intruder).
     * Không URL-encode — fuzz raw bytes như người dùng đã chọn. Sau khi cắt-ghép thì chuẩn hoá lại
     * Content-Length theo body mới (nếu request có header đó), phòng khi vùng chọn nằm trong body.
     */
    private String mutateSelection(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        String raw = req.toRaw();
        int start = Math.max(0, Math.min(point.start(), raw.length()));
        int end = Math.max(start, Math.min(point.end(), raw.length()));
        PayloadEncoding enc = point.encoding() == null ? PayloadEncoding.RAW : point.encoding();
        String mid = switch (type) {
            case REPLACE -> enc.encode(payload);
            case APPEND -> point.originalValue() + enc.encode(payload);
            case REMOVE -> "";
        };
        String spliced = raw.substring(0, start) + mid + raw.substring(end);
        RequestParts reparsed = RequestParts.parse(spliced);
        return reparsed.withBody(reparsed.body()).toRaw();
    }

    private String mutateJsonBody(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        String newBody = JsonLeafParser.mutate(req.body(), point.name(), type, payload);
        return req.withBody(newBody).toRaw();
    }

    private String mutateQuery(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        String[] parts = req.requestLine().split(" ");
        String target = parts[1];
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        String query = q < 0 ? "" : target.substring(q + 1);

        // URL-encode payload trước khi chèn vào query string, không thì ký tự đặc biệt
        // (space, &, #, %...) sẽ làm sai lệch request line hoặc bị hiểu nhầm thành param khác.
        List<String> rebuilt = mutatePairs(query, point.name(), type, urlEncode(payload));
        String newQuery = String.join("&", rebuilt);
        String newTarget = newQuery.isEmpty() ? path : path + "?" + newQuery;
        parts[1] = newTarget;
        return req.withRequestLine(String.join(" ", parts)).toRaw();
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String mutateFormBody(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        // URL-encode như query: payload chứa & = + space ... sẽ phá cấu trúc a=1&b=2 nếu để thô.
        List<String> rebuilt = mutatePairs(req.body(), point.name(), type, urlEncode(payload));
        return req.withBody(String.join("&", rebuilt)).toRaw();
    }

    /**
     * @param filename true = fuzz filename="..." của part file (MULTIPART_FILENAME);
     *                  false = fuzz value của field thường (MULTIPART_FIELD).
     */
    private String mutateMultipart(RequestParts req, FuzzPoint point, MutationType type,
                                    String payload, boolean filename) {
        String boundary = MultipartParamExtractor.boundaryOf(req);
        MultipartBody multipart = MultipartBody.parse(req.body(), boundary);
        List<MultipartBody.Part> rebuilt = new ArrayList<>();
        for (MultipartBody.Part p : multipart.parts()) {
            if (!p.name().equals(point.name()) || p.isFile() != filename) {
                rebuilt.add(p);
                continue;
            }
            if (filename) {
                switch (type) {
                    case REPLACE -> rebuilt.add(p.withFilename(payload));
                    case APPEND -> rebuilt.add(p.withFilename(p.filename() + payload));
                    case REMOVE -> rebuilt.add(p.withFilename(null)); // bỏ thuộc tính filename, thành field thường
                }
            } else {
                switch (type) {
                    case REPLACE -> rebuilt.add(p.withContent(payload));
                    case APPEND -> rebuilt.add(p.withContent(p.content() + payload));
                    case REMOVE -> { /* bỏ hẳn field này */ }
                }
            }
        }
        String newBody = multipart.withParts(rebuilt).toRaw();
        return req.withBody(newBody).toRaw();
    }

    /** Thay/append/xóa 1 param trong chuỗi "a=1&b=2", giữ nguyên các param khác. */
    private List<String> mutatePairs(String source, String paramName, MutationType type, String payload) {
        List<String> rebuilt = new ArrayList<>();
        for (String pair : source.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            if (!name.equals(paramName)) {
                rebuilt.add(pair);
                continue;
            }
            switch (type) {
                case REPLACE -> rebuilt.add(name + "=" + payload);
                case APPEND -> rebuilt.add(name + "=" + value + payload);
                case REMOVE -> { /* bỏ qua param này */ }
            }
        }
        return rebuilt;
    }
}
