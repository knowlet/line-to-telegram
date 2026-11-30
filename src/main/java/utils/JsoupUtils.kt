package utils

import org.jsoup.nodes.Element
import org.jsoup.select.Elements

object JsoupUtils {
    private const val LINE_CORP = "Copyright © LINE Corporation"
    private const val RIGHTS = "All Rights Reserved"

    private val NEW_LINE = System.getProperty("line.separator")

    fun getImageLinks(doc: Element): Array<String> {
        val imageList = getListElements(doc)

        // From each li element select span that contains img url in it style
        // We get first because li contains only one span
        val imageElements = arrayListOf<Element>()
        imageList.forEach { imageElements.add(it.select("span.mdCMN09Image").first()) }

        // For each span element get style attr and a clear url from it.
        // A background-image without url() is a missing image and is omitted.
        val imageUrls = arrayListOf<String>()
        imageElements.forEach {
            val url = getUrlFromStyle(it.attr("style"))
            if (url != null) imageUrls.add(url)
        }

        return imageUrls.toTypedArray()
    }

    // Select each li element with image by selecting of div -> ul -> li
    private fun getListElements(doc: Element): Elements {
        val imageList = doc.select("div.mdCMN09ImgList").first()
        return imageList.select("ul.mdCMN09Ul").first().select("li.mdCMN09Li")
    }

    // Read the winning background-image url(), then keep optional image-parameter removal.
    // CSS whitespace is only space, tab, LF, CR, and FF; Unicode trim would also strip U+00A0.
    // Null means this style has no usable url(), so the span is omitted.
    private fun getUrlFromStyle(style: String): String? {
        val argument = backgroundImageArgument(style) ?: return null
        val cssUrl = trimCssWhitespace(argument)
        val urlWithArgs = if (cssUrl.startsWith("\"")) cssUrl.removeSurrounding("\"")
            else cssUrl.removeSurrounding("'")
        return urlWithArgs.substringBeforeLast(";")
    }

    private fun trimCssWhitespace(value: String) =
            value.trim { it == ' ' || it == '\t' || it == '\n' || it == '\r' || it == '\u000C' }

    private class ImageDeclaration(val important: Boolean, val urlInterior: String?)

    // Later applicable background-image wins. !important beats normal priority.
    // A url() elsewhere in the style is used only when background-image is absent.
    private fun backgroundImageArgument(style: String): String? {
        val declarations = backgroundImageDeclarations(style)
        if (declarations.isEmpty()) {
            val token = indexOfUrlFunction(style, 0, style.length)
            if (token >= 0) return readUrlInterior(style, token + 4)
            return null
        }
        var useImportant = false
        for (declaration in declarations) {
            if (declaration.important) useImportant = true
        }
        var winner: ImageDeclaration? = null
        for (declaration in declarations) {
            if (declaration.important == useImportant) winner = declaration
        }
        return winner!!.urlInterior
    }

    // Declarations start at the beginning of the style or after ';' outside quotes, comments, and functions.
    private fun backgroundImageDeclarations(style: String): List<ImageDeclaration> {
        val found = arrayListOf<ImageDeclaration>()
        val name = "background-image"
        var quote: Char? = null
        var depth = 0
        var i = 0
        var atDeclaration = true
        while (i < style.length) {
            if (quote != null) {
                if (style[i] == quote) quote = null
                i++
                continue
            }
            val comment = commentEnd(style, i, style.length)
            if (comment >= 0) {
                i = comment
                continue
            }
            val c = style[i]
            if (c == '"' || c == '\'') {
                quote = c
                i++
                continue
            }
            if (c == '(') {
                depth++
                i++
                continue
            }
            if (c == ')') {
                if (depth > 0) depth--
                i++
                continue
            }
            if (depth == 0 && c == ';') {
                atDeclaration = true
                i++
                continue
            }
            if (depth == 0 && atDeclaration) {
                if (isCssWhitespace(c)) {
                    i++
                    continue
                }
                val afterName = i + name.length
                if (style.regionMatches(i, name, 0, name.length, true) && isPropertyBoundary(style, afterName)) {
                    val colon = colonAfterName(style, afterName)
                    if (colon >= 0) {
                        val valueStart = colon + 1
                        val valueEnd = declarationValueEnd(style, valueStart)
                        val declaration = imageDeclaration(style, valueStart, valueEnd)
                        if (declaration != null) found.add(declaration)
                        i = valueEnd
                        continue
                    }
                }
                atDeclaration = false
            }
            i++
        }
        return found
    }

    private fun isPropertyBoundary(style: String, afterName: Int): Boolean {
        if (afterName >= style.length) return true
        val c = style[afterName]
        if (c == ':' || isCssWhitespace(c)) return true
        return c == '/' && afterName + 1 < style.length && style[afterName + 1] == '*'
    }

    private fun colonAfterName(style: String, start: Int): Int {
        var i = start
        while (i < style.length) {
            val comment = commentEnd(style, i, style.length)
            if (comment >= 0) {
                i = comment
                continue
            }
            if (isCssWhitespace(style[i])) {
                i++
                continue
            }
            return if (style[i] == ':') i else -1
        }
        return -1
    }

