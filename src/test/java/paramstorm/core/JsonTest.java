package paramstorm.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonTest {

    @Test
    void quoteEscapesSpecialChars() {
        assertEquals("\"a\\\"b\\\\c\\nd\\te\"", Json.quote("a\"b\\c\nd\te"));
        assertEquals("\"\\u0001\"", Json.quote("\u0001"));
        assertEquals("null", Json.quote(null));
    }

    @Test
    void roundTripStringThroughQuoteAndParse() {
        String original = "line1\nline2\t\"quoted\" \\slash\\ unicode: ✓ é 日本";
        Object parsed = Json.parse(Json.quote(original));
        assertEquals(original, parsed);
    }

    @Test
    void parsesObjectsArraysAndScalars() {
        Object v = Json.parse("{\"a\":1,\"b\":[true,false,null,\"x\"],\"c\":{\"d\":2.5}}");
        Map<String, Object> o = Json.obj(v);
        assertEquals(1, Json.intOf(o.get("a"), -1));
        List<Object> b = Json.arr(o.get("b"));
        assertEquals(4, b.size());
        assertEquals(Boolean.TRUE, b.get(0));
        assertNull(b.get(2));
        assertEquals("x", b.get(3));
        assertEquals(2, Json.intOf(Json.obj(o.get("c")).get("d"), -1));
    }

    @Test
    void parsesEmptyObjectAndArray() {
        assertTrue(Json.obj(Json.parse("{}")).isEmpty());
        assertTrue(Json.arr(Json.parse("[]")).isEmpty());
    }

    @Test
    void parsesUnicodeEscape() {
        assertEquals("A", Json.parse("\"\\u0041\""));
    }

    @Test
    void typedReadersFallBackOnWrongType() {
        Map<String, Object> o = Json.obj(Json.parse("{\"n\":\"notnum\",\"b\":\"notbool\"}"));
        assertEquals(7, Json.intOf(o.get("n"), 7));
        assertFalse(Json.boolOf(o.get("b"), false));
        assertInstanceOf(String.class, o.get("n"));
    }

    @Test
    void rejectsTrailingGarbage() {
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{} junk"));
    }
}
