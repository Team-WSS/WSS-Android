package com.into.websoso.ui.novelDetail

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.repository.NotificationRepository
import com.into.websoso.data.repository.NovelRepository
import com.into.websoso.data.repository.UserNovelRepository
import com.into.websoso.data.repository.UserRepository
import com.into.websoso.domain.usecase.GetNovelNotificationSettingUseCase
import com.into.websoso.ui.mapper.toUi
import com.into.websoso.ui.novelDetail.model.NovelDetailModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NovelDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val notificationRepository: NotificationRepository,
        private val novelRepository: NovelRepository,
        private val userNovelRepository: UserNovelRepository,
        private val userRepository: UserRepository,
        private val getNovelNotificationSettingUseCase: GetNovelNotificationSettingUseCase,
    ) : ViewModel() {
        private val _novelDetailModel = MutableLiveData<NovelDetailModel>(NovelDetailModel())
        val novelDetailModel: LiveData<NovelDetailModel> get() = _novelDetailModel
        private val _loading = MutableLiveData<Boolean>(false)
        val loading: LiveData<Boolean> get() = _loading
        private val _error = MutableLiveData<Boolean>(false)
        val error: LiveData<Boolean> get() = _error
        private val _isNovelNotificationEnabled = MutableLiveData<Boolean>(false)
        val isNovelNotificationEnabled: LiveData<Boolean> get() = _isNovelNotificationEnabled

        private val libraryCheckpoint = LibraryChanges.checkpoint()

        // If the process was recreated, it lost the previous process's in-flight writes.
        private val restoredDetail = savedStateHandle.contains(DETAIL_OPENED)
        private val _backResult = MutableLiveData<Boolean?>()
        val backResult: LiveData<Boolean?> get() = _backResult

        init {
            savedStateHandle[DETAIL_OPENED] = true
        }

        fun returnToCaller() {
            viewModelScope.launch {
                val changed = LibraryChanges.changedSince(libraryCheckpoint)
                _backResult.value = if (changed == false && restoredDetail) null else changed
            }
        }

        fun updateNovelDetail(novelId: Long) {
            if (loading.value == true) return
            viewModelScope.launch {
                runCatching {
                    _loading.value = true
                    novelRepository.getNovelDetail(novelId)
                }.onSuccess { novelDetail ->
                    _novelDetailModel.value = novelDetail.toUi(novelId)
                    _loading.value = false
                    if (novelDetailModel.value?.isLogin == false) updateLoginStatus()
                    checkIsFirstLaunched()
                }.onFailure {
                    _error.value = true
                    _loading.value = false
                }
            }
        }

        private fun updateLoginStatus() {
            viewModelScope.launch {
                runCatching {
                    userRepository.fetchIsLogin()
                }.onSuccess { isLogin ->
                    // TODO: _novelDetailModel.value = novelDetailModel.value?.copy(isLogin = isLogin)
                    _novelDetailModel.value = novelDetailModel.value?.copy(isLogin = true)
                }.onFailure {
                    throw it
                }
            }
        }

        fun updateUserInterest(novelId: Long) {
            viewModelScope.launch {
                runCatching {
                    _novelDetailModel.value = novelDetailModel.value?.copy(
                        userNovel = novelDetailModel.value?.userNovel?.copy(
                            isUserNovelInterest = novelDetailModel.value
                                ?.userNovel
                                ?.isUserNovelInterest
                                ?.not()
                                ?: false,
                        ) ?: return@runCatching,
                    )
                    novelRepository.saveUserInterest(
                        novelId,
                        novelDetailModel.value?.userNovel?.isUserNovelInterest ?: false,
                    )
                }.onFailure {
                    _novelDetailModel.value = novelDetailModel.value?.copy(
                        userNovel = novelDetailModel.value?.userNovel?.copy(
                            isUserNovelInterest = novelDetailModel.value
                                ?.userNovel
                                ?.isUserNovelInterest
                                ?.not()
                                ?: false,
                        ) ?: return@onFailure,
                    )
                }
            }
        }

        fun deleteUserNovel(novelId: Long) {
            viewModelScope.launch {
                runCatching {
                    userNovelRepository.deleteUserNovel(novelId)
                }.onSuccess {
                    updateNovelDetail(novelId)
                }.onFailure {}
            }
        }

        private fun checkIsFirstLaunched() {
            viewModelScope.launch {
                runCatching {
                    userRepository.fetchNovelDetailFirstLaunched()
                }.onSuccess { isFirstLaunched ->
                    if (novelDetailModel.value?.userNovel?.isAlreadyRated == true) {
                        updateIsFirstLaunched()
                        return@launch
                    }

                    _novelDetailModel.value =
                        novelDetailModel.value?.copy(isFirstLaunched = isFirstLaunched)
                }.onFailure {
                    _novelDetailModel.value = novelDetailModel.value?.copy(isFirstLaunched = true)
                }
            }
        }

        fun updateIsFirstLaunched() {
            viewModelScope.launch {
                runCatching {
                    userRepository.saveNovelDetailFirstLaunched(false)
                }.onSuccess {
                    _novelDetailModel.value =
                        novelDetailModel.value?.copy(isFirstLaunched = false)
                }.onFailure {
                    _novelDetailModel.value = novelDetailModel.value?.copy(isFirstLaunched = true)
                }
            }
        }

        fun updateGenreImage(genreImage: String) {
            _novelDetailModel.value = novelDetailModel.value?.copy(
                novel = novelDetailModel.value?.novel?.copy(
                    novelGenreImage = genreImage,
                ) ?: return,
            )
        }

        fun updateNovelNotificationEnabled(novelId: Long) {
            viewModelScope.launch {
                getNovelNotificationSettingUseCase(novelId).onSuccess { novelNotificationSetting ->
                    _isNovelNotificationEnabled.value =
                        novelNotificationSetting.isCompletionNotificationEnabled ||
                        novelNotificationSetting.isHiatusReturnNotificationEnabled
                }
            }
        }

        fun updateNovelNotificationEnabled(isEnabled: Boolean) {
            _isNovelNotificationEnabled.value = isEnabled
        }

        fun updateNotificationRead(notificationId: Long) {
            if (notificationId == DEFAULT_NOTIFICATION_ID) return
            viewModelScope.launch {
                runCatching { notificationRepository.fetchNotificationRead(notificationId) }
            }
        }

        companion object {
            private const val DETAIL_OPENED = "novelDetailOpened"
            const val DEFAULT_NOTIFICATION_ID: Long = -1
        }
    }
