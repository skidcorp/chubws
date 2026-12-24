package xyz.skidcorp.chubws.game

/** The eight BedWars team colors. [texture] is the file name under assets/chubws/textures/beds. */
enum class TeamColor(val code: Char, val texture: String) {
    RED('c', "red"),
    BLUE('9', "blue"),
    GREEN('a', "green"),
    YELLOW('e', "yellow"),
    AQUA('b', "aqua"),
    WHITE('f', "white"),
    PINK('d', "pink"),
    GRAY('8', "gray");

    /** "Red" */
    val displayName: String = name.lowercase().replaceFirstChar { it.uppercase() }

    companion object {
        fun byName(name: String): TeamColor? = entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }
}
