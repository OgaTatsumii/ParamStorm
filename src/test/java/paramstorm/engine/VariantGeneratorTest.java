package paramstorm.engine;

import org.junit.jupiter.api.Test;
import paramstorm.core.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class VariantGeneratorTest {

    @Test
    void generatesReplaceAppendRemovePerPayloadPlusBaseline() {
        RequestParts req = RequestParts.parse("GET /s?id=1 HTTP/1.1\r\nHost: x\r\n\r\n");
        List<FuzzPoint> points = new QueryParamExtractor().extract(req);
        List<String> payloads = List.of("'", "%00");

        List<Variant> variants = new VariantGenerator().generate(req, points, payloads);

        // 1 param: REMOVE (1) + (REPLACE+APPEND) x 2 payload (4) = 5, không tính baseline ở đây
        assertEquals(5, variants.size());
        assertTrue(variants.stream().anyMatch(v ->
                v.mutation() == MutationType.REPLACE && v.payload().equals("'")));
        assertTrue(variants.stream().anyMatch(v -> v.mutation() == MutationType.REMOVE));
    }
}
