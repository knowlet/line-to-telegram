package utils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class CaptionTest {
    private static final String NL = System.lineSeparator();
    private String caption(String input) {
        Document doc = Jsoup.parse("<p class=mdCMN09Copy></p>");
        doc.select("p.mdCMN09Copy").first().text(input);
        return JsoupUtils.INSTANCE.getCopyrightCaption(doc);
    }
    @Test public void preservesNormalCopyright() {
        assertEquals("Copyright (C)" + NL + "Example Studio" + NL + "All Rights Reserved",
                     caption("Copyright (C) Example Studio All Rights Reserved"));
    }
    @Test public void preservesAuthorWithoutSeparator() {
        assertEquals("Copyright (C)" + NL + "Example", caption("Copyright (C)Example"));
    }
    @Test public void preservesUnicodeWithoutSeparator() {
        assertEquals("Copyright (C)" + NL + "作者", caption("Copyright (C)作者"));
        assertEquals("Copyright (C)" + NL + "😀作者", caption("Copyright (C)😀作者"));
        assertEquals("Copyright (C)" + NL + "𠮷", caption("Copyright (C)𠮷"));
    }
    @Test public void selectsFullCopyrightMarker() {
        assertEquals("(C) prefix Copyright (C)" + NL + "Example",
                     caption("(C) prefix Copyright (C) Example"));
    }
    @Test public void matchesFullRightsMarker() {
        assertEquals("Copyright (C)" + NL + "Allison Studio" + NL + "All Rights Reserved",
                     caption("Copyright (C) Allison Studio All Rights Reserved"));
    }
    @Test public void keepsAdjacentRightsMarkerIntact() {
        assertEquals("Copyright (C)" + NL + "All Rights Reserved",
                     caption("Copyright (C)All Rights Reserved"));
    }
    @Test public void avoidsDuplicateAndLeadingBreaks() {
        assertEquals("Copyright (C)" + NL + "All Rights Reserved",
                     caption("Copyright (C) All Rights Reserved"));
        assertEquals("©2026" + NL + "All Rights Reserved",
                     caption("©2026 All Rights Reserved"));
        assertEquals("All Rights Reserved", caption("All Rights Reserved"));
    }
    @Test public void retainsNormalYear() {
        assertEquals("©2026" + NL + "Example", caption("©2026 Example"));
    }
    @Test public void retainsMarkerOnly() {
        assertEquals("Copyright (C)", caption("Copyright (C)"));
        assertEquals("©2026", caption("©2026"));
    }
    @Test public void retainsUnknownFormats() {
        assertEquals("Example Studio ©2026", caption("Example Studio ©2026"));
        assertEquals("", caption(""));
        assertEquals("Copyright © LINE Corporation", caption("Copyright © LINE Corporation"));
    }
}
