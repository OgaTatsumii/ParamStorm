package paramstorm.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Bóc các header "đáng tấn công" của request thành FuzzPoint (HEADER) để test header
 * manipulation: Host header injection, IP spoofing (X-Forwarded-For...), cache poisoning...
 *
 * <p>Chỉ lấy một tập header chọn lọc đang có trong request (thay vì mọi header) để không
 * làm nổ số lượng request và tập trung vào những header thực sự hay bị lạm dụng.
 * Header bất kỳ khác vẫn fuzz được thủ công bằng tính năng bôi đen §...§.
 */
public final class HeaderParamExtractor {

    private static final Set<String> FUZZABLE = Set.of(
            "user-agent", "referer", "origin", "host",
            "x-forwarded-for", "x-forwarded-host", "x-forwarded-proto", "x-forwarded-server",
            "x-real-ip", "x-original-url", "x-rewrite-url", "x-host", "x-http-host-override",
            "true-client-ip", "cf-connecting-ip", "forwarded", "client-ip", "x-client-ip");

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        for (String line : req.headers()) {
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String name = line.substring(0, colon).trim();
            if (!FUZZABLE.contains(name.toLowerCase())) {
                continue;
            }
            String value = line.substring(colon + 1).trim();
            points.add(new FuzzPoint(ParamLocation.HEADER, name, value));
        }
        return points;
    }
}
