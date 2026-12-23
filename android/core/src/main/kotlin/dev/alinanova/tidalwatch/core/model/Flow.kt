package dev.alinanova.tidalwatch.core.model

/** How heavy a day was. [key] is the web app's word for it. */
enum class Flow(val key: String) {
    NONE("none"),
    SPOTTING("spotting"),
    LIGHT("light"),
    MEDIUM("medium"),
    HEAVY("heavy"),
    ;

    companion object {
        fun fromKey(key: String): Flow? = entries.firstOrNull { it.key == key }
    }
}
