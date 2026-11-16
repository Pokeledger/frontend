package ca.cstjean.pokeledger.ui.profile

import androidx.lifecycle.ViewModel
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AvatarViewModel @Inject constructor(val repository: SocialRepository) : ViewModel()