    private fun declarationValueEnd(style: String, valueStart: Int): Int {
        var quote: Char? = null
        var depth = 0
        var i = valueStart
        while (i < style.length) {
            if (quote != null) {
                if (style[i] == quote) quote = null
                i++
                continue
            }
            val comment = commentEnd(style, i, style.length)
            if (comment >= 0) {
                i = comment
                continue
            }
            val c = style[i]
            if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '(') {
                depth++
            } else if (c == ')') {
                if (depth > 0) depth--
            } else if (c == ';' && depth == 0) {
                return i
            }
            i++
        }
        return style.length
    }

    // Empty and comment-only values, and !important followed by other tokens, do not enter the cascade.
    private fun imageDeclaration(style: String, valueStart: Int, valueEnd: Int): ImageDeclaration? {
        if (isBlankValue(style, valueStart, valueEnd)) return null
        val important = importantFlag(style, valueStart, valueEnd) ?: return null
        val token = indexOfUrlFunction(style, valueStart, valueEnd)
        val interior = if (token >= 0) readUrlInterior(style, token + 4) else null
        return ImageDeclaration(important, interior)
    }

    private fun isBlankValue(style: String, start: Int, end: Int): Boolean {
        var i = start
        while (i < end) {
            val comment = commentEnd(style, i, end)
            if (comment >= 0) {
                i = comment
                continue
            }
            if (!isCssWhitespace(style[i])) return false
            i++
        }
        return true
    }

    // True for a well-formed !important, false when absent, null when other tokens follow it.
    private fun importantFlag(style: String, start: Int, end: Int): Boolean? {
        var quote: Char? = null
        var depth = 0
        var i = start
        while (i < end) {
            if (quote != null) {
                if (style[i] == quote) quote = null
                i++
                continue
            }
            val comment = commentEnd(style, i, end)
            if (comment >= 0) {
                i = comment
                continue
            }
            val c = style[i]
            if (c == '"' || c == '\'') {
                quote = c
                i++
                continue
            }
            if (c == '(') {
                depth++
                i++
                continue
            }
            if (c == ')') {
                if (depth > 0) depth--
                i++
                continue
            }
            if (depth == 0 && c == '!') {
                val after = importantKeywordEnd(style, i + 1, end)
                if (after >= 0) {
                    if (!isBlankValue(style, after, end)) return null
                    return true
                }
            }
            i++
        }
        return false
    }

    private fun importantKeywordEnd(style: String, start: Int, end: Int): Int {
        var i = start
        while (i < end) {
            val comment = commentEnd(style, i, end)
            if (comment >= 0) {
                i = comment
                continue
            }
            if (!isCssWhitespace(style[i])) break
            i++
        }
        val word = "important"
        if (i + word.length > end || !style.regionMatches(i, word, 0, word.length, true)) return -1
        val after = i + word.length
        if (after < end && isIdentChar(style[after])) return -1
        return after
    }

    // Index of the first url() outside quotes and CSS comments. -1 when absent.
    private fun indexOfUrlFunction(style: String, start: Int, end: Int): Int {
        var quote: Char? = null
        var i = start
        while (i < end) {
            if (quote != null) {
                if (style[i] == quote) quote = null
                i++
                continue
            }
            val comment = commentEnd(style, i, end)
            if (comment >= 0) {
                i = comment
                continue
            }
            val c = style[i]
            if (c == '"' || c == '\'') {
                quote = c
                i++
                continue
            }
            if (i + 4 <= end && style.regionMatches(i, "url(", 0, 4, true)
                    && (i == 0 || !isIdentChar(style[i - 1]))) {
                return i
            }
            i++
        }
        return -1
    }

    // Index after a /* */ comment starting at i, or -1 when i is not a comment.
    // An unclosed comment consumes through end. Comments are not recognized inside quotes.
    private fun commentEnd(style: String, i: Int, end: Int): Int {
        if (i + 1 >= end || style[i] != '/' || style[i + 1] != '*') return -1
        var j = i + 2
        while (j + 1 < end) {
            if (style[j] == '*' && style[j + 1] == '/') return j + 2
            j++
        }
        return end
    }

    // Quoted arguments keep ')' and ';'; unquoted arguments stop at the closing ')'.
    private fun readUrlInterior(style: String, argumentStart: Int): String {
        var quote: Char? = null
        var i = argumentStart
        while (i < style.length) {
            val c = style[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else when (c) {
                '"', '\'' -> quote = c
                ')' -> return style.substring(argumentStart, i)
            }
            i++
        }
        return style.substring(argumentStart)
    }

    private fun isCssWhitespace(c: Char) =
            c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000C'

    private fun isIdentChar(c: Char) = c.isLetterOrDigit() || c == '-' || c == '_'

    fun getCopyrightCaption(doc: Element): String {
        val element = doc.select("p.mdCMN09Copy")
        val text = element.text()
        val builder = StringBuilder(text)
        val firstSpace = text.split(" ")[0]
        var offset: Int
        when {
            text == LINE_CORP -> return LINE_CORP
            text.contains("Copyright (C)") -> {
                offset = builder.indexOf("(C)") + 3
                builder.insert(offset, NEW_LINE)
                builder.delete(offset + NEW_LINE.length, offset + NEW_LINE.length + 1)
            }
            firstSpace.matches("©\\d{4}".toRegex()) -> {
                offset = builder.indexOf("©") + firstSpace.length
                builder.insert(offset, NEW_LINE)
                builder.delete(offset + NEW_LINE.length, offset + NEW_LINE.length + 1)
            }
        }
        if (text.contains(RIGHTS)) {
            offset = builder.indexOf("All")
            builder.insert(offset, NEW_LINE)
        }
        return builder.toString()
    }

    fun getPackTitle(doc: Element): String {
        val element = doc.select("div.mdBox03Inner01 p").first()
        return element.text()
    }

}
