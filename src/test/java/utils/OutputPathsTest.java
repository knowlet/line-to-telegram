package utils;

import java.awt.Dimension;
import java.lang.reflect.Method;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.BeforeClass;
import org.junit.Test;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import static org.junit.Assert.*;

public class OutputPathsTest {
    private static Path root;
    @BeforeClass public static void setup() throws Exception {
        root = Files.createDirectory(Files.createTempDirectory("sticker-output-tests-").resolve("working"));
        System.setProperty("user.dir", root.toString());
        System.setProperty("java.awt.headless", "true");
        Utils.INSTANCE.createDirectory("resized-images");
    }
    private static String title(String text) {
        Document doc = Jsoup.parse("<div class='mdBox03Inner01'><p></p></div>");
        doc.select("p").first().text(text);
        return JsoupUtils.INSTANCE.getPackTitle(doc);
    }
    private static void rejected(Runnable action) {
        try { action.run(); fail("Expected unsafe output path rejection"); }
        catch (IllegalArgumentException expected) { }
    }
    @Test public void rejectsTraversalAcrossAllSinksBeforeReadingImage() {
        String[] unsafe = {"../outside", "a/../../outside", "..\\outside", "\\\\server\\share", "/absolute", "C:\\outside", "a/b", "a\\b", ".", "..", "", "bad\u0000name", "bad\u0085name", "name:stream", "bad?name", "bad*name", "name.", "name ", "CON", "nul.png", "LPT1", "COM¹"};
        for (String name : unsafe) {
            rejected(() -> Utils.INSTANCE.createDirectory(name));
            rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "123", name));
            rejected(() -> Utils.INSTANCE.writeCaptionImage("fixture", name));
        }
        assertFalse(Files.exists(root.getParent().resolve("outside")));
    }
    @Test public void rejectsHtmlTitleTraversalWithoutReinterpretingIt() {
        String name = title("../outside");
        assertEquals("../outside", name);
        rejected(() -> Utils.INSTANCE.createDirectory(name));
        rejected(() -> Utils.INSTANCE.writeCaptionImage("fixture", name));
    }
    @Test public void preservesUnicodeAndOrdinaryNamesAndWritesOfflineImages() throws Exception {
        String name = title("貓咪 café 🐈 v1.2");
        assertEquals("貓咪 café 🐈 v1.2", name);
        Utils.INSTANCE.createDirectory(name);
        Utils.INSTANCE.createDirectory(name);
        Path input = root.resolve("fixture.png");
        ImageIO.write(new BufferedImage(8, 4, BufferedImage.TYPE_INT_ARGB), "png", input.toFile());
        Utils.INSTANCE.saveImage(input.toUri().toString(), "12345678901234567890", name);
        Utils.INSTANCE.writeCaptionImage("offline fixture", name);
        assertEquals(512, ImageIO.read(root.resolve(name).resolve("12345678901234567890.png").toFile()).getWidth());
        assertNotNull(ImageIO.read(root.resolve(name).resolve("copyright.png").toFile()));
        Utils.INSTANCE.createDirectory(".cute");
        Utils.INSTANCE.createDirectory("%2e%2e%2foutside"); // Literal text, never URL decoded.
        assertTrue(Files.isDirectory(root.resolve(".cute")));
        assertTrue(Files.isDirectory(root.resolve("%2e%2e%2foutside")));
    }
    @Test public void captionImagesAreIdenticalForLfAndCrlf() throws Exception {
        String dirLf = "caption-lf", dirCrlf = "caption-crlf";
        Utils.INSTANCE.createDirectory(dirLf);
        Utils.INSTANCE.createDirectory(dirCrlf);
        // The first two fixtures also straddle the 20/40-character font thresholds
        // only when CRLF is counted as two characters.
        String[] captions = {
            "Copyright (C)\nStudio",
            "012345678901234567890123456789\n123456789",
            "©2026\nExample Studio\nAll Rights Reserved",
            "Short\nLonger second line",
            "Single line"
        };
        for (String caption : captions) {
            Utils.INSTANCE.writeCaptionImage(caption, dirLf);
            Utils.INSTANCE.writeCaptionImage(caption.replace("\n", "\r\n"), dirCrlf);
            BufferedImage lf = ImageIO.read(root.resolve(dirLf).resolve("copyright.png").toFile());
            BufferedImage crlf = ImageIO.read(root.resolve(dirCrlf).resolve("copyright.png").toFile());
            assertEquals(512, lf.getWidth());
            assertEquals(512, lf.getHeight());
            int[] pixels = lf.getRGB(0, 0, 512, 512, null, 0, 512);
            assertTrue(java.util.Arrays.stream(pixels).anyMatch(pixel -> (pixel >>> 24) != 0));
            assertArrayEquals(caption, pixels, crlf.getRGB(0, 0, 512, 512, null, 0, 512));
        }
    }
    private static void assertResizedImage(int width, int height, int expectedWidth, int expectedHeight) throws Exception {
        String name = "resize-" + width + "x" + height;
        Path input = root.resolve(name + ".png");
        BufferedImage fixture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) fixture.setRGB(x, y, 0xffff00ff);
        }
        assertTrue(ImageIO.write(fixture, "png", input.toFile()));
        Utils.INSTANCE.saveImage(input.toUri().toString(), name, "resized-images");
        BufferedImage output = ImageIO.read(root.resolve("resized-images").resolve(name + ".png").toFile());
        assertNotNull(output);
        assertEquals(expectedWidth, output.getWidth());
        assertEquals(expectedHeight, output.getHeight());
        assertEquals(0xffff00ff, output.getRGB(output.getWidth() / 2, output.getHeight() / 2));
    }
    @Test public void resizesThinLandscapeImagesWithoutZeroHeight() throws Exception {
        assertResizedImage(513, 1, 512, 1);
        assertResizedImage(1024, 1, 512, 1);
    }
    @Test public void resizesThinPortraitImagesWithoutZeroWidth() throws Exception {
        assertResizedImage(1, 513, 1, 512);
        assertResizedImage(1, 1024, 1, 512);
    }
    @Test public void preservesOnePixelAndExactSizeBoundaries() throws Exception {
        assertResizedImage(512, 1, 512, 1);
        assertResizedImage(1, 512, 1, 512);
        assertResizedImage(1, 1, 512, 512);
        assertResizedImage(512, 512, 512, 512);
    }
    @Test public void preservesOrdinaryResizeProportions() throws Exception {
        assertResizedImage(320, 160, 512, 256);
        assertResizedImage(160, 320, 256, 512);
        assertResizedImage(1024, 512, 512, 256);
        assertResizedImage(512, 1024, 256, 512);
    }
    private static Dimension scaledDimension(int width, int height) throws Exception {
        // Exercise arithmetic boundaries without allocating or rendering a large image.
        BufferedImage fixture = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB) {
            @Override public int getWidth() { return width; }
            @Override public int getHeight() { return height; }
        };
        Method scaledDimension = Utils.class.getDeclaredMethod("getScaledDimension", BufferedImage.class);
        scaledDimension.setAccessible(true);
        return (Dimension) scaledDimension.invoke(Utils.INSTANCE, fixture);
    }
    @Test public void scalesDimensionsAcrossSignedAndUnsignedOverflowBoundaries() throws Exception {
        int[] dimensions = {4194303, 4194304, 4194305, 8388607, 8388608, 8388609, Integer.MAX_VALUE};
        for (int dimension : dimensions) {
            assertEquals(new Dimension(1, 512), scaledDimension(1, dimension));
            assertEquals(new Dimension(512, 1), scaledDimension(dimension, 1));
            assertEquals(new Dimension(512, 512), scaledDimension(dimension, dimension));
        }
        assertEquals(new Dimension(256, 512), scaledDimension(4194304, 8388608));
        assertEquals(new Dimension(512, 256), scaledDimension(8388608, 4194304));
        // Preserve the existing two-stage integer rounding for ordinary inputs.
        assertEquals(new Dimension(512, 512), scaledDimension(1025, 1026));
    }
    @Test public void resizesRealPortraitImageAcrossIntegerOverflowBoundary() throws Exception {
        assertResizedImage(1, 4194304, 1, 512);
    }
    @Test public void defaultOverloadsRemainConfinedAndImageNamesAreChecked() throws Exception {
        Utils.INSTANCE.createDirectory("stickers");
        Utils.INSTANCE.writeCaptionImage("default fixture");
        assertTrue(Files.exists(root.resolve("stickers/copyright.png")));
        Path input = root.resolve("default-fixture.png");
        ImageIO.write(new BufferedImage(4, 8, BufferedImage.TYPE_INT_ARGB), "png", input.toFile());
        Utils.INSTANCE.saveImage(input.toUri().toString(), "42");
        assertEquals(512, ImageIO.read(root.resolve("stickers/42.png").toFile()).getHeight());
        rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "../../outside"));
        rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "..\\outside", "stickers"));
        rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "file:stream", "stickers"));
    }
    @Test public void normalizedPathsHaveImmediateExpectedParents() throws Exception {
        OutputPaths paths = new OutputPaths(root.resolve(".").resolve("unused").resolve(".."));
        assertEquals(root.toRealPath(), paths.directory("pack").getParent());
        assertEquals(root.toRealPath().resolve("pack"), paths.file("pack", "123.png").getParent());
    }
    @Test public void rejectsExistingNonDirectory() throws Exception {
        Files.write(root.resolve("not-directory"), new byte[]{1});
        rejected(() -> Utils.INSTANCE.createDirectory("not-directory"));
        rejected(() -> Utils.INSTANCE.writeCaptionImage("fixture", "not-directory"));
    }
    @Test public void rejectsStaticDirectoryAndFileSymlinks() throws Exception {
        Path outside = Files.createTempDirectory("sticker-outside-target-");
        Files.createSymbolicLink(root.resolve("linked-pack"), outside);
        rejected(() -> Utils.INSTANCE.createDirectory("linked-pack"));
        rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "123", "linked-pack"));
        rejected(() -> Utils.INSTANCE.writeCaptionImage("fixture", "linked-pack"));
        Utils.INSTANCE.createDirectory("symlink-files");
        Path sentinel = Files.write(outside.resolve("sentinel"), new byte[]{1, 2, 3});
        Files.createSymbolicLink(root.resolve("symlink-files/copyright.png"), sentinel);
        Files.createSymbolicLink(root.resolve("symlink-files/123.png"), sentinel);
        rejected(() -> Utils.INSTANCE.writeCaptionImage("fixture", "symlink-files"));
        rejected(() -> Utils.INSTANCE.saveImage("not-a-url", "123", "symlink-files"));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(sentinel));
    }
    @Test public void canonicalizesAnExplicitlySymlinkedRoot() throws Exception {
        Path alias = root.getParent().resolve("working-alias");
        Files.createSymbolicLink(alias, root.toRealPath());
        OutputPaths paths = new OutputPaths(alias);
        assertEquals(root.toRealPath(), paths.directory("pack").getParent());
        assertEquals(root.toRealPath().resolve("pack"), paths.file("pack", "123.png").getParent());
    }
    @Test public void rejectsConsoleDeviceNames() throws Exception {
        OutputPaths paths = new OutputPaths(root);
        for (String name : new String[]{"CONIN$", "conout$", "ConIn$", "CONOUT$"}) {
            try { paths.directory(name); fail("Accepted device directory: " + name); }
            catch (IllegalArgumentException expected) { }
            try { paths.file("pack", name); fail("Accepted device file: " + name); }
            catch (IllegalArgumentException expected) { }
        }
        // Console handles require the exact name, unlike the DOS device stems.
        assertEquals("CONIN$.png", paths.file("pack", "CONIN$.png").getFileName().toString());
        assertEquals("CONOUT$.txt", paths.directory("CONOUT$.txt").getFileName().toString());
    }

    @Test public void concurrentDirectoryCreationIsIdempotent() throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(16);
        try {
            for (int round = 0; round < 100; round++) {
                final String name = "concurrent-pack-" + round;
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> results = new ArrayList<>();
                for (int i = 0; i < 16; i++) {
                    results.add(workers.submit(() -> {
                        start.await();
                        Utils.INSTANCE.createDirectory(name);
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> result : results) result.get(10, TimeUnit.SECONDS);
                assertTrue(Files.isDirectory(root.resolve(name), LinkOption.NOFOLLOW_LINKS));
            }
        } finally {
            workers.shutdownNow();
        }
    }
}
