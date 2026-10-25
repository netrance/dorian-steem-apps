package lee.dorian.steem_ui.ui.post.content

import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import lee.dorian.dorian_android_ktx.android.webkit.loadMarkdown
import lee.dorian.steem_domain.model.ContentHistory
import lee.dorian.steem_ui.R
import lee.dorian.steem_ui.model.State
import lee.dorian.steem_ui.ui.compose.ErrorOrFailure
import lee.dorian.steem_ui.ui.compose.Loading
import lee.dorian.steem_ui.ui.preview.contentHistoryListForTest

// The edit history of the post, latest first. It has two steps: the list of the times the post
// was edited, and the post as it read at the time the reader picks. Selecting is kept inside
// this sheet rather than in the ViewModel, because it is where the reader is looking and
// nothing outside the sheet depends on it.
@Composable
fun ContentHistoryBottomSheet(
    state: State<List<ContentHistory>>,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf<ContentHistory?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        ContentHistoryTopBar(
            title = selected?.time ?: TITLE_LIST,
            // Backing out of a revision returns to the list instead of closing the sheet, so
            // the reader can walk through the revisions without reopening it every time.
            onBack = when (selected) {
                null -> null
                else -> { -> selected = null }
            },
            onDismiss = onDismiss
        )
        HorizontalDivider(thickness = 1.dp)

        when (state) {
            is State.Empty, is State.Loading -> Loading()
            is State.Failure, is State.Error -> ErrorOrFailure()
            is State.Success -> when (val revision = selected) {
                null -> ContentHistoryList(state.data) { selected = it }
                else -> ContentHistoryContent(revision)
            }
        }
    }
}

@Composable
fun ContentHistoryTopBar(
    title: String,
    onBack: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        if (onBack != null) {
            Text(
                text = "←",
                color = Color.Black,
                fontSize = 24.sp,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clickable { onBack() }
            )
        }
        Text(
            text = title,
            color = Color.Black,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Image(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = "Button to close this bottomsheet",
            modifier = Modifier.clickable { onDismiss() }
        )
    }
}

// A post that was never edited has one revision, so an empty list here means the history could
// not be read rather than that the post was never edited.
@Composable
fun ContentHistoryList(
    contentHistoryList: List<ContentHistory>,
    onRevisionClick: (ContentHistory) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = LIST_MAX_HEIGHT.dp)) {
        items(contentHistoryList) { contentHistory ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRevisionClick(contentHistory) }
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Text(
                    text = contentHistory.time,
                    color = Color.Black,
                    fontSize = 18.sp
                )
                Text(
                    text = contentHistory.title,
                    color = Color.DarkGray,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp)
        }
    }
}

// The body is markdown, so it is rendered the same way the live post is.
@Composable
fun ContentHistoryContent(contentHistory: ContentHistory) {
    Column(modifier = Modifier.fillMaxWidth().heightIn(max = CONTENT_MAX_HEIGHT.dp)) {
        Text(
            text = contentHistory.title,
            color = Color.Black,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    clipToOutline = true
                    loadMarkdown(contentHistory.body)
                }
            },
            // A WebView is not recreated when the revision changes, so it is told to reload.
            update = { webView -> webView.loadMarkdown(contentHistory.body) }
        )
    }
}

private const val TITLE_LIST = "Edit History"
private const val LIST_MAX_HEIGHT = 420
private const val CONTENT_MAX_HEIGHT = 520

@Composable
@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
fun ContentHistoryBottomSheetPreview() {
    ContentHistoryBottomSheet(State.Success(contentHistoryListForTest)) {}
}

@Composable
@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
fun ContentHistoryListPreview() {
    ContentHistoryList(contentHistoryListForTest) {}
}
