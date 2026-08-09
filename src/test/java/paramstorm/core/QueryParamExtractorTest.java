package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class QueryParamExtractorTest {

    @Test
    void extractsEachQueryParam() {
        RequestParts req = RequestParts.parse(
                "GET /search?q=abc&id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);

        assertEquals(2, points.size());
        assertEquals(ParamLocation.QUERY, points.get(0).location());
        assertEquals("q", points.get(0).name());
        assertEquals("abc", points.get(0).originalValue());
        assertEquals("id", points.get(1).name());
        assertEquals("1", points.get(1).originalValue());
    }

    @Test
    void noQueryReturnsEmpty() {
        RequestParts req = RequestParts.parse("GET /home HTTP/1.1\r\nHost: x\r\n\r\n");
        assertTrue(new QueryParamExtractor().extract(req).isEmpty());
    }
}
