package com.into.websoso.core.common.ui.custom

import android.R.color.transparent
import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.updateLayoutParams
import com.google.android.material.snackbar.Snackbar
import com.into.websoso.databinding.CustomSnackBarBinding

@SuppressLint("RestrictedApi")
class WebsosoCustomSnackBar(
    view: View,
) {
    private val snackBar: Snackbar = Snackbar.make(view, "", Snackbar.LENGTH_SHORT)
    private val binding: CustomSnackBarBinding

    init {
        val inflater = LayoutInflater.from(view.context)
        binding = CustomSnackBarBinding.inflate(inflater)

        val snackBarLayout = snackBar.view as Snackbar.SnackbarLayout
        snackBarLayout.setBackgroundColor(
            ContextCompat.getColor(
                view.context,
                transparent,
            ),
        )
        // 좌우 여백과 그림자 자리는 custom_snack_bar가 맡으므로 Material 기본 여백을 없앤다.
        // 아래 여백에서 그림자 자리만큼 빼서 카드 위치는 그대로 둔다.
        snackBarLayout.setPadding(0, 0, 0, 0)
        snackBarLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            leftMargin = 0
            rightMargin = 0
            bottomMargin -= binding.root.paddingBottom
        }
        snackBarLayout.addView(binding.root, 0)
    }

    fun setText(text: String): WebsosoCustomSnackBar {
        binding.tvCustomSnackBar.text = text
        return this
    }

    fun setIcon(resourceId: Int): WebsosoCustomSnackBar {
        binding.ivCustomSnackBar.setImageResource(resourceId)
        return this
    }

    fun show() {
        snackBar.show()
    }

    companion object {
        fun make(view: View): WebsosoCustomSnackBar = WebsosoCustomSnackBar(view)
    }
}
