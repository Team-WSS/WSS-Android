package com.into.websoso.ui.createFeed

import android.net.Uri
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.domain.usecase.GetSearchedNovelsUseCase
import com.into.websoso.ui.createFeed.model.ExistingImagesState
import com.into.websoso.ui.createFeed.model.SearchNovelUiState
import com.into.websoso.ui.feedDetail.model.EditFeedModel
import com.into.websoso.ui.mapper.toUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CreateFeedViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val getSearchedNovelsUseCase: GetSearchedNovelsUseCase,
        private val feedRepository: UpdatedFeedRepository,
    ) : ViewModel() {
        private val _searchNovelUiState: MutableLiveData<SearchNovelUiState> =
            MutableLiveData(SearchNovelUiState())
        val searchNovelUiState: LiveData<SearchNovelUiState> get() = _searchNovelUiState

        private val _selectedNovelTitle: MutableLiveData<String> = MutableLiveData()
        val selectedNovelTitle: LiveData<String> get() = _selectedNovelTitle

        private val _existingImagesState = MutableStateFlow<ExistingImagesState>(ExistingImagesState.None)
        val existingImagesState: StateFlow<ExistingImagesState> get() = _existingImagesState

        private var addedImages: List<Uri> = emptyList()

        private val _attachedImages = MutableStateFlow<List<Uri>>(emptyList())
        val attachedImages: StateFlow<List<Uri>> get() = _attachedImages

        private val _exceedingImageCountEvent: MutableSharedFlow<Unit> = MutableSharedFlow()
        val exceedingImageCountEvent: SharedFlow<Unit> get() = _exceedingImageCountEvent.asSharedFlow()

        private val _updateFeedSuccessEvent: MutableSharedFlow<Unit> = MutableSharedFlow()
        val updateFeedSuccessEvent: SharedFlow<Unit> get() = _updateFeedSuccessEvent.asSharedFlow()

        private val _isUploading: MutableLiveData<Boolean> = MutableLiveData(false)
        val isUploading: LiveData<Boolean> get() = _isUploading

        val isActivated: MediatorLiveData<Boolean> = MediatorLiveData(false)
        val isSpoiled: MutableLiveData<Boolean> = MutableLiveData(false)
        val isPublic: MutableLiveData<Boolean> = MutableLiveData(true)
        val content: MutableLiveData<String> = MutableLiveData("")

        private var novelId: Long? = null
        private var searchedText = ""
        private var existingImagesFeedId: Long? = null
        private var expectedExistingImageCount = 0

        /**
         * 더 첨부할 수 있는 사진 수입니다. 아직 불러오지 못한 기존 사진도 자리를 차지합니다.
         */
        val remainingImageCount: Int
            get() = MAX_IMAGE_COUNT - existingImageCount() - addedImages.size

        init {
            savedStateHandle.get<EditFeedModel>("FEED")?.let { feed ->
                novelId = feed.novelId
                _selectedNovelTitle.value = feed.novelTitle.orEmpty()
                content.value = feed.feedContent
                isSpoiled.value = feed.isSpoiler
                isPublic.value = feed.isPublic
                // 수정 모드면 진입점이 넘긴 사진 주소와 상관없이 항상 서버에서 기존 사진을 불러온다.
                if (feed.feedId != DEFAULT_FEED_ID) {
                    existingImagesFeedId = feed.feedId
                    expectedExistingImageCount = feed.imageUrls.size
                    loadExistingImages(feed.feedId)
                }
            }

            isActivated.addSource(content) { updateIsActivated() }
        }

        /**
         * 기존 피드의 사진을 모두 불러와 압축합니다. 한 장이라도 실패하면 실패 상태가 되어 저장할 수 없습니다.
         */
        private fun loadExistingImages(feedId: Long) {
            updateExistingImagesState(ExistingImagesState.Loading)
            viewModelScope.launch {
                val state = runCatching {
                    downloadAndCompressExistingImages(feedId)
                }.fold(
                    onSuccess = { images -> ExistingImagesState.Loaded(images) },
                    onFailure = { throwable ->
                        if (throwable is CancellationException) throw throwable
                        Log.e("CreateFeedViewModel", throwable.message.toString())
                        ExistingImagesState.Failed
                    },
                )
                updateExistingImagesState(state)
            }
        }

        /**
         * 피드 상세 정보를 조회해 기존 사진을 순서대로 내려받고 압축합니다. 빠지는 사진이 있으면 예외를 던집니다.
         */
        private suspend fun downloadAndCompressExistingImages(feedId: Long): List<Uri> {
            val imageUrls = feedRepository.fetchFeed(feedId).images
            // 진입점이 사진 주소를 넘기지 않았을 수 있으므로, 남은 장수 계산은 서버의 사진 수를 따른다.
            expectedExistingImageCount = imageUrls.size
            val downloadedImages = imageUrls.map { url ->
                checkNotNull(feedRepository.downloadImage(url).getOrThrow()) { "기존 사진을 내려받지 못했습니다." }
            }
            val compressedImages = feedRepository.compressImages(downloadedImages)
            check(compressedImages.size == downloadedImages.size) {
                "기존 사진 ${downloadedImages.size}장 중 ${compressedImages.size}장만 압축했습니다."
            }
            return compressedImages
        }

        /**
         * 기존 사진 불러오기에 실패했을 때 처음부터 다시 불러옵니다.
         */
        fun retryExistingImages() {
            val feedId = existingImagesFeedId ?: return
            if (existingImagesState.value != ExistingImagesState.Failed) return
            loadExistingImages(feedId)
        }

        private fun updateExistingImagesState(state: ExistingImagesState) {
            _existingImagesState.value = state
            updateAttachedImages()
            updateIsActivated()
        }

        private fun updateAddedImages(images: List<Uri>) {
            addedImages = images
            updateAttachedImages()
        }

        /**
         * 기존 사진(원래 순서) 뒤에 새로 추가한 사진을 붙여 첨부 목록을 만듭니다.
         */
        private fun updateAttachedImages() {
            _attachedImages.value = existingImagesState.value.loadedImages() + addedImages
        }

        private fun existingImageCount(): Int =
            when (val state = existingImagesState.value) {
                ExistingImagesState.None -> 0
                ExistingImagesState.Loading, ExistingImagesState.Failed -> expectedExistingImageCount
                is ExistingImagesState.Loaded -> state.images.size
            }

        private fun ExistingImagesState.loadedImages(): List<Uri> = (this as? ExistingImagesState.Loaded)?.images.orEmpty()

        private fun ExistingImagesState.isSavable(): Boolean =
            this == ExistingImagesState.None || this is ExistingImagesState.Loaded

        /**
         * 내용 입력 여부와 기존 사진 불러오기 상태를 확인하여 작성 완료 버튼의 활성화 상태를 갱신합니다.
         */
        private fun updateIsActivated() {
            isActivated.value = content.value.isNullOrEmpty().not() && existingImagesState.value.isSavable()
        }

        /**
         * 새로운 피드를 서버에 생성 요청합니다. (Repository에서 Optimistic Update 처리됨)
         */
        fun createFeed() {
            if (isUploading.value == true) return
            viewModelScope.launch {
                runCatching {
                    _isUploading.value = true
                    feedRepository.saveFeed(
                        feedContent = content.value.orEmpty(),
                        novelId = novelId,
                        isSpoiler = isSpoiled.value ?: false,
                        isPublic = isPublic.value ?: true,
                        images = attachedImages.value,
                    )
                }.onSuccess {
                    _isUploading.value = false
                    _updateFeedSuccessEvent.emit(Unit)
                }.onFailure {
                    _isUploading.value = false
                }
            }
        }

        /**
         * 기존에 작성된 피드 내용을 수정 요청합니다. (Repository에서 로컬 캐시 즉시 갱신 처리됨)
         * 기존 사진을 불러오는 중이거나 불러오지 못했으면 사진이 빠진 채 저장되지 않도록 요청하지 않습니다.
         */
        fun editFeed(feedId: Long) {
            if (isUploading.value == true) return
            if (!existingImagesState.value.isSavable()) return
            viewModelScope.launch {
                runCatching {
                    _isUploading.value = true
                    feedRepository.saveEditedFeed(
                        feedId = feedId,
                        editedFeed = content.value.orEmpty(),
                        novelId = novelId,
                        isSpoiler = isSpoiled.value ?: false,
                        isPublic = isPublic.value ?: true,
                        images = attachedImages.value,
                    )
                }.onSuccess {
                    _isUploading.value = false
                    _updateFeedSuccessEvent.emit(Unit)
                }.onFailure {
                    _isUploading.value = false
                }
            }
        }

        /**
         * 입력된 텍스트를 바탕으로 소설 검색을 수행합니다.
         */
        fun updateSearchedNovels(typingText: String) {
            searchNovelUiState.value?.let { searchNovelUiState ->
                if (searchedText == typingText) return

                viewModelScope.launch {
                    _searchNovelUiState.value = searchNovelUiState.copy(loading = true)
                    runCatching {
                        getSearchedNovelsUseCase(typingText)
                    }.onSuccess { result ->
                        _searchNovelUiState.value = searchNovelUiState.copy(
                            loading = false,
                            isSearched = true,
                            isLoadable = result.isLoadable,
                            novelCount = result.resultCount,
                            novels = result.novels.map { novel ->
                                if (novel.id == novelId) {
                                    novel
                                        .toUi()
                                        .let { it.copy(isSelected = !it.isSelected) }
                                } else {
                                    novel.toUi()
                                }
                            },
                        )
                        searchedText = typingText
                    }.onFailure {
                        _searchNovelUiState.value = searchNovelUiState.copy(
                            loading = false,
                            error = true,
                        )
                    }
                }
            }
        }

        /**
         * 다음 페이지의 검색된 소설 목록을 추가로 불러옵니다.
         */
        fun updateSearchedNovels() {
            searchNovelUiState.value?.let { searchNovelUiState ->
                if (!searchNovelUiState.isLoadable) return

                viewModelScope.launch {
                    runCatching {
                        getSearchedNovelsUseCase()
                    }.onSuccess { result ->
                        _searchNovelUiState.value = searchNovelUiState.copy(
                            loading = false,
                            isLoadable = result.isLoadable,
                            novelCount = result.resultCount,
                            novels = result.novels.map { novel ->
                                if (novel.id == novelId) {
                                    novel
                                        .toUi()
                                        .let { it.copy(isSelected = !it.isSelected) }
                                } else {
                                    novel.toUi()
                                }
                            },
                        )
                    }.onFailure {
                        _searchNovelUiState.value = searchNovelUiState.copy(
                            loading = false,
                            error = true,
                        )
                    }
                }
            }
        }

        /**
         * 검색된 목록 중 특정 소설을 선택 상태로 변경합니다.
         */
        fun updateSelectedNovel(novelId: Long) {
            searchNovelUiState.value?.let { searchNovelUiState ->
                val novels = searchNovelUiState.novels.map { novel ->
                    if (novel.id == novelId) {
                        novel.copy(isSelected = !novel.isSelected)
                    } else {
                        novel.copy(isSelected = false)
                    }
                }
                _searchNovelUiState.value = searchNovelUiState.copy(novels = novels)
            }
        }

        /**
         * 선택된 소설 정보를 바탕으로 뷰모델의 상태(제목, ID)를 갱신합니다.
         */
        fun updateSelectedNovel() {
            searchNovelUiState.value?.let { searchNovelUiState ->
                val novel = searchNovelUiState.novels.find { it.isSelected }
                _selectedNovelTitle.value = novel?.title.orEmpty()
                novelId = novel?.id
            }
        }

        /**
         * 소설 선택을 취소하고 상태를 초기화합니다.
         */
        fun updateSelectedNovelClear() {
            searchNovelUiState.value?.let { searchNovelUiState ->
                val novels = searchNovelUiState.novels.map { novel ->
                    novel.copy(isSelected = false)
                }
                _searchNovelUiState.value = searchNovelUiState.copy(novels = novels)
                _selectedNovelTitle.value = ""
            }
        }

        /**
         * 최대 이미지 개수를 초과하지 않는지 검증한 후 이미지 추가 프로세스를 진행합니다.
         */
        fun addImages(newImages: List<Uri>) {
            if (remainingImageCount >= newImages.size) {
                addCompressedImages(newImages)
            } else {
                _exceedingImageCountEvent.tryEmit(Unit)
            }
        }

        /**
         * 선택한 이미지들을 압축하여 첨부 목록에 반영하며, 실패 시 재시도합니다.
         */
        private fun addCompressedImages(
            newImages: List<Uri>,
            retryCount: Int = 0,
        ) {
            if (retryCount > MAX_RETRY_COUNT) return

            viewModelScope.launch {
                runCatching {
                    feedRepository.compressImages(newImages)
                }.onSuccess { compressedImages ->
                    updateAddedImages(addedImages + compressedImages)
                }.onFailure {
                    addCompressedImages(newImages, retryCount + 1)
                }
            }
        }

        /**
         * 첨부된 목록에서 특정 위치의 이미지를 제거합니다. 사용자가 지운 기존 사진은 저장할 때 빠집니다.
         */
        fun removeImage(index: Int) {
            val existingImages = existingImagesState.value.loadedImages()
            when (index) {
                in existingImages.indices -> updateExistingImagesState(
                    ExistingImagesState.Loaded(existingImages.withoutIndex(index)),
                )

                in attachedImages.value.indices -> updateAddedImages(
                    addedImages.withoutIndex(index - existingImages.size),
                )
            }
        }

        private fun List<Uri>.withoutIndex(index: Int): List<Uri> = filterIndexed { i, _ -> i != index }

        companion object {
            const val MAX_IMAGE_COUNT: Int = 5
            private const val MAX_RETRY_COUNT: Int = 3

            // 새 글 작성을 뜻하는 feedId. CreateFeedActivity의 DEFAULT_FEED_ID와 같은 값이다.
            private const val DEFAULT_FEED_ID: Long = -1L
        }
    }
