package utils

import java.awt.*
import java.awt.image.BufferedImage
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.*
import java.net.URL
import javax.imageio.ImageIO

object Utils {
    private const val FONT_SIZE = 48
    private const val STICKER_SIZE = 512
    private const val DEFAULT_FOLDER_NAME = "stickers"

    private val outputPaths = OutputPaths(Paths.get(System.getProperty("user.dir")))

    fun saveImage(imageUrl: String, name: String, dir: String) {
        val pathName = outputPaths.file(dir, "$name.png")
        val url = URL(imageUrl)
        writeToFile(url, pathName)
    }

    fun saveImage(imageUrl: String, name: String) {
        saveImage(imageUrl, name, DEFAULT_FOLDER_NAME)
    }

    fun writeCaptionImage(caption: String, dir: String) {
        val path = outputPaths.file(dir, "copyright.png")
        // CRLF represents one logical line break, including when sizing the text.
        val normalizedCaption = caption.replace("\r\n", "\n")
        val fontSize = when {
            normalizedCaption.length > 40 -> FONT_SIZE / 4
            normalizedCaption.length > 20 -> FONT_SIZE / 2
            else -> FONT_SIZE
        }
        val font = Font("Roboto", Font.PLAIN, fontSize)
        val fontDimension = Dimension(STICKER_SIZE, STICKER_SIZE)
        val image = createCaptionImage(normalizedCaption, font, fontDimension)
        writePng(image, path)
    }

    fun writeCaptionImage(str: String) {
        writeCaptionImage(str, DEFAULT_FOLDER_NAME)
    }

    fun createDirectory(name: String) {
        val dir = outputPaths.directory(name)
        try {
            Files.createDirectory(dir)
        } catch (existing: FileAlreadyExistsException) {
            // Another legitimate creator may have won. Recheck the same safety rules.
            outputPaths.directory(name)
            if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw existing
        }
    }

    private fun createCaptionImage(str: String, font: Font, dimension: Dimension): BufferedImage {
        val img = BufferedImage(dimension.width, dimension.height, BufferedImage.TYPE_INT_ARGB)

        val g2d = img.createGraphics()
        g2d.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY)
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2d.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY)
        g2d.setRenderingHint(RenderingHints.KEY_DITHERING, RenderingHints.VALUE_DITHER_ENABLE)
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g2d.font = font

        val fm = g2d.fontMetrics
        g2d.color = Color.BLACK

        val lines = str.split("\n")
        val x = (STICKER_SIZE - fm.stringWidth(lines[lines.size - 1])) / 2
        var y = (STICKER_SIZE / lines.size) - fm.ascent / lines.size
        for (line in lines) {
            g2d.drawString(line, x, y)
            y += fm.height
        }

        g2d.dispose()
        return img
    }

    private fun writeToFile(url: URL, pathName: Path) {
        val bufferedImage = ImageIO.read(url)
        val scaledImage = getResizedImage(bufferedImage)
        writePng(scaledImage, pathName)
    }

    private fun writePng(image: BufferedImage, path: Path) {
        Files.newOutputStream(path, CREATE, TRUNCATE_EXISTING, WRITE, NOFOLLOW_LINKS).use {
            check(ImageIO.write(image, "png", it)) { "PNG writer unavailable" }
        }
    }

    private fun getResizedImage(img: BufferedImage): BufferedImage {
        val dimension = getScaledDimension(img)
        val tmp = img.getScaledInstance(dimension.width, dimension.height, Image.SCALE_SMOOTH)
        val dimg = BufferedImage(dimension.width, dimension.height, BufferedImage.TYPE_INT_ARGB)
        val g2d = dimg.createGraphics()
        g2d.drawImage(tmp, 0, 0, null)
        g2d.dispose()
        return dimg
    }

    private fun getScaledDimension(img: BufferedImage): Dimension {
        val width = img.width
        val height = img.height
        val boundWidth = STICKER_SIZE.toLong()
        val boundHeight = STICKER_SIZE.toLong()
        // Keep intermediate products wide; even a narrow image can overflow Int.
        var newWidth = width.toLong()
        var newHeight = height.toLong()

        if (newWidth != boundWidth) {
            newWidth = boundWidth
            newHeight = newWidth * height / width
        }
        if (newHeight > boundHeight) {
            newHeight = boundHeight
            newWidth = newHeight * width / height
        }
        return Dimension(newWidth.coerceAtLeast(1).toInt(), newHeight.coerceAtLeast(1).toInt())
    }
}