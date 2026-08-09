package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Bóc các param trong query string của request line: METHOD PATH?a=1&b=2 HTTP/1.1 */
public final class QueryParamExtractor {

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        String[] parts = req.requestLine().split(" ");
        if (parts.length < 2) {
            return points;
        }
        String target = parts[1];
        int q = target.indexOf('?');
        if (q < 0 || q == target.length() - 1) {
            return points;
        }
        String query = target.substring(q + 1);
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            points.add(new FuzzPoint(ParamLocation.QUERY, name, value));
        }
        return points;
    }
}
