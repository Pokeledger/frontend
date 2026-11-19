package ca.cstjean.pokeledger.ui.common

import androidx.lifecycle.SavedStateHandle

/**
 * Forgets everything [this] saved. Called when its ViewModel ends for good (end of the session or of the
 * activity): what was typed must not outlive it in the activity's saved state.
 */
internal fun SavedStateHandle.clearAll() = keys().forEach { remove<Any?>(it) }
