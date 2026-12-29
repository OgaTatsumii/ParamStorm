package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParamInjectorTest {

    private final ParamInjector injector = new ParamInjector();

    @Test
    void detectsJsonByContentType() {
        RequestParts req = RequestParts.parse("POST /api HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/json\r\n\r\n{\"a\":1}");
        assertEquals(ParamInjector.Target.JSON, injector.detect(req));
    }

    @Test
    void detectsJsonByBodyShapeEvenWithoutContentType() {
        RequestParts req = RequestParts.parse("POST /api HTTP/1.1\r\nHost: x\r\n\r\n{\"a\":1}");
        assertEquals(ParamInjector.Target.JSON, injector.detect(req));
    }

    @Test
    void detectsFormByContentType() {
        RequestParts req = RequestParts.parse("POST / HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\n\r\nip=1");
        assertEquals(ParamInjector.Target.FORM, injector.detect(req));
    }

    @Test
    void defaultsToQueryForPlainGet() {
        RequestParts req = RequestParts.parse("GET /search?q=a HTTP/1.1\r\nHost: x\r\n\r\n");
        assertEquals(ParamInjector.Target.QUERY, injector.detect(req));
    }

    @Test
    void injectsIntoQueryWithEncoding() {
        RequestParts req = RequestParts.parse("GET /search?q=a HTTP/1.1\r\nHost: x\r\n\r\n");
        String out = injector.inject(req, "isAdmin", "true value");
        assertTrue(out.startsWith("GET /search?q=a&isAdmin=true+value HTTP/1.1"), out);
    }

    @Test
    void injectsIntoQueryWhenNoQueryStringYet() {
        RequestParts req = RequestParts.parse("GET /search HTTP/1.1\r\nHost: x\r\n\r\n");
        String out = injector.inject(req, "role", "admin");
        assertTrue(out.startsWith("GET /search?role=admin HTTP/1.1"), out);
    }

    @Test
    void injectsIntoFormBodyAndUpdatesContentLength() {
        RequestParts req = RequestParts.parse("POST / HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 4\r\n\r\nip=1");
        String out = injector.inject(req, "role", "admin");
        assertTrue(out.endsWith("ip=1&role=admin"), out);
        assertTrue(out.contains("Content-Length: 15"), out);
    }

    @Test
    void injectsIntoJsonObject() {
        RequestParts req = RequestParts.parse("POST /api HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/json\r\n\r\n{\"a\":1}");
        String out = injector.inject(req, "isAdmin", "true");
        assertTrue(out.endsWith("{\"isAdmin\":\"true\",\"a\":1}"), out);
    }

    @Test
    void injectsIntoEmptyJsonObjectWithoutTrailingComma() {
        RequestParts req = RequestParts.parse("POST /api HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/json\r\n\r\n{}");
        String out = injector.inject(req, "role", "admin");
        assertTrue(out.endsWith("{\"role\":\"admin\"}"), out);
    }

    @Test
    void jsonFieldNameAndValueAreQuotedSafely() {
        RequestParts req = RequestParts.parse("POST /api HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/json\r\n\r\n{\"a\":1}");
        String out = injector.inject(req, "x\"y", "a\"b");
        assertTrue(out.endsWith("{\"x\\\"y\":\"a\\\"b\",\"a\":1}"), out);
    }
}
