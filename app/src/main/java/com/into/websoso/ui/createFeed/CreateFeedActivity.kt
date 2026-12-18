package com.into.websoso.ui.createFeed

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.addCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.decode.ImageDecoderDecoder
import coil.load
import com.into.websoso.R.color.gray_200_949399
import com.into.websoso.R.layout.activity_create_feed
import com.into.websoso.R.style.body4
import com.into.websoso.core.common.ui.base.BaseActivity
import com.into.websoso.core.common.ui.custom.WebsosoCustomToast
import com.into.websoso.core.common.util.DynamicLimitPhotoPicker
import com.into.websoso.core.common.util.SingleEventHandler
import com.into.websoso.core.common.util.collectWithLifecycle
import com.into.websoso.core.common.util.getAdaptedParcelableExtra
import com.into.websoso.core.common.util.showWebsosoSnackBar
import com.into.websoso.core.common.util.showWebsosoToast
import com.into.websoso.core.common.util.toIntPxFromDp
import com.into.websoso.core.common.util.tracker.Tracker
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.resource.R.drawable.ic_blocked_user_snack_bar
import com.into.websoso.core.resource.R.drawable.ic_load_load
import com.into.websoso.core.resource.R.drawable.ic_novel_detail_check
import com.into.websoso.core.resource.R.drawable.ic_novel_rating_alert
import com.into.websoso.core.resource.R.string.collection_link_private_unavailable
import com.into.websoso.core.resource.R.string.create_feed_image_limit
import com.into.websoso.core.resource.R.string.create_feed_unlinkable_collection
import com.into.websoso.core.resource.R.string.feed_create_done
import com.into.websoso.core.resource.R.string.novel_rating_save_error
import com.into.websoso.core.resource.R.string.tv_create_feed_characters_count
import com.into.websoso.core.resource.R.string.wset_create_feed_search_novel
import com.into.websoso.databinding.ActivityCreateFeedBinding
import com.into.websoso.feature.collection.CollectionLinkBottomSheet
import com.into.websoso.feature.collection.model.LinkableCollection
import com.into.websoso.ui.createFeed.CreateFeedViewModel.Companion.MAX_IMAGE_COUNT
import com.into.websoso.ui.createFeed.component.CreateFeedCollectionSection
import com.into.websoso.ui.createFeed.component.CreateFeedImageContainer
import com.into.websoso.ui.createFeed.component.CreateFeedImageLoadFailedDialog
import com.into.websoso.ui.createFeed.model.ExistingImagesState
import com.into.websoso.ui.createFeed.model.LinkedCollectionModel
import com.into.websoso.ui.feedDetail.model.EditFeedModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class CreateFeedActivity : BaseActivity<ActivityCreateFeedBinding>(activity_create_feed) {
    @Inject
    lateinit var tracker: Tracker

    private val createFeedViewModel: CreateFeedViewModel by viewModels()
    private val singleEventHandler: SingleEventHandler by lazy { SingleEventHandler.from() }
    private val imagePickerLauncher: ActivityResultLauncher<DynamicLimitPhotoPicker.Input> =
        createFeedImagePickerLauncher()

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            val focusView = currentFocus
            if (focusView is android.widget.EditText) {
                val outRect = Rect()
                focusView.getGlobalVisibleRect(outRect)

                // 터치한 좌표가 EditText 영역 밖일 경우에만 키보드 숨김 및 포커스 해제
                if (!outRect.contains(ev.rawX.toInt(), ev.rawY.toInt())) {
                    focusView.clearFocus()
                    val imm: InputMethodManager =
                        getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.hideSoftInputFromWindow(focusView.windowToken, 0)
                }
            }
        }

        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setupView()
        setupCustomScroll()
        onCreateFeedClick()
        bindViewModel()
        setupObservers()
        setupEventCollectors()
        setupCreateFeedImageContainer()
        setupCreateFeedCollectionSection()
        setupLoadingAnimation()
        tracker.trackEvent("write")
    }

    private fun setupView() {
        binding.wsetCreateFeedSearchNovel.apply {
            setWebsosoFocusableInTouchMode(false)
            setWebsosoSearchHint(getString(wset_create_feed_search_novel))
            setWebsosoSearchHintTextColor(gray_200_949399)
            setWebsosoSearchTextAppearance(body4)
            setWebsosoOnClickListener {
                singleEventHandler.throttleFirst { showSearchNovelDialog() }
            }
        }
    }

    private fun showSearchNovelDialog() {
        CreateFeedSearchNovelBottomSheetDialog.apply {
            newInstance().show(supportFragmentManager, CREATE_FEED_SEARCH_NOVEL_TAG)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupCustomScroll() {
        binding.etCreateFeedContent.setOnTouchListener { view, event ->
            when (event.action and MotionEvent.ACTION_MASK) {
                MotionEvent.ACTION_DOWN -> {
                    // 터치 시작 시 부모 개입 차단
                    view.parent.requestDisallowInterceptTouchEvent(true)
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.parent.requestDisallowInterceptTouchEvent(false)
                }
            }

            false
        }
    }

    private fun onCreateFeedClick() {
        onBackPressedDispatcher.addCallback(this) {
            singleEventHandler.throttleFirst {
                // 완료를 누른 뒤 업로드 중에는 저장 요청이 이미 나갔으므로, 그만하기 창 없이 뒤로 가기를 막는다.
                if (createFeedViewModel.isUploading.value == true) return@throttleFirst
                val isBlankContent = createFeedViewModel.content.value.isNullOrBlank()
                val isSelectedNovel = createFeedViewModel.selectedNovelTitle.value.isNullOrBlank()
                val hasLinkedCollection = createFeedViewModel.linkedCollection.value != null

                if (!isBlankContent || !isSelectedNovel || hasLinkedCollection) {
                    CreatingFeedDialogFragment
                        .newInstance(event = ::finish)
                        .show(supportFragmentManager, CreatingFeedDialogFragment.TAG)
                    return@throttleFirst
                }
                if (!isFinishing) finish()
            }
        }

        binding.ivCreateFeedRemoveButton.setOnClickListener {
            binding.clCreateFeedNovelInfo.visibility = View.INVISIBLE
            createFeedViewModel.updateSelectedNovelClear()
        }

        binding.tvCreateFeedDoneButton.setOnClickListener {
            singleEventHandler.throttleFirst {
                val editFeedModel = intent.getAdaptedParcelableExtra<EditFeedModel>(FEED)

                when {
                    editFeedModel == null -> createFeedViewModel.createFeed()

                    editFeedModel.feedId == DEFAULT_FEED_ID -> createFeedViewModel.createFeed()

                    else -> createFeedViewModel.editFeed(
                        feedId = editFeedModel.feedId,
                    )
                }

                tracker.trackEvent("write_feed")
            }
        }

        binding.ivCreateFeedBackButton.setOnClickListener {
            singleEventHandler.throttleFirst {
                // 완료를 누른 뒤 업로드 중에는 저장 요청이 이미 나갔으므로, 그만하기 창 없이 뒤로 가기를 막는다.
                if (createFeedViewModel.isUploading.value == true) return@throttleFirst
                val isBlankContent = createFeedViewModel.content.value.isNullOrBlank()
                val isSelectedNovel = createFeedViewModel.selectedNovelTitle.value.isNullOrBlank()
                val hasLinkedCollection = createFeedViewModel.linkedCollection.value != null

                if (!isBlankContent || !isSelectedNovel || hasLinkedCollection) {
                    CreatingFeedDialogFragment
                        .newInstance(event = ::finish)
                        .show(supportFragmentManager, CreatingFeedDialogFragment.TAG)
                    return@throttleFirst
                }
                if (!isFinishing) finish()
            }
        }

        binding.ivCreateFeedImage.setOnClickListener {
            singleEventHandler.throttleFirst {
                launchImagePicker()
            }
        }
    }

    private fun launchImagePicker() {
        val remainingCount = createFeedViewModel.remainingImageCount
        if (remainingCount > 0) {
            imagePickerLauncher.launch(
                DynamicLimitPhotoPicker.Input(
                    maxSelectable = remainingCount,
                ),
            )
        } else {
            showWebsosoSnackBar(
                binding.root,
                getString(create_feed_image_limit, MAX_IMAGE_COUNT),
                ic_blocked_user_snack_bar,
            )
        }
    }

    private fun bindViewModel() {
        binding.lifecycleOwner = this
        binding.viewModel = createFeedViewModel
    }

    private fun setupObservers() {
        createFeedViewModel.isActivated.observe(this) { isSelected ->
            binding.tvCreateFeedDoneButton.isSelected = isSelected
            binding.tvCreateFeedDoneButton.isEnabled = isSelected
        }
        createFeedViewModel.selectedNovelTitle.observe(this) { novelTitle ->
            if (novelTitle.isNullOrBlank().not()) {
                binding.clCreateFeedNovelInfo.visibility = View.VISIBLE
                binding.tvCreateFeedNovelName.text = novelTitle
            }
        }
        createFeedViewModel.content.observe(this) {
            binding.tvCreateFeedCharactersCount.text =
                getString(tv_create_feed_characters_count, it.length)
        }
        // 기존 사진을 다 불러오기 전에는 남은 장수를 알 수 없어 사진 추가 버튼을 끈다.
        createFeedViewModel.existingImagesState.collectWithLifecycle(this) { state ->
            binding.ivCreateFeedImage.isEnabled = state.isReady
        }
    }

    private fun setupEventCollectors() {
        createFeedViewModel.exceedingImageCountEvent.collectWithLifecycle(this) {
            showWebsosoSnackBar(
                binding.root,
                getString(create_feed_image_limit, MAX_IMAGE_COUNT),
                ic_blocked_user_snack_bar,
            )
        }
        createFeedViewModel.unlinkableCollectionEvent.collectWithLifecycle(this) {
            showWebsosoToast(
                context = this,
                message = getString(create_feed_unlinkable_collection),
                icon = ic_blocked_user_snack_bar,
            )
        }
        createFeedViewModel.saveFailedEvent.collectWithLifecycle(this) {
            showWebsosoSnackBar(
                view = binding.root,
                message = getString(novel_rating_save_error),
                icon = ic_novel_rating_alert,
            )
        }
        createFeedViewModel.updateFeedSuccessEvent.collectWithLifecycle(this) {
            showWebsosoSnackBar(
                view = binding.root,
                message = getString(feed_create_done),
                icon = ic_novel_detail_check,
            )
            finish()
        }
    }

    private fun setupCreateFeedImageContainer() {
        binding.cvCreateFeedImage.setContent {
            WebsosoTheme {
                CreateFeedImageContainer(createFeedViewModel) { index ->
                    singleEventHandler.throttleFirst {
                        createFeedViewModel.removeImage(index)
                    }
                }

                val existingImagesState by createFeedViewModel.existingImagesState.collectAsStateWithLifecycle()
                if (existingImagesState == ExistingImagesState.Failed) {
                    CreateFeedImageLoadFailedDialog(
                        onExitClick = ::finish,
                        onRetryClick = createFeedViewModel::retryExistingImages,
                    )
                }
            }
        }
    }

    private fun setupCreateFeedCollectionSection() {
        binding.cvCreateFeedCollection.setContent {
            WebsosoTheme {
                var isCollectionSheetVisible by rememberSaveable { mutableStateOf(false) }
                val linkedCollection by createFeedViewModel.linkedCollection.collectAsStateWithLifecycle()

                CreateFeedCollectionSection(
                    linkedCollection = linkedCollection,
                    onLoadClick = { isCollectionSheetVisible = true },
                    onRemoveClick = createFeedViewModel::clearLinkedCollection,
                )

                if (isCollectionSheetVisible) {
                    CollectionLinkBottomSheet(
                        selectedCollection = linkedCollection?.let { LinkableCollection(id = it.id, name = it.name) },
                        onConnect = { collection ->
                            createFeedViewModel.updateLinkedCollection(
                                LinkedCollectionModel(id = collection.id, name = collection.name),
                            )
                            isCollectionSheetVisible = false
                        },
                        onDismiss = { isCollectionSheetVisible = false },
                        onPrivateCollectionClick = ::showPrivateCollectionToast,
                    )
                }
            }
        }
    }

    /**
     * Figma 위치대로 「해당 컬렉션 연결」 버튼 영역(73dp) 위로 33dp 떨어지게 띄웁니다.
     * 토스트 위치는 화면 맨 아래 기준이라, 버튼 영역 아래에 있는 내비게이션 바 높이를 더합니다.
     */
    private fun showPrivateCollectionToast() {
        val navigationBarHeight = ViewCompat
            .getRootWindowInsets(window.decorView)
            ?.getInsets(WindowInsetsCompat.Type.navigationBars())
            ?.bottom ?: 0

        WebsosoCustomToast
            .make(this)
            .setText(getString(collection_link_private_unavailable))
            .setIcon(ic_blocked_user_snack_bar)
            .setBottomOffset(navigationBarHeight + PRIVATE_COLLECTION_TOAST_OFFSET_DP.toIntPxFromDp())
            .show()
    }

    private fun setupLoadingAnimation() {
        val gifImageLoader = ImageLoader
            .Builder(this)
            .components {
                add(ImageDecoderDecoder.Factory())
            }.build()
        binding.ivCreateFeedLoad.load(ic_load_load, gifImageLoader)
    }

    private fun createFeedImagePickerLauncher() =
        registerForActivityResult(DynamicLimitPhotoPicker()) { uris ->
            if (uris.isNullOrEmpty()) return@registerForActivityResult
            createFeedViewModel.addImages(uris)
        }

    companion object {
        private const val FEED = "FEED"
        private const val DEFAULT_FEED_ID = -1L
        private const val PRIVATE_COLLECTION_TOAST_OFFSET_DP = 106

        fun getIntent(context: Context): Intent = Intent(context, CreateFeedActivity::class.java)

        fun getIntent(
            context: Context,
            editFeedModel: EditFeedModel,
        ): Intent =
            Intent(context, CreateFeedActivity::class.java).apply {
                putExtra(FEED, editFeedModel)
            }
    }
}
