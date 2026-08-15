package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestPartsTest {

    private static final String RAW =
            "GET /search?q=abc&id=1 HTTP/1.1\r\n" +
            "Host: example.com\r\n" +
            "Cookie: session=xyz\r\n" +
            "\r\n";

    @Test
    void parsesRequestLineHeadersAndEmptyBody() {
        RequestParts p = RequestParts.parse(RAW);
        assertEquals("GET /search?q=abc&id=1 HTTP/1.1", p.requestLine());
        assertEquals(2, p.headers().size());
        assertEquals("Host: example.com", p.headers().get(0));
        assertEquals("", p.body());
    }

    @Test
    void roundTripsBackToOriginal() {
        RequestParts p = RequestParts.parse(RAW);
        assertEquals(RAW, p.toRaw());
    }

    @Test
    void parsesBody() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\n\r\nname=joe";
        RequestParts p = RequestParts.parse(raw);
        assertEquals("name=joe", p.body());
        assertEquals(raw, p.toRaw());
    }

    @Test
    void withBodyUpdatesContentLengthHeader() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\nContent-Length: 8\r\n\r\nname=joe";
        RequestParts p = RequestParts.parse(raw).withBody("name=alexander");
        assertEquals("name=alexander", p.body());
        assertTrue(p.toRaw().contains("Content-Length: 14"));
    }
}
