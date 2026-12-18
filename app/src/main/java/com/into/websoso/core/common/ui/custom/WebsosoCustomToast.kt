package com.into.websoso.core.common.ui.custom

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Toast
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

        // 아래 여백은 그림자 자리라서, 그만큼 빼야 카드 아래 끝이 화면 맨 아래에서 16dp에 온다.
        toast.setGravity(Gravity.BOTTOM or Gravity.CENTER, 0, 16.toIntPxFromDp() - binding.root.paddingBottom)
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

    fun show() {
        toast.show()
    }

    companion object {
        fun make(context: Context): WebsosoCustomToast = WebsosoCustomToast(context)
    }
}
