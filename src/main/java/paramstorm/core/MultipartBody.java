package paramstorm.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parse + dựng lại multipart/form-data body theo boundary khai báo ở Content-Type. */
final class MultipartBody {

    /** 1 part: field thường (filename == null) hoặc file (filename != null). */
    record Part(String name, String filename, List<String> extraHeaders, String content) {
        boolean isFile() {
            return filename != null;
        }

        /** Dựng lại dòng Content-Disposition + các header khác (Content-Type ảnh...) của part. */
        String headerBlock() {
            StringBuilder sb = new StringBuilder("Content-Disposition: form-data; name=\"" + name + "\"");
            if (filename != null) {
                sb.append("; filename=\"").append(filename).append("\"");
            }
            for (String h : extraHeaders) {
                sb.append("\r\n").append(h);
            }
            return sb.toString();
        }

        Part withContent(String newContent) {
            return new Part(name, filename, extraHeaders, newContent);
        }

        Part withFilename(String newFilename) {
            return new Part(name, newFilename, extraHeaders, content);
        }
    }

    private final String boundary;
    private final List<Part> parts;

    private MultipartBody(String boundary, List<Part> parts) {
        this.boundary = boundary;
        this.parts = parts;
    }

    static MultipartBody parse(String body, String boundary) {
        String delimiter = "\r\n--" + boundary;
        String[] pieces = ("\r\n" + body).split(Pattern.quote(delimiter));
        List<Part> parts = new ArrayList<>();
        for (int i = 1; i < pieces.length; i++) {
            String piece = pieces[i];
            if (piece.startsWith("--")) {
                continue; // boundary đóng "--boundary--"
            }
            if (piece.startsWith("\r\n")) {
                piece = piece.substring(2);
            }
            int headerEnd = piece.indexOf("\r\n\r\n");
            if (headerEnd < 0) {
                continue;
            }
            String[] headerLines = piece.substring(0, headerEnd).split("\r\n");
            String content = piece.substring(headerEnd + 4);

            String name = null;
            String filename = null;
            List<String> extraHeaders = new ArrayList<>();
            for (String line : headerLines) {
                if (line.regionMatches(true, 0, "Content-Disposition:", 0, "Content-Disposition:".length())) {
                    name = extractAttr(line, "name");
                    filename = extractAttr(line, "filename");
                } else if (!line.isEmpty()) {
                    extraHeaders.add(line);
                }
            }
            if (name != null) {
                parts.add(new Part(name, filename, extraHeaders, content));
            }
        }
        return new MultipartBody(boundary, parts);
    }

    private static String extractAttr(String line, String attr) {
        Matcher m = Pattern.compile("\\b" + attr + "=\"([^\"]*)\"").matcher(line);
        return m.find() ? m.group(1) : null;
    }

    List<Part> parts() {
        return parts;
    }

    MultipartBody withParts(List<Part> newParts) {
        return new MultipartBody(boundary, newParts);
    }

    String toRaw() {
        StringBuilder sb = new StringBuilder();
        for (Part p : parts) {
            sb.append("--").append(boundary).append("\r\n");
            sb.append(p.headerBlock()).append("\r\n\r\n");
            sb.append(p.content()).append("\r\n");
        }
        sb.append("--").append(boundary).append("--");
        return sb.toString();
    }
}
