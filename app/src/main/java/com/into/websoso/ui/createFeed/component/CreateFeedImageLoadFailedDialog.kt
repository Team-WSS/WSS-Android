package com.into.websoso.ui.createFeed.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.into.websoso.core.common.util.clickableWithoutRipple
import com.into.websoso.core.designsystem.theme.Black
import com.into.websoso.core.designsystem.theme.Gray300
import com.into.websoso.core.designsystem.theme.Gray50
import com.into.websoso.core.designsystem.theme.Primary100
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.designsystem.theme.White
import com.into.websoso.core.resource.R.drawable.ic_novel_detail_warning
import com.into.websoso.core.resource.R.string.create_feed_image_load_failed_exit
import com.into.websoso.core.resource.R.string.create_feed_image_load_failed_retry
import com.into.websoso.core.resource.R.string.create_feed_image_load_failed_title

/**
 * 피드 수정 화면에서 기존 사진을 불러오지 못했을 때 보여 주는 다이얼로그입니다.
 * 모양은 같은 화면의 글 작성 취소 다이얼로그(dialog_editing_cancel_feed.xml)를 따릅니다.
 * 바깥을 눌러도 닫히지 않고, 뒤로 가기는 나가기와 같게 동작합니다.
 */
@Composable
fun CreateFeedImageLoadFailedDialog(
    onExitClick: () -> Unit,
    onRetryClick: () -> Unit,
) {
    Dialog(
        onDismissRequest = onExitClick,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .background(color = White, shape = RoundedCornerShape(14.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(ic_novel_detail_warning),
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = 102.dp)
                    .size(46.dp),
            )
            Text(
                text = stringResource(create_feed_image_load_failed_title),
                style = WebsosoTheme.typography.title2,
                color = Black,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CreateFeedImageLoadFailedDialogButton(
                    text = stringResource(create_feed_image_load_failed_exit),
                    textColor = Gray300,
                    backgroundColor = Gray50,
                    horizontalPadding = 36.dp,
                    onClick = onExitClick,
                )
                CreateFeedImageLoadFailedDialogButton(
                    text = stringResource(create_feed_image_load_failed_retry),
                    textColor = White,
                    backgroundColor = Primary100,
                    horizontalPadding = 34.dp,
                    onClick = onRetryClick,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CreateFeedImageLoadFailedDialogButton(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    horizontalPadding: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = WebsosoTheme.typography.label1,
        color = textColor,
        textAlign = TextAlign.Center,
        modifier = modifier
            .background(color = backgroundColor, shape = RoundedCornerShape(8.dp))
            .clickableWithoutRipple(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
    )
}

@Preview
@Composable
private fun CreateFeedImageLoadFailedDialogPreview() {
    WebsosoTheme {
        CreateFeedImageLoadFailedDialog(
            onExitClick = {},
            onRetryClick = {},
        )
    }
}
