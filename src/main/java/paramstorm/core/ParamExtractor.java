package paramstorm.core;

import java.util.ArrayList;
import java.util.List;

/** Bóc toàn bộ FuzzPoint của 1 request: query string + form-urlencoded body + multipart + JSON body. */
public final class ParamExtractor {

    private final QueryParamExtractor queryExtractor = new QueryParamExtractor();
    private final FormBodyParamExtractor formBodyExtractor = new FormBodyParamExtractor();
    private final MultipartParamExtractor multipartExtractor = new MultipartParamExtractor();
    private final JsonBodyParamExtractor jsonBodyExtractor = new JsonBodyParamExtractor();

    public List<FuzzPoint> extract(RequestParts req) {
        List<FuzzPoint> points = new ArrayList<>();
        points.addAll(queryExtractor.extract(req));
        points.addAll(formBodyExtractor.extract(req));
        points.addAll(multipartExtractor.extract(req));
        points.addAll(jsonBodyExtractor.extract(req));
        return points;
    }
}
