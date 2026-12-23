package paramstorm.core;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Tách raw HTTP request thành: requestLine, headers, body — và dựng lại nguyên bản.
 * Dùng CRLF chuẩn HTTP. Body giữ nguyên phần sau dòng trống đầu tiên.
 */
public final class RequestParts {
    private final String requestLine;
    private final List<String> headers;
    private final String body;

    private RequestParts(String requestLine, List<String> headers, String body) {
        this.requestLine = requestLine;
        this.headers = headers;
        this.body = body;
    }

    public static RequestParts parse(String raw) {
        int headerEnd = raw.indexOf("\r\n\r\n");
        String head;
        String body;
        if (headerEnd >= 0) {
            head = raw.substring(0, headerEnd);
            body = raw.substring(headerEnd + 4);
        } else {
            head = raw;
            body = "";
        }
        String[] lines = head.split("\r\n", -1);
        String requestLine = lines[0];
        List<String> headers = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            headers.add(lines[i]);
        }
        return new RequestParts(requestLine, headers, body);
    }

    public String requestLine() { return requestLine; }
    public List<String> headers() { return headers; }
    public String body() { return body; }

    public RequestParts withRequestLine(String newLine) {
        return new RequestParts(newLine, headers, body);
    }

    public RequestParts withHeaders(List<String> newHeaders) {
        return new RequestParts(requestLine, newHeaders, body);
    }

    /** Đổi body và cập nhật lại header Content-Length cho khớp (nếu request có header đó). */
    public RequestParts withBody(String newBody) {
        int newLength = newBody.getBytes(StandardCharsets.UTF_8).length;
        List<String> newHeaders = new ArrayList<>(headers.size());
        for (String h : headers) {
            if (h.regionMatches(true, 0, "Content-Length:", 0, "Content-Length:".length())) {
                newHeaders.add("Content-Length: " + newLength);
            } else {
                newHeaders.add(h);
            }
        }
        return new RequestParts(requestLine, newHeaders, newBody);
    }

    public String toRaw() {
        StringBuilder sb = new StringBuilder(requestLine);
        for (String h : headers) {
            sb.append("\r\n").append(h);
        }
        sb.append("\r\n\r\n").append(body);
        return sb.toString();
    }
}
