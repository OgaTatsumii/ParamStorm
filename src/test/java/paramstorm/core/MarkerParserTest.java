package paramstorm.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MarkerParserTest {

    @Test
    void parsesSingleMarkerPairToRangeInCleanString() {
        // "id=§1§&x=2" -> clean "id=1&x=2", range bao đúng "1"
        MarkerParser.Marked m = MarkerParser.parse("id=§1§&x=2");
        assertEquals("id=1&x=2", m.clean());
        assertEquals(1, m.ranges().size());
        int[] r = m.ranges().get(0);
        assertEquals("1", m.clean().substring(r[0], r[1]));
    }

    @Test
    void parsesMultiplePairsWithShiftedOffsets() {
        // hai vị trí: "a" và "b"
        MarkerParser.Marked m = MarkerParser.parse("x=§a§&y=§b§");
        assertEquals("x=a&y=b", m.clean());
        assertEquals(2, m.ranges().size());
        assertEquals("a", m.clean().substring(m.ranges().get(0)[0], m.ranges().get(0)[1]));
        assertEquals("b", m.clean().substring(m.ranges().get(1)[0], m.ranges().get(1)[1]));
    }

    @Test
    void ignoresUnmatchedMarker() {
        MarkerParser.Marked m = MarkerParser.parse("id=§1&x=2");
        assertEquals("id=1&x=2", m.clean());
        assertTrue(m.ranges().isEmpty());
    }

    @Test
    void wrapInsertsMarkersAroundRange() {
        String text = "id=1&x=2";
        String wrapped = MarkerParser.wrap(text, 3, 4);   // quanh "1"
        assertEquals("id=§1§&x=2", wrapped);
    }

    @Test
    void stripRemovesAllMarkers() {
        assertEquals("id=1", MarkerParser.stripMarkers("id=§1§"));
        assertFalse(MarkerParser.hasMarkers("id=1"));
        assertTrue(MarkerParser.hasMarkers("id=§1§"));
    }
}
