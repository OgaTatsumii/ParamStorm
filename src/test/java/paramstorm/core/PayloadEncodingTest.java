package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PayloadEncodingTest {

    @Test
    void encodesPerType() {
        assertEquals("a b&c", PayloadEncoding.RAW.encode("a b&c"));
        assertEquals("a+b%26c", PayloadEncoding.QUERY.encode("a b&c"));
        assertEquals("a\\\"b\\\\c", PayloadEncoding.JSON.encode("a\"b\\c"));
        assertEquals("&lt;a&gt;&amp;", PayloadEncoding.XML.encode("<a>&"));
    }

    @Test
    void detectsQueryInRequestLine() {
        String raw = "GET /search?id=1 HTTP/1.1\r\nHost: x\r\n\r\n";
        int offset = raw.indexOf("=1") + 1;   // the "1" value in the query
        assertEquals(PayloadEncoding.QUERY, PayloadEncoding.detect(raw, offset));
    }

    @Test
    void detectsPathAsRaw() {
        String raw = "GET /admin/users HTTP/1.1\r\nHost: x\r\n\r\n";
        int offset = raw.indexOf("users");
        assertEquals(PayloadEncoding.RAW, PayloadEncoding.detect(raw, offset));
    }

    @Test
    void detectsJsonBodyByContentType() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\n\r\n{\"id\":1}";
        int offset = raw.length() - 2;   // inside the body
        assertEquals(PayloadEncoding.JSON, PayloadEncoding.detect(raw, offset));
    }

    @Test
    void detectsXmlBodyByContentType() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\nContent-Type: text/xml\r\n\r\n<a>1</a>";
        int offset = raw.length() - 4;
        assertEquals(PayloadEncoding.XML, PayloadEncoding.detect(raw, offset));
    }
}
