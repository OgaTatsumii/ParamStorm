package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Bóc các param trong body dạng form-urlencoded: a=1&b=2.
 * Chỉ áp dụng khi request có header Content-Type: application/x-www-form-urlencoded.
 */
public final class FormBodyParamExtractor {

    private static final String CONTENT_TYPE_PREFIX = "Content-Type:";

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        if (!isFormUrlEncoded(req) || req.body().isEmpty()) {
            return points;
        }
        for (String pair : req.body().split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            points.add(new FuzzPoint(ParamLocation.FORM_BODY, name, value));
        }
        return points;
    }

    private boolean isFormUrlEncoded(RequestParts req) {
        for (String h : req.headers()) {
            if (h.regionMatches(true, 0, CONTENT_TYPE_PREFIX, 0, CONTENT_TYPE_PREFIX.length())
                    && h.toLowerCase().contains("application/x-www-form-urlencoded")) {
                return true;
            }
        }
        return false;
    }
}
