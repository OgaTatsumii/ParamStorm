package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Dựng lại raw request sau khi thay/append/xóa một query param. */
public final class RequestMutator {

    public String mutate(RequestParts req, FuzzPoint point, MutationType type, String payload) {
        if (point.location() != ParamLocation.QUERY) {
            throw new IllegalArgumentException("Milestone 1 chỉ hỗ trợ QUERY");
        }
        String[] parts = req.requestLine().split(" ");
        String target = parts[1];
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        String query = q < 0 ? "" : target.substring(q + 1);

        List<String> rebuilt = new ArrayList<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            if (!name.equals(point.name())) {
                rebuilt.add(pair);
                continue;
            }
            switch (type) {
                case REPLACE -> rebuilt.add(name + "=" + payload);
                case APPEND -> rebuilt.add(name + "=" + value + payload);
                case REMOVE -> { /* bỏ qua param này */ }
            }
        }
        String newQuery = String.join("&", rebuilt);
        String newTarget = newQuery.isEmpty() ? path : path + "?" + newQuery;
        parts[1] = newTarget;
        return req.withRequestLine(String.join(" ", parts)).toRaw();
    }
}
