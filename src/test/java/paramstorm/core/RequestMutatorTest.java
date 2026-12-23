package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestMutatorTest {

    private RequestParts req() {
        return RequestParts.parse("GET /search?q=abc&id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
    }

    @Test
    void replaceUrlEncodesThePayload() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REPLACE, "%00");
        // '%' trong payload cũng bị encode (thành %25) để không bị hiểu nhầm là 1 escape khác.
        assertTrue(out.startsWith("GET /search?q=abc&id=%2500 HTTP/1.1"));
    }

    @Test
    void appendKeepsOriginalValueAndEncodesOnlyThePayload() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.APPEND, "'");
        assertTrue(out.startsWith("GET /search?q=abc&id=1%27 HTTP/1.1"));
    }

    @Test
    void encodesCharactersThatWouldBreakTheQueryString() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REPLACE, "a&b=c #x");
        assertTrue(out.startsWith("GET /search?q=abc&id=a%26b%3Dc+%23x HTTP/1.1"));
    }

    @Test
    void removeDropsTheParam() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REMOVE, "");
        assertTrue(out.startsWith("GET /search?q=abc HTTP/1.1"));
    }

    private RequestParts formReq() {
        return RequestParts.parse("POST / HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 12\r\n\r\nip=127.0.0.1");
    }

    @Test
    void replaceChangesFormBodyValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.FORM_BODY, "ip", "127.0.0.1");
        String out = new RequestMutator().mutate(formReq(), p, MutationType.REPLACE, "'");
        assertTrue(out.endsWith("ip=%27"), out);   // ' is url-encoded
    }

    @Test
    void formBodyEncodesCharsThatWouldBreakTheBody() {
        RequestParts req = RequestParts.parse("POST / HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 7\r\n\r\na=1&b=2");
        FuzzPoint p = new FuzzPoint(ParamLocation.FORM_BODY, "a", "1");
        String out = new RequestMutator().mutate(req, p, MutationType.REPLACE, "x&y=z");
        // payload encoded so it stays a single value; b=2 untouched
        assertTrue(out.endsWith("a=x%26y%3Dz&b=2"), out);
    }

    @Test
    void jsonReplaceEscapesPayloadAndKeepsValidJson() {
        RequestParts req = RequestParts.parse("POST / HTTP/1.1\r\nHost: x\r\n"
                + "Content-Type: application/json\r\nContent-Length: 20\r\n\r\n{\"user\":\"bob\"}");
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "user", "bob");
        String out = new RequestMutator().mutate(req, p, MutationType.REPLACE, "a\"b\\c");
        // quote and backslash are escaped so the JSON stays well-formed
        assertTrue(out.endsWith("{\"user\":\"a\\\"b\\\\c\"}"), out);
    }

    @Test
    void formBodyMutationUpdatesContentLength() {
        FuzzPoint p = new FuzzPoint(ParamLocation.FORM_BODY, "ip", "127.0.0.1");
        String out = new RequestMutator().mutate(formReq(), p, MutationType.REPLACE, "x");
        assertTrue(out.contains("Content-Length: 4"));
        assertTrue(out.endsWith("ip=x"));
    }

    @Test
    void removeDropsFormBodyParam() {
        FuzzPoint p = new FuzzPoint(ParamLocation.FORM_BODY, "ip", "127.0.0.1");
        String out = new RequestMutator().mutate(formReq(), p, MutationType.REMOVE, "");
        assertTrue(out.endsWith("Content-Length: 0\r\n\r\n"));
    }

    // ---- Header manipulation ----

    private RequestParts hdrReq() {
        return RequestParts.parse("GET /a HTTP/1.1\r\nHost: t.test\r\nX-Forwarded-For: 1.2.3.4\r\n\r\n");
    }

    @Test
    void replaceHeaderValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.HEADER, "X-Forwarded-For", "1.2.3.4");
        String out = new RequestMutator().mutate(hdrReq(), p, MutationType.REPLACE, "127.0.0.1");
        assertTrue(out.contains("X-Forwarded-For: 127.0.0.1"), out);
        assertTrue(out.contains("Host: t.test"), out);          // other headers untouched
    }

    @Test
    void appendHeaderKeepsOriginal() {
        FuzzPoint p = new FuzzPoint(ParamLocation.HEADER, "Host", "t.test");
        String out = new RequestMutator().mutate(hdrReq(), p, MutationType.APPEND, ".evil.com");
        assertTrue(out.contains("Host: t.test.evil.com"), out);
    }

    @Test
    void removeHeaderDropsTheLine() {
        FuzzPoint p = new FuzzPoint(ParamLocation.HEADER, "X-Forwarded-For", "1.2.3.4");
        String out = new RequestMutator().mutate(hdrReq(), p, MutationType.REMOVE, "");
        assertFalse(out.contains("X-Forwarded-For"), out);
        assertTrue(out.contains("Host: t.test"), out);
    }

    @Test
    void headerValueInsertedRaw() {
        FuzzPoint p = new FuzzPoint(ParamLocation.HEADER, "Host", "t.test");
        String out = new RequestMutator().mutate(hdrReq(), p, MutationType.REPLACE, "a b&c'\"");
        assertTrue(out.contains("Host: a b&c'\""), out);        // not url-encoded
    }

    // ---- Selection (bôi đen một đoạn để fuzz) ----

    private static final String SEL_RAW = "GET /a?id=1 HTTP/1.1\r\nHost: x\r\n\r\n";

    @Test
    void selectionReplaceSwapsHighlightedText() {
        int start = SEL_RAW.indexOf("=1") + 1;   // vị trí ký tự "1"
        FuzzPoint p = FuzzPoint.selection(start, start + 1, "1");
        String out = new RequestMutator().mutate(RequestParts.parse(SEL_RAW), p, MutationType.REPLACE, "PWN");
        assertTrue(out.startsWith("GET /a?id=PWN HTTP/1.1"), out);
    }

    @Test
    void selectionAppendKeepsOriginalText() {
        int start = SEL_RAW.indexOf("=1") + 1;
        FuzzPoint p = FuzzPoint.selection(start, start + 1, "1");
        String out = new RequestMutator().mutate(RequestParts.parse(SEL_RAW), p, MutationType.APPEND, "'");
        assertTrue(out.startsWith("GET /a?id=1' HTTP/1.1"), out);
    }

    @Test
    void selectionRemoveDeletesHighlightedText() {
        int start = SEL_RAW.indexOf("=1") + 1;
        FuzzPoint p = FuzzPoint.selection(start, start + 1, "1");
        String out = new RequestMutator().mutate(RequestParts.parse(SEL_RAW), p, MutationType.REMOVE, "");
        assertTrue(out.startsWith("GET /a?id= HTTP/1.1"), out);
    }

    @Test
    void selectionWithJsonEncodingEscapesPayload() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\n"
                + "Content-Length: 14\r\n\r\n{\"user\":\"bob\"}";
        int start = raw.indexOf("bob");
        FuzzPoint p = FuzzPoint.selection(start, start + 3, "bob", PayloadEncoding.JSON);
        String out = new RequestMutator().mutate(RequestParts.parse(raw), p, MutationType.REPLACE, "a\"b");
        // the quote is escaped so the JSON stays valid
        assertTrue(out.endsWith("{\"user\":\"a\\\"b\"}"), out);
    }

    @Test
    void selectionInBodyUpdatesContentLength() {
        String raw = "POST /a HTTP/1.1\r\nHost: x\r\nContent-Length: 4\r\n\r\nid=1";
        int start = raw.length() - 1;   // ký tự "1" cuối body
        FuzzPoint p = FuzzPoint.selection(start, start + 1, "1");
        String out = new RequestMutator().mutate(RequestParts.parse(raw), p, MutationType.REPLACE, "ABCD");
        assertTrue(out.endsWith("id=ABCD"), out);
        assertTrue(out.contains("Content-Length: 7"), out);   // "id=ABCD" = 7 byte
    }
}
