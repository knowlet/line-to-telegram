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

        // For each span element get style attr and a clear url from it
        val imageUrls = arrayListOf<String>()
        imageElements.forEach { imageUrls.add(getUrlFromStyle(it.attr("style"))) }

        return imageUrls.toTypedArray()
    }

    // Select each li element with image by selecting of div -> ul -> li
    private fun getListElements(doc: Element): Elements {
        val imageList = doc.select("div.mdCMN09ImgList").first()
        return imageList.select("ul.mdCMN09Ul").first().select("li.mdCMN09Li")
    }

    // Read the url() argument from background-image, then keep optional image-parameter removal.
    // CSS whitespace is only space, tab, LF, CR, and FF; Unicode trim would also strip U+00A0.
    private fun getUrlFromStyle(style: String): String {
        val cssUrl = trimCssWhitespace(urlArgument(style))
        val urlWithArgs = if (cssUrl.startsWith("\"")) cssUrl.removeSurrounding("\"")
            else cssUrl.removeSurrounding("'")
        return urlWithArgs.substringBeforeLast(";")
    }

    private fun trimCssWhitespace(value: String) =
            value.trim { it == ' ' || it == '\t' || it == '\n' || it == '\r' || it == '\u000C' }

    private fun urlArgument(style: String): String {
        val valueStart = backgroundImageValueStart(style)
        if (valueStart >= 0) {
            val token = indexOfUrlFunction(style, valueStart, declarationValueEnd(style, valueStart))
            if (token >= 0) return readUrlInterior(style, token + 4)
        }
        val token = indexOfUrlFunction(style, 0, style.length)
        if (token >= 0) return readUrlInterior(style, token + 4)
        return style.substring(style.indexOf('(') + 1, style.indexOf(')'))
    }

    // Declaration starts at the beginning of the style or after ';' outside quotes and functions.
    private fun backgroundImageValueStart(style: String): Int {
        val name = "background-image"
        var quote: Char? = null
        var depth = 0
        var i = 0
        while (i < style.length) {
            val c = style[i]
            if (quote != null) {
                if (c == quote) quote = null
                i++
                continue
            }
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
            if (depth == 0 && (i == 0 || style[i - 1] == ';')) {
                var nameAt = i
                while (nameAt < style.length && isCssWhitespace(style[nameAt])) nameAt++
                val afterName = nameAt + name.length
                if (style.regionMatches(nameAt, name, 0, name.length, true)
                        && (afterName >= style.length || isCssWhitespace(style[afterName]) || style[afterName] == ':')) {
                    var colon = afterName
                    while (colon < style.length && isCssWhitespace(style[colon])) colon++
                    if (colon < style.length && style[colon] == ':') return colon + 1
                }
            }
            i++
        }
        return -1
    }

    private fun declarationValueEnd(style: String, valueStart: Int): Int {
        var quote: Char? = null
        var depth = 0
        var i = valueStart
        while (i < style.length) {
            val c = style[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else when (c) {
                '"', '\'' -> quote = c
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                ';' -> if (depth == 0) return i
            }
            i++
        }
        return style.length
    }

    private fun indexOfUrlFunction(style: String, start: Int, end: Int): Int {
        var quote: Char? = null
        var i = start
        while (i < end) {
            val c = style[i]
            if (quote != null) {
                if (c == quote) quote = null
                i++
                continue
            }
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
