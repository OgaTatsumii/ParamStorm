package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestMutatorTest {

    private RequestParts req() {
        return RequestParts.parse("GET /search?q=abc&id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
    }

    @Test
    void replaceChangesOnlyTargetValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REPLACE, "%00");
        assertTrue(out.startsWith("GET /search?q=abc&id=%00 HTTP/1.1"));
    }

    @Test
    void appendKeepsOriginalValue() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.APPEND, "'");
        assertTrue(out.startsWith("GET /search?q=abc&id=1' HTTP/1.1"));
    }

    @Test
    void removeDropsTheParam() {
        FuzzPoint p = new FuzzPoint(ParamLocation.QUERY, "id", "1");
        String out = new RequestMutator().mutate(req(), p, MutationType.REMOVE, "");
        assertTrue(out.startsWith("GET /search?q=abc HTTP/1.1"));
    }
}
