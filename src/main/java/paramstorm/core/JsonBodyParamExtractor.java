package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Bóc mọi leaf value trong JSON body (đệ quy qua object/array lồng nhau) thành FuzzPoint.
 * Chỉ áp dụng khi request có header Content-Type: application/json.
 * Tên FuzzPoint là path kiểu "user.name" hoặc "user.tags[0]".
 */
public final class JsonBodyParamExtractor {

    private static final String CONTENT_TYPE_PREFIX = "Content-Type:";

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        if (!isJson(req) || req.body().isBlank()) {
            return points;
        }
        String body = req.body();
        for (JsonLeafParser.Leaf leaf : JsonLeafParser.parse(body)) {
            String raw = body.substring(leaf.valueStart(), leaf.valueEnd());
            points.add(new FuzzPoint(ParamLocation.JSON_BODY, leaf.path(), JsonLeafParser.decodeLiteral(raw)));
        }
        return points;
    }

    private boolean isJson(RequestParts req) {
        for (String h : req.headers()) {
            if (h.regionMatches(true, 0, CONTENT_TYPE_PREFIX, 0, CONTENT_TYPE_PREFIX.length())
                    && h.toLowerCase().contains("application/json")) {
                return true;
            }
        }
        return false;
    }
}
