package io.github.zav.pdfbanao.core.model

/** How the app looks (PRD F18, Settings → Theme). */
enum class AppTheme {
    /** Light or dark, as the phone is set. */
    FollowPhone,
    Light,
    Dark,
}

/**
 * The app's language (PRD F17). It can differ from the phone's language.
 *
 * @property tag the language's code for Android, or null for [Phone].
 */
enum class AppLanguage(
    val tag: String?,
) {
    /** The phone's own language: Hindi on a phone set to Hindi, otherwise English. */
    Phone(null),
    English("en"),
    Hindi("hi"),
}
