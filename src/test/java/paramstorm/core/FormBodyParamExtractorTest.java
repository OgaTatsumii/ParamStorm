package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FormBodyParamExtractorTest {

    @Test
    void extractsEachFormBodyParam() {
        RequestParts req = RequestParts.parse(
                "POST / HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\n"
                        + "Content-Length: 17\r\n\r\nip=127.0.0.1&a=1");
        List<FuzzPoint> points = new FormBodyParamExtractor().extract(req);

        assertEquals(2, points.size());
        assertEquals(ParamLocation.FORM_BODY, points.get(0).location());
        assertEquals("ip", points.get(0).name());
        assertEquals("127.0.0.1", points.get(0).originalValue());
        assertEquals("a", points.get(1).name());
    }

    @Test
    void ignoresBodyWhenContentTypeIsNotFormUrlEncoded() {
        RequestParts req = RequestParts.parse(
                "POST / HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\n\r\n{\"ip\":\"127.0.0.1\"}");
        assertTrue(new FormBodyParamExtractor().extract(req).isEmpty());
    }

    @Test
    void emptyBodyReturnsEmpty() {
        RequestParts req = RequestParts.parse(
                "POST / HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\n\r\n");
        assertTrue(new FormBodyParamExtractor().extract(req).isEmpty());
    }
}
