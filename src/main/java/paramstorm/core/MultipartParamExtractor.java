package paramstorm.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bóc multipart/form-data thành FuzzPoint: field thường -> fuzz value (MULTIPART_FIELD),
 * part có file -> chỉ fuzz filename (MULTIPART_FILENAME), giữ nguyên nội dung file.
 */
public final class MultipartParamExtractor {

    private static final String CONTENT_TYPE_PREFIX = "Content-Type:";

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        String boundary = boundaryOf(req);
        if (boundary == null || req.body().isEmpty()) {
            return points;
        }
        for (MultipartBody.Part part : MultipartBody.parse(req.body(), boundary).parts()) {
            if (part.isFile()) {
                points.add(new FuzzPoint(ParamLocation.MULTIPART_FILENAME, part.name(), part.filename()));
            } else {
                points.add(new FuzzPoint(ParamLocation.MULTIPART_FIELD, part.name(), part.content()));
            }
        }
        return points;
    }

    static String boundaryOf(RequestParts req) {
        for (String h : req.headers()) {
            if (h.regionMatches(true, 0, CONTENT_TYPE_PREFIX, 0, CONTENT_TYPE_PREFIX.length())
                    && h.toLowerCase().contains("multipart/form-data")) {
                Matcher m = Pattern.compile("boundary=\"?([^\";]+)\"?").matcher(h);
                if (m.find()) {
                    return m.group(1);
                }
            }
        }
        return null;
    }
}
