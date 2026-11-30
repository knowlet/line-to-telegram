package utils;

import model.Sticker;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class JsoupUtilsTest {
    private static final String URL = "https://example.test/sticker/123/android/sticker.png";

    private static String[] imageLinks(String... styles) {
        Document doc = Jsoup.parse("<div class='mdCMN09ImgList'><ul class='mdCMN09Ul'></ul></div>");
        for (String style : styles) {
            doc.select("ul").first().appendElement("li").addClass("mdCMN09Li")
                    .appendElement("span").addClass("mdCMN09Image").attr("style", style);
        }
        return JsoupUtils.INSTANCE.getImageLinks(doc);
    }

    @Test public void acceptsUrlWithoutImageParameters() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url(" + URL + ");"));
    }

    @Test public void acceptsUrlWithoutDeclarationSemicolon() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url(" + URL + ")"));
    }

    @Test public void acceptsSingleQuotedUrl() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url('" + URL + "');"));
    }

    @Test public void acceptsDoubleQuotedUrl() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url(\"" + URL + "\");"));
    }

    @Test public void removesWhitespaceOutsideUrl() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url( \t" + URL + " \t);"));
    }

    @Test public void removesOnlyOneMatchingPairOfCssQuotes() {
        assertArrayEquals(new String[]{"'sticker.png'"}, imageLinks("background-image: url(\"'sticker.png'\");"));
    }

    @Test public void preservesLegacyImageParameterRemoval() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url(" + URL + ";compress=true);"));
    }

    @Test public void removesParametersFromSingleQuotedUrl() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url( '" + URL + ";compress=true' );"));
    }

    @Test public void removesParametersFromDoubleQuotedUrl() {
        assertArrayEquals(new String[]{URL}, imageLinks("background-image: url( \"" + URL + ";compress=true\" );"));
    }

    @Test public void preservesQueryAndFragmentWithoutImageParameters() {
        String url = URL + "?variant=original&v=2#image";
        assertArrayEquals(new String[]{url}, imageLinks("background-image: url('" + url + "');"));
    }

    @Test public void preservesOrderAndExistingLastParameterSemantics() {
        String other = URL.replace("/123/", "/456/");
        assertArrayEquals(new String[]{URL + ";first=1", other}, imageLinks(
                "background-image: url(" + URL + ";first=1;compress=true);",
                "background-image: url(" + other + ";compress=true);"));
    }

    @Test public void usesBackgroundImageUrlWhenEarlierDeclarationHasParentheses() {
        String[] links = imageLinks("color: rgb(0,0,0); background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
    }

    @Test public void preservesTrailingNbspInUnquotedUrl() {
        String url = URL + "\u00A0";
        assertArrayEquals(new String[]{url}, imageLinks(
                "background-image: url(\t\r\n\f " + url + " \f\n\r\t);"));
    }

    @Test public void ignoresUrlFunctionInsideCssComment() {
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: /* url(old.png) */ url(new.png)"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: /* url(old.png); */ url(new.png)"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "/* background-image: url(old.png) */ background-image: url(new.png)"));
        assertArrayEquals(new String[]{"https://example.test/sticker/123/*x*/a.png"}, imageLinks(
                "background-image: url(\"https://example.test/sticker/123/*x*/a.png\")"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "content: \"/* background-image: url(old.png); */\"; background-image: url(new.png)"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(old.png); /* background-image: url(mid.png); */ background-image: url(new.png)"));
    }

    @Test public void skipsBackgroundImageWithoutUrl() {
        assertArrayEquals(new String[0], imageLinks(
                "background-image: none; cursor: url(pointer.cur), auto"));
        String[] links = imageLinks(
                "background-image: none; cursor: url(pointer.cur), auto",
                "background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
        assertArrayEquals(new String[]{"pointer.cur"}, imageLinks("cursor: url(pointer.cur), auto"));
    }

    @Test public void usesLastBackgroundImageAtWinningPriority() {
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(old.png); background-image: url(new.png)"));
        assertArrayEquals(new String[]{"important.png"}, imageLinks(
                "background-image: url(important.png) !important; background-image: url(later.png)"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(old.png); background-image: url(new.png) !important"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(old.png) !important; background-image: url(new.png) !important"));
        assertArrayEquals(new String[0], imageLinks(
                "background-image: none !important; background-image: url(new.png)"));
        assertArrayEquals(new String[0], imageLinks(
                "background-image: url(old.png); background-image: none"));
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(old.png) /* !important */; background-image: url(new.png)"));
    }

    @Test public void skipsStylesWithoutAnActiveUrl() {
        String[] links = imageLinks(
                "/* background-image: url(old.png) */",
                "color: red",
                "background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
    }

    @Test public void ignoresEmptyAndMalformedBackgroundImageDeclarations() {
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); background-image:"));
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); background-image: /* url(old.png) */"));
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); background-image: url(old.png) !important extra"));
        assertArrayEquals(new String[]{"important.png"}, imageLinks(
                "background-image: url(important.png) !important /* kept */; background-image: url(later.png)"));
    }

    @Test public void omitsWinningEmptyUrl() {
        String[] links = imageLinks(
                "background-image: url(" + URL + ";compress=true); background-image: url('')",
                "background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
    }

    @Test public void doesNotReviveRejectedBackgroundImage() {
        String[] links = imageLinks(
                "background-image: url(bad.png) !important extra",
                "background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
        assertArrayEquals(new String[0], imageLinks(
                "background-image:; cursor: url(pointer.cur), auto"));
    }

    @Test public void readsUnquotedUrlBeforeCssComment() {
        String[] links = imageLinks(
                "cursor: url(icons/*.cur), auto; background-image: url(" + URL + ")");
        assertArrayEquals(new String[]{URL}, links);
        assertEquals("123", new Sticker(links[0]).getName());
        assertArrayEquals(new String[]{"new.png"}, imageLinks(
                "background-image: url(icons/*.cur); background-image: url(new.png)"));
        assertArrayEquals(new String[]{"icons/*.cur"}, imageLinks(
                "background-image: url(icons/*.cur) !important; background-image: url(later.png)"));
    }

    @Test public void keepsImageWhenLaterValueIsBlankOrNested() {
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); background-image: /* empty */ !important"));
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); --theme: {color: red; background-image: none;}"));
        assertArrayEquals(new String[]{"good.png"}, imageLinks(
                "background-image: url(good.png); --list: [red; background-image: none]"));
    }
}
