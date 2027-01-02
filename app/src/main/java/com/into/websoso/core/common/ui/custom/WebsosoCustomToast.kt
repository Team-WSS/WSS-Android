package com.into.websoso.core.common.ui.custom

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.into.websoso.core.common.util.toIntPxFromDp
import com.into.websoso.databinding.CustomSnackBarBinding

class WebsosoCustomToast(
    context: Context,
) {
    private val toast: Toast = Toast(context)
    private val binding: CustomSnackBarBinding

    init {
        val inflater = LayoutInflater.from(context)
        binding = CustomSnackBarBinding.inflate(inflater)
        // 토스트는 부모 없이 창에 붙어 글자 폭만큼 줄어들므로, 화면 폭을 최소 폭으로 줘서 좌우 여백만 남긴다.
        binding.root.minimumWidth = context.resources.displayMetrics.widthPixels

        // 스낵바처럼 카드 아래 끝을 내비게이션 바 위 8dp에 둔다. 아래 여백은 그림자 자리라서 그만큼 뺀다.
        // 토스트 위치는 화면 맨 아래 기준이라 음수가 될 수 없다(내비게이션 바가 없으면 카드는 그림자 여백만큼 뜬다).
        val bottomOffset = context.navigationBarHeight() + 8.toIntPxFromDp() - binding.root.paddingBottom
        toast.setGravity(Gravity.BOTTOM or Gravity.CENTER, 0, bottomOffset.coerceAtLeast(0))
        toast.duration = Toast.LENGTH_SHORT
        toast.view = binding.root
    }

    fun setText(text: String): WebsosoCustomToast {
        binding.tvCustomSnackBar.text = text
        return this
    }

    fun setIcon(resourceId: Int): WebsosoCustomToast {
        binding.ivCustomSnackBar.setImageResource(resourceId)
        return this
    }

    fun setDuration(duration: Int): WebsosoCustomToast {
        toast.duration = duration
        return this
    }

    /** 화면 맨 아래에서 토스트 아래 끝까지의 거리(px)를 바꿉니다. 부르지 않으면 16dp입니다. */
    fun setBottomOffset(offsetPx: Int): WebsosoCustomToast {
        toast.setGravity(Gravity.BOTTOM or Gravity.CENTER, 0, offsetPx)
        return this
    }

    fun show() {
        toast.show()
    }

    private fun Context.navigationBarHeight(): Int {
        val decorView = findActivity()?.window?.decorView ?: return 0
        return ViewCompat
            .getRootWindowInsets(decorView)
            ?.getInsets(WindowInsetsCompat.Type.navigationBars())
            ?.bottom ?: 0
    }

    private tailrec fun Context.findActivity(): Activity? =
        when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }

    companion object {
        fun make(context: Context): WebsosoCustomToast = WebsosoCustomToast(context)
    }
}
