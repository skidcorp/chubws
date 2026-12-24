package xyz.skidcorp.chubws.utils

private val FORMATTING = Regex("§[0-9A-FK-OR]", RegexOption.IGNORE_CASE)

fun String.removeFormatting(): String = replace(FORMATTING, "")

/** The game's own formula for § colors. Its font renderer doesn't exist yet when HUDs are registered. */
fun argbOf(code: Char): Int {
    val index = code.digitToInt(16)
    val bright = (index shr 3 and 1) * 85
    val red = (index shr 2 and 1) * 170 + bright + if (index == 6) 85 else 0
    val green = (index shr 1 and 1) * 170 + bright
    val blue = (index and 1) * 170 + bright
    return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
}
