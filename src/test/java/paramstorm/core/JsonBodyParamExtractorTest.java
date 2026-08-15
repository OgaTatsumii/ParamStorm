package paramstorm.core;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class JsonBodyParamExtractorTest {

    private RequestParts req(String json) {
        String raw = "POST /api HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\n"
                + "Content-Length: " + json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                + "\r\n\r\n" + json;
        return RequestParts.parse(raw);
    }

    @Test
    void extractsTopLevelKeys() {
        List<FuzzPoint> points = new JsonBodyParamExtractor().extract(req("{\"name\":\"joe\",\"age\":25}"));
        assertEquals(2, points.size());
        assertEquals(ParamLocation.JSON_BODY, points.get(0).location());
        assertEquals("name", points.get(0).name());
        assertEquals("joe", points.get(0).originalValue());
        assertEquals("age", points.get(1).name());
        assertEquals("25", points.get(1).originalValue());
    }

    @Test
    void extractsNestedObjectAndArrayAsDottedPaths() {
        List<FuzzPoint> points = new JsonBodyParamExtractor()
                .extract(req("{\"user\":{\"name\":\"a\",\"tags\":[\"x\",\"y\"]}}"));
        List<String> names = points.stream().map(FuzzPoint::name).toList();
        assertEquals(List.of("user.name", "user.tags[0]", "user.tags[1]"), names);
    }

    @Test
    void ignoresBodyWhenContentTypeIsNotJson() {
        RequestParts req = RequestParts.parse(
                "POST /api HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\n\r\nname=joe");
        assertTrue(new JsonBodyParamExtractor().extract(req).isEmpty());
    }

    @Test
    void replaceEscapesPayloadIntoJsonString() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "name", "joe");
        String out = new RequestMutator().mutate(req("{\"name\":\"joe\"}"), p, MutationType.REPLACE, "a\"b");
        assertTrue(out.contains("\"name\":\"a\\\"b\""), out);
    }

    @Test
    void replaceNumericLeafWrapsPayloadAsString() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "age", "25");
        String out = new RequestMutator().mutate(req("{\"age\":25}"), p, MutationType.REPLACE, "'");
        assertTrue(out.contains("\"age\":\"'\""), out);
    }

    @Test
    void appendKeepsOriginalValueBeforePayload() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "name", "joe");
        String out = new RequestMutator().mutate(req("{\"name\":\"joe\"}"), p, MutationType.APPEND, "'");
        assertTrue(out.contains("\"name\":\"joe'\""), out);
    }

    @Test
    void removeDropsKeyAndKeepsOtherFieldsValid() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "name", "joe");
        String out = new RequestMutator().mutate(req("{\"name\":\"joe\",\"age\":25}"), p, MutationType.REMOVE, "");
        int headerEnd = out.indexOf("\r\n\r\n");
        String body = out.substring(headerEnd + 4);
        assertEquals("{\"age\":25}", body);
    }

    @Test
    void removeArrayElementKeepsArrayValid() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "tags[0]", "x");
        String out = new RequestMutator().mutate(req("{\"tags\":[\"x\",\"y\"]}"), p, MutationType.REMOVE, "");
        int headerEnd = out.indexOf("\r\n\r\n");
        String body = out.substring(headerEnd + 4);
        assertEquals("{\"tags\":[\"y\"]}", body);
    }

    @Test
    void mutationUpdatesContentLength() {
        FuzzPoint p = new FuzzPoint(ParamLocation.JSON_BODY, "name", "joe");
        String out = new RequestMutator().mutate(req("{\"name\":\"joe\"}"), p, MutationType.REPLACE, "alexander");
        int headerEnd = out.indexOf("\r\n\r\n");
        String body = out.substring(headerEnd + 4);
        int actualLength = body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        assertTrue(out.contains("Content-Length: " + actualLength));
    }
}
