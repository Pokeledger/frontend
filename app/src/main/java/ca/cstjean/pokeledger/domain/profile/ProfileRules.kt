package ca.cstjean.pokeledger.domain.profile

object ProfileRules {
    const val DISPLAY_NAME_MAX_LENGTH = 40
    const val BIO_MAX_LENGTH = 160

    fun validate(draft: ProfileDraft): Map<ProfileField, ProfileFieldError> = buildMap {
        if (draft.displayName.codePointCount() > DISPLAY_NAME_MAX_LENGTH) {
            put(ProfileField.DISPLAY_NAME, ProfileFieldError.TOO_LONG)
        }
        if (draft.bio.codePointCount() > BIO_MAX_LENGTH) {
            put(ProfileField.BIO, ProfileFieldError.TOO_LONG)
        }
    }

    fun normalize(draft: ProfileDraft) = ProfileDraft(
        displayName = draft.displayName.trim(),
        bio = draft.bio.trim()
    )

    private fun String.codePointCount() = codePointCount(0, length)
}
