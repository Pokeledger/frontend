package ca.cstjean.pokeledger.domain.profile

object ProfileRules {
    /** Limit proposed by the frontend (the plan leaves it open): 500 Unicode code points. */
    const val CONTACT_MESSAGE_MAX_LENGTH = 500

    fun validate(draft: ProfileDraft): Map<ProfileField, ProfileFieldError> = buildMap {
        if (draft.contactMessage.codePointCount() > CONTACT_MESSAGE_MAX_LENGTH) {
            put(ProfileField.CONTACT_MESSAGE, ProfileFieldError.TOO_LONG)
        }
    }

    fun normalize(draft: ProfileDraft) = draft.copy(contactMessage = draft.contactMessage.trim())

    private fun String.codePointCount() = codePointCount(0, length)
}
