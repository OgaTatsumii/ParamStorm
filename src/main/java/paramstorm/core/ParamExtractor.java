package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Bóc toàn bộ FuzzPoint của 1 request: query + form-urlencoded + multipart + JSON body + header. */
public final class ParamExtractor {

    private final QueryParamExtractor queryExtractor = new QueryParamExtractor();
    private final FormBodyParamExtractor formBodyExtractor = new FormBodyParamExtractor();
    private final MultipartParamExtractor multipartExtractor = new MultipartParamExtractor();
    private final JsonBodyParamExtractor jsonBodyExtractor = new JsonBodyParamExtractor();
    private final HeaderParamExtractor headerExtractor = new HeaderParamExtractor();

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        points.addAll(queryExtractor.extract(req));
        points.addAll(formBodyExtractor.extract(req));
        points.addAll(multipartExtractor.extract(req));
        points.addAll(jsonBodyExtractor.extract(req));
        points.addAll(headerExtractor.extract(req));
        return points;
    }
}
