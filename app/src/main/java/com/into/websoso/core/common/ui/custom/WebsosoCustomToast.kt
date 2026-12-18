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

        toast.setGravity(Gravity.BOTTOM or Gravity.CENTER, 0, 16.toIntPxFromDp())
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

    companion object {
        fun make(context: Context): WebsosoCustomToast = WebsosoCustomToast(context)
    }
}
