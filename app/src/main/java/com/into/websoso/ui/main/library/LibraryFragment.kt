package com.into.websoso.ui.main.library

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.into.websoso.R
import com.into.websoso.core.common.navigator.NavigatorProvider
import com.into.websoso.core.common.ui.model.ResultFrom.NovelDetailBack
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.feature.library.LibraryScreen
import com.into.websoso.feature.library.LibraryViewModel
import com.into.websoso.ui.novelDetail.NovelDetailActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LibraryFragment : Fragment() {
    @Inject
    lateinit var websosoNavigator: NavigatorProvider
    private val libraryViewModel: LibraryViewModel by viewModels()
    private var refreshOnNextResume = true
    private val novelDetailLauncher = registerForActivityResult(StartActivityForResult()) { result ->
        // 상세는 조회만 해도 RESULT_OK를 반환한다. 변경 여부를 확인할 수 없으면 다시 조회한다.
        val needsRefresh = result.resultCode != NovelDetailBack.RESULT_OK ||
            result.data?.getBooleanExtra(NovelDetailActivity.EXTRA_LIBRARY_CHANGED, true) != false
        if (isResumed) {
            if (needsRefresh) libraryViewModel.refresh()
            refreshOnNextResume = true
        } else {
            refreshOnNextResume = needsRefresh
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_library, container, false)
        val composeView = view.findViewById<ComposeView>(R.id.cv_library)

        composeView.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                WebsosoTheme {
                    LibraryScreen(
                        libraryViewModel = libraryViewModel,
                        navigateToNormalExploreActivity = {
                            websosoNavigator.navigateToNormalExploreActivity(::startActivity)
                        },
                        navigateToNovelDetailActivity = { novelId ->
                            refreshOnNextResume = false
                            websosoNavigator.navigateToNovelDetailActivity(novelId) { intent ->
                                intent.putExtra(NovelDetailActivity.EXTRA_REPORT_LIBRARY_CHANGE, true)
                                novelDetailLauncher.launch(intent)
                            }
                        },
                        navigateToNotificationSettingActivity = {
                            websosoNavigator.navigateToNotificationSettingActivity(::startActivity)
                        },
                    )
                }
            }
        }
        return view
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        parentFragmentManager.setFragmentResultListener("scrollToTop", viewLifecycleOwner) { _, _ ->
            libraryViewModel.resetScrollPosition()
        }
    }

    override fun onResume() {
        super.onResume()

        if (refreshOnNextResume) libraryViewModel.refresh()
        refreshOnNextResume = true
    }

    companion object {
        const val TAG = "LibraryFragment"
    }
}
