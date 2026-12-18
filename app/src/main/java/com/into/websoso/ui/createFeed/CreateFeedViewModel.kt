package com.into.websoso.ui.createFeed

import android.net.Uri
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.into.websoso.data.feed.model.FeedDetailEntity
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.data.feed.repository.model.UnlinkableCollectionException
import com.into.websoso.domain.usecase.GetSearchedNovelsUseCase
import com.into.websoso.ui.createFeed.model.ExistingImagesState
import com.into.websoso.ui.createFeed.model.LinkedCollectionModel
import com.into.websoso.ui.createFeed.model.SearchNovelUiState
import com.into.websoso.ui.feedDetail.model.EditFeedModel
import com.into.websoso.ui.mapper.toUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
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

        private val _linkedCollection = MutableStateFlow<LinkedCollectionModel?>(null)
        val linkedCollection: StateFlow<LinkedCollectionModel?> get() = _linkedCollection

        // 사용자가 컬렉션 연결을 바꿨으면, 늦게 도착한 기존 연결 정보로 덮어쓰지 않는다.
        private var isCollectionChangedByUser = false

        private val _attachedImages = MutableStateFlow<List<Uri>>(emptyList())
        val attachedImages: StateFlow<List<Uri>> get() = _attachedImages

        private val _exceedingImageCountEvent: MutableSharedFlow<Unit> = MutableSharedFlow()
        val exceedingImageCountEvent: SharedFlow<Unit> get() = _exceedingImageCountEvent.asSharedFlow()

        private val _updateFeedSuccessEvent: MutableSharedFlow<Unit> = MutableSharedFlow()
        val updateFeedSuccessEvent: SharedFlow<Unit> get() = _updateFeedSuccessEvent.asSharedFlow()

        // 저장 실패 안내는 화면이 받을 때까지 담아 둡니다. 앱이 백그라운드인 동안 실패해도 돌아오면 안내합니다.
        private val _unlinkableCollectionEvent = Channel<Unit>(Channel.BUFFERED)
        val unlinkableCollectionEvent: Flow<Unit> = _unlinkableCollectionEvent.receiveAsFlow()

        private val _saveFailedEvent = Channel<Unit>(Channel.BUFFERED)
        val saveFailedEvent: Flow<Unit> = _saveFailedEvent.receiveAsFlow()

        private val _isUploading: MutableLiveData<Boolean> = MutableLiveData(false)
        val isUploading: LiveData<Boolean> get() = _isUploading

        val isActivated: MediatorLiveData<Boolean> = MediatorLiveData(false)
        val isSpoiled: MutableLiveData<Boolean> = MutableLiveData(false)
        val isPublic: MutableLiveData<Boolean> = MutableLiveData(true)
        val content: MutableLiveData<String> = MutableLiveData("")

        private var novelId: Long? = null
        private var searchedText = ""
        private var existingImagesFeedId: Long? = null

        /**
         * 더 첨부할 수 있는 사진 수입니다. 기존 사진을 다 불러오기 전에는 기존 사진 수를 몰라 0입니다.
         */
        val remainingImageCount: Int
            get() = if (existingImagesState.value.isReady) MAX_IMAGE_COUNT - attachedImages.value.size else 0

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
         * 피드 상세 정보를 조회해 기존 연결 컬렉션을 채우고, 기존 사진을 순서대로 내려받고 압축합니다.
         * 빠지는 사진이 있으면 예외를 던집니다.
         */
        private suspend fun downloadAndCompressExistingImages(feedId: Long): List<Uri> {
            val feed = feedRepository.fetchFeed(feedId)
            updateExistingCollection(feed.collection)
            val imageUrls = feed.images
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
         * 수정 모드에서 기존 연결 컬렉션을 채웁니다.
         * 사용할 수 없는 컬렉션은 서버가 ID를 주지 않아 비워 두므로, 이대로 저장하면 연결이 해제됩니다.
         */
        private fun updateExistingCollection(collection: FeedDetailEntity.CollectionEntity?) {
            if (isCollectionChangedByUser) return
            _linkedCollection.value = (collection as? FeedDetailEntity.CollectionEntity.Available)?.let {
                LinkedCollectionModel(id = it.id, name = it.name)
            }
        }

        /**
         * 컬렉션 불러오기 바텀시트에서 고른 컬렉션을 연결합니다. 저장할 때 이 컬렉션 ID를 보냅니다.
         */
        fun updateLinkedCollection(collection: LinkedCollectionModel) {
            isCollectionChangedByUser = true
            _linkedCollection.value = collection
        }

        /**
         * 컬렉션 연결을 풉니다. 수정 화면에서는 저장할 때 서버가 연결을 해제합니다.
         */
        fun clearLinkedCollection() {
            isCollectionChangedByUser = true
            _linkedCollection.value = null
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

        private fun ExistingImagesState.loadedImages(): List<Uri> = (this as? ExistingImagesState.Loaded)?.images.orEmpty()

        /**
         * 내용 입력 여부와 기존 사진 불러오기 상태를 확인하여 작성 완료 버튼의 활성화 상태를 갱신합니다.
         */
        private fun updateIsActivated() {
            isActivated.value = content.value.isNullOrEmpty().not() && existingImagesState.value.isReady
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
                        collectionId = linkedCollection.value?.id,
                        isSpoiler = isSpoiled.value ?: false,
                        isPublic = isPublic.value ?: true,
                        images = attachedImages.value,
                    )
                }.onSuccess {
                    _isUploading.value = false
                    _updateFeedSuccessEvent.emit(Unit)
                }.onFailure { throwable ->
                    _isUploading.value = false
                    handleSaveFailure(throwable)
                }
            }
        }

        /**
         * 기존에 작성된 피드 내용을 수정 요청합니다. 서버 저장이 성공해야 성공 이벤트를 보냅니다.
         * 기존 사진을 불러오는 중이거나 불러오지 못했으면 사진이 빠진 채 저장되지 않도록 요청하지 않습니다.
         */
        fun editFeed(feedId: Long) {
            if (isUploading.value == true) return
            if (!existingImagesState.value.isReady) return
            viewModelScope.launch {
                runCatching {
                    _isUploading.value = true
                    feedRepository.saveEditedFeed(
                        feedId = feedId,
                        editedFeed = content.value.orEmpty(),
                        novelId = novelId,
                        collectionId = linkedCollection.value?.id,
                        isSpoiler = isSpoiled.value ?: false,
                        isPublic = isPublic.value ?: true,
                        images = attachedImages.value,
                    )
                }.onSuccess {
                    _isUploading.value = false
                    _updateFeedSuccessEvent.emit(Unit)
                }.onFailure { throwable ->
                    _isUploading.value = false
                    handleSaveFailure(throwable)
                }
            }
        }

        /**
         * 저장 실패를 화면에 알립니다.
         * 연결한 컬렉션을 서버가 쓸 수 없다고 거절하면(비공개·차단·없음) 연결을 풀고 연결 불가를 안내합니다.
         * 피드는 저장되지 않았으므로 사용자가 다시 저장하면 컬렉션 없이 저장됩니다.
         * 그 밖의 이유(네트워크·서버 오류 등)로 실패하면 다시 시도하라고 안내합니다.
         * 화면이 닫혀 기다리기가 취소된 경우에는 알리지 않습니다.
         */
        private suspend fun handleSaveFailure(throwable: Throwable) {
            if (throwable is CancellationException) return
            if (throwable !is UnlinkableCollectionException) {
                _saveFailedEvent.send(Unit)
                return
            }
            clearLinkedCollection()
            _unlinkableCollectionEvent.send(Unit)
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
         * 기존 사진을 다 불러오기 전에는 남은 장수를 알 수 없어 추가하지 않습니다.
         */
        fun addImages(newImages: List<Uri>) {
            if (!existingImagesState.value.isReady) return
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
