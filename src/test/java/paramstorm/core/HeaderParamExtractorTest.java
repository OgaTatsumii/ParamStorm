package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HeaderParamExtractorTest {

    @Test
    void extractsOnlyAttackableHeaders() {
        RequestParts req = RequestParts.parse(
                "GET /a HTTP/1.1\r\nHost: t.test\r\nUser-Agent: curl\r\n"
                        + "X-Forwarded-For: 1.2.3.4\r\nContent-Type: text/html\r\nAccept: */*\r\n\r\n");
        List<FuzzPoint> points = new HeaderParamExtractor().extract(req);
        List<String> names = points.stream().map(FuzzPoint::name).toList();

        assertTrue(names.contains("Host"));
        assertTrue(names.contains("User-Agent"));
        assertTrue(names.contains("X-Forwarded-For"));
        assertFalse(names.contains("Content-Type"));   // not an attack header
        assertFalse(names.contains("Accept"));
        assertEquals(ParamLocation.HEADER, points.get(0).location());
    }

    @Test
    void capturesHeaderValue() {
        RequestParts req = RequestParts.parse("GET /a HTTP/1.1\r\nReferer: http://x/\r\n\r\n");
        FuzzPoint p = new HeaderParamExtractor().extract(req).get(0);
        assertEquals("Referer", p.name());
        assertEquals("http://x/", p.originalValue());
    }
}
