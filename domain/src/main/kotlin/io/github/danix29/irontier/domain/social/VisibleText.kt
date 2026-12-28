package io.github.danix29.irontier.domain.social

private val INVISIBLE = setOf(CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR)

/** Without control or invisible characters, which the server refuses. Users may paste them without knowing. */
fun String.visible(max: Int): String = filterNot { it.isISOControl() || it.category in INVISIBLE }.trim().take(max).trim()

/** What a name keeps when it travels to the others; empty when it is not one. */
fun visibleName(name: String): String = name.visible(SocialAccount.MAX_NAME)
