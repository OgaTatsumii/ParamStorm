package paramstorm.core;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * How a payload is encoded before being inserted at a position, so it does not break the
 * surrounding syntax. Used for §selection§ fuzzing where the position is picked by hand.
 *
 * <ul>
 *   <li>{@link #RAW} — insert as-is.</li>
 *   <li>{@link #QUERY} / {@link #FORM} — percent-encode (application/x-www-form-urlencoded).</li>
 *   <li>{@link #JSON} — escape for inside a JSON string (no surrounding quotes added).</li>
 *   <li>{@link #XML} — escape XML metacharacters to entities.</li>
 * </ul>
 */
public enum PayloadEncoding {
    RAW, QUERY, FORM, JSON, XML;

    public String encode(String payload) {
        return switch (this) {
            case RAW -> payload;
            case QUERY, FORM -> URLEncoder.encode(payload, StandardCharsets.UTF_8);
            case JSON -> jsonEscape(payload);
            case XML -> xmlEscape(payload);
        };
    }

    private static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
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
        return sb.toString();
    }

    private static String xmlEscape(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    /**
     * Guess the right encoding for a byte offset in a raw request:
     * query string -> QUERY, JSON/XML/form body -> by Content-Type, otherwise RAW.
     */
    public static PayloadEncoding detect(String rawRequest, int offset) {
        int lineEnd = rawRequest.indexOf("\r\n");
        if (lineEnd < 0) {
            lineEnd = rawRequest.length();
        }
        if (offset <= lineEnd) {
            // inside the request line: query part is between '?' and the space before HTTP/x
            String line = rawRequest.substring(0, lineEnd);
            int q = line.indexOf('?');
            int lastSpace = line.lastIndexOf(' ');
            if (q >= 0 && offset > q && (lastSpace < 0 || offset <= lastSpace)) {
                return QUERY;
            }
            return RAW;
        }
        int bodyStart = rawRequest.indexOf("\r\n\r\n");
        bodyStart = bodyStart < 0 ? rawRequest.length() : bodyStart + 4;
        if (offset < bodyStart) {
            return RAW; // in the headers
        }
        String ct = contentType(rawRequest);
        if (ct.contains("application/json")) {
            return JSON;
        }
        if (ct.contains("xml")) {
            return XML;
        }
        if (ct.contains("application/x-www-form-urlencoded")) {
            return FORM;
        }
        return RAW;
    }

    private static String contentType(String rawRequest) {
        for (String h : RequestParts.parse(rawRequest).headers()) {
            if (h.regionMatches(true, 0, "Content-Type:", 0, "Content-Type:".length())) {
                return h.toLowerCase();
            }
        }
        return "";
    }
}
