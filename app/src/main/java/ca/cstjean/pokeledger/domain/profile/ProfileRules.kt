package ca.cstjean.pokeledger.domain.profile

object ProfileRules {
    /** Limit proposed by the frontend (the plan leaves it open): 500 Unicode code points. */
    const val CONTACT_MESSAGE_MAX_LENGTH = 500
    const val DISPLAY_NAME_MAX_LENGTH = 20

    fun validate(draft: ProfileDraft): Map<ProfileField, ProfileFieldError> = buildMap {
        if (draft.displayName != null &&
            draft.displayName.codePointCount() !in 1..DISPLAY_NAME_MAX_LENGTH
        ) {
            put(ProfileField.DISPLAY_NAME, ProfileFieldError.TOO_LONG)
        }
        if (draft.contactMessage.codePointCount() > CONTACT_MESSAGE_MAX_LENGTH) {
            put(ProfileField.CONTACT_MESSAGE, ProfileFieldError.TOO_LONG)
        }
    }

    fun normalize(draft: ProfileDraft) = draft.copy(
        contactMessage = draft.contactMessage.trim(),
        displayName = draft.displayName?.trim()
    )

    private fun String.codePointCount() = codePointCount(0, length)
}
