package dev.neoplex.core;

import dev.neoplex.core.rules.PortalFill;
import dev.neoplex.core.rules.PortalFill.Cell;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PortalFillTest {
    int looks;

    /** Rows from the top, # is frame, * is where the fire is, a space is open, x is any other block. Outside the picture is open air. */
    List<PortalFill.Spot> fill(String... rows) {
        int sx = 0, sy = 0;
        for (int r = 0; r < rows.length; r++) if (rows[r].indexOf('*') >= 0) { sx = rows[r].indexOf('*'); sy = r; }
        int fx = sx, fy = sy;
        looks = 0;
        return PortalFill.closed((x, y) -> {
            looks++;
            int r = fy - y, c = fx + x;
            char at = r < 0 || r >= rows.length || c < 0 || c >= rows[r].length() ? ' ' : rows[r].charAt(c);
            return at == '#' ? Cell.FRAME : at == 'x' ? Cell.OTHER : Cell.OPEN;
        });
    }

    @Test void closedShapesFill() {
        assertEquals(6, fill("####", "#  #", "#  #", "#* #", "####").size());
        assertEquals(5, fill("  #  ", " # # ", "# * #", " # # ", "  #  ").size());
        assertEquals(6, fill("#### ", "#  # ", "# ###", "#*  #", "#####").size());
    }

    @Test void cornersMayBeMissing() { assertEquals(6, fill(" ## ", "#  #", "#  #", "#* #", " ## ").size()); }

    @Test void openOrMixedFramesDont() {
        assertNull(fill("## #", "#  #", "#  #", "#* #", "####"));
        assertNull(fill("####", "#  x", "#  #", "#* #", "####"));
        assertNull(fill("####", "#  #", "# x#", "#* #", "####"));
    }

    @Test void size() {
        var rows = new String[23];
        for (int i = 0; i < 23; i++) rows[i] = i == 0 || i == 22 ? "#".repeat(23) : "#" + " ".repeat(21) + "#";
        rows[21] = "#*" + " ".repeat(20) + "#";
        assertEquals(441, fill(rows).size());
        var wide = new String[]{"#".repeat(24), "#*" + " ".repeat(21) + "#", "#".repeat(24)};
        assertNull(fill(wide));
    }

    @Test void ordinaryFireAsksAlmostNothing() {
        fill("     ", "  *  ", "xxxxx");
        assertTrue(looks <= 2, "looked " + looks);
        fill("     ", "  *  ", "#####");
        assertTrue(looks <= 25, "looked " + looks);
    }

    @Test void comesOutWhereThereIsRoom() {
        // a low passage on the left, a room on the right
        var spots = fill("  ####", "###  #", "#    #", "#### #", "   #*#", "   ###");
        var land = PortalFill.landing(spots, 2);
        assertEquals(new PortalFill.Area(0, 0, 1, 4), land);
        assertNull(PortalFill.landing(fill("####", "#* #", "####"), 2));
        assertEquals(new PortalFill.Area(-1, 0, 3, 3), PortalFill.landing(fill("#####", "#   #", "#   #", "# * #", "#####"), 2));
    }
}
