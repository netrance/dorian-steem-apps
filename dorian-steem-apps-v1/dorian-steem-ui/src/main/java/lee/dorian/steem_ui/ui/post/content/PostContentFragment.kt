package lee.dorian.steem_ui.ui.post.content

import android.webkit.WebView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import lee.dorian.dorian_android_ktx.android.context.findActivity
import lee.dorian.steem_domain.model.ActiveVote
import lee.dorian.steem_domain.model.Post
import lee.dorian.dorian_android_ktx.android.webkit.loadMarkdown
import lee.dorian.steem_ui.model.State
import lee.dorian.steem_ui.ui.compose.ErrorOrFailure
import lee.dorian.steem_ui.ui.compose.Loading
import lee.dorian.steem_ui.ui.preview.postForTest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostScreen(
    viewModel: PostContentViewModel = hiltViewModel(),
    onUpvoteClick: (activeVotes: List<ActiveVote>) -> Unit,
    onDownvoteClick: (activeVotes: List<ActiveVote>) -> Unit,
) {
    val state by viewModel.flowPostState.collectAsStateWithLifecycle()
    val contentHistoryState by viewModel.flowContentHistoryState.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }
    var showContentHistorySheet by remember { mutableStateOf(false) }

    // The history is read when the sheet is opened rather than when the screen is, because
    // most posts are never edited and would pay for a call nobody asked for. Re-opening the
    // sheet does not read it again, since a revision that has already happened cannot change.
    LaunchedEffect(showContentHistorySheet) {
        if (showContentHistorySheet && contentHistoryState is State.Empty) {
            viewModel.readContentHistory()
        }
    }

    if (state is PostContentState.Empty) {
        viewModel.readPostAndReplies()
        return
    }
    if (state is PostContentState.Loading) {
        Loading()
        return
    }
    else if (state !is PostContentState.Success) {
        ErrorOrFailure()
        return
    }

    val post = (state as PostContentState.Success).post
    val replyCount = (state as PostContentState.Success).replies.size
    Box(modifier = Modifier.fillMaxSize()) {
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp).verticalScroll(scrollState)
        ) {
            with(post) {
                PostInfo(
                    title, communityTitle, time, account, reputation.toString(),
                    isEdited = isEdited,
                    onEditHistoryClick = { showContentHistorySheet = true }
                )
                PostContent(post, scrollState)
                PostTagsRow(tags)
            }
            HorizontalDivider(
                thickness = 2.dp,
                modifier = Modifier.padding(PaddingValues(vertical = 15.dp))
            )
            PostRewardsReplyCount(
                post,
                replyCount,
                onUpvoteClick,
                onDownvoteClick,
                onReplyCountClick = { replyCount ->
                    if (replyCount > 0) {
                        showSheet = true
                    }
                }
            )
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false }
        ) {

            val replies = (state as PostContentState.Success).replies
            ReplyBottomSheet(replies) { showSheet = false }
        }
    }

    if (showContentHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showContentHistorySheet = false }
        ) {
            ContentHistoryBottomSheet(contentHistoryState) { showContentHistorySheet = false }
        }
    }
}

@Composable
fun PostInfo(
    title: String,
    communityTitle: String,
    time: String,
    account: String,
    reputation: String,
    isEdited: Boolean = false,
    onEditHistoryClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .background(Color.White)
            .fillMaxWidth()
            .padding(PaddingValues(vertical = 10.dp))
    ) {
        Text(
            text = title,
            color = Color.Black,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(PaddingValues(bottom = 10.dp))
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(PaddingValues(bottom = 10.dp))
        ) {
            Text(
                text = communityTitle,
                color = Color.Black,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = time,
                    color = Color.Black,
                    fontSize = 18.sp
                )
                // Only an edited post has a history worth opening, and whether it was edited
                // comes with the post itself, so this costs no extra call. The history is read
                // when this is tapped.
                if (isEdited) {
                    Text(
                        text = "✎ edited",
                        color = Color.Blue,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable { onEditHistoryClick() }
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(PaddingValues(bottom = 10.dp))
        ) {
            Text(
                text = String.format("%s (%s)", account, reputation),
                color = Color.Black,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).padding(PaddingValues(end = 8.dp))
            )
            AsyncImage(
                model = "https://steemitimages.com/u/${account}/avatar/small",
                contentDescription = "The profile image of this user",
                modifier = Modifier.width(30.dp).height(30.dp)
            )
        }
        HorizontalDivider(thickness = 2.dp)
    }
}

@Composable
@Preview
fun PostInfoPreview() {
    PostInfo("Post example", "community ex", "2024-12-31 12:34:56", "dorian-mobileapp", "60")
}

@Composable
fun PostContent(
    post: Post,
    scrollState: ScrollState
) {
    val activity = LocalContext.current.findActivity() ?: return
    val coroutineScope = rememberCoroutineScope()

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                clipToOutline = true
                webChromeClient = PostContentWebChromeClient(activity, scrollState, coroutineScope)
                loadMarkdown(post.content)
            }
        }
    )
}

@Composable
fun PostTagsRow(tags: List<String>) {
    LazyRow(modifier = Modifier.fillMaxWidth()) {
        items(tags) { tag ->
            PostTag(tag)
            Spacer(Modifier.width(5.dp))
        }
    }
}

@Composable
@Preview(showBackground = true)
fun PostTagsRowPreview() {
    PostTagsRow(listOf("tag1", "tag2", "tag3", "tag4", "tag5"))
}

@Composable
fun PostTag(item: String) {
    Text(
        text = "#${item}",
        color = Color.Black,
        fontSize = 13.sp,
        modifier = Modifier.background(Color(0xFFEEEEEE)).padding(5.dp)
    )
}

@Composable
@Preview(showBackground = true)
fun PostTagPreview() {
    PostTag("steem")
}

@Composable
fun PostRewardsReplyCount(
    post: Post,
    replyCount: Int,
    onUpvoteClick: (activeVotes: List<ActiveVote>) -> Unit,
    onDownvoteClick: (activeVotes: List<ActiveVote>) -> Unit,
    onReplyCountClick: (replyCount: Int) -> Unit
) {
    val textStyle = TextStyle(
        color = Color.Black,
        fontSize = 16.sp
    )

    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = String.format("$%.3f", post.rewards),
            style = textStyle
        )
        Text(
            text = " \uD83D\uDD3A ${post.upvoteCount}",
            style = textStyle,
            modifier = Modifier
                .padding(PaddingValues(end = 6.dp))
                .clickable { onUpvoteClick(post.activeVotes) }
        )
        Text(
            text = "\uD83D\uDD3B ${post.downvoteCount}",
            style = textStyle,
            modifier = Modifier
                .padding(PaddingValues(end = 6.dp))
                .clickable { onDownvoteClick(post.activeVotes) }
        )
        Text(
            text = "\uD83D\uDCAC ${replyCount}",
            style = textStyle,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .clickable { onReplyCountClick(replyCount) }
        )
    }
}

@Composable
@Preview(showBackground = true)
fun PostRewardsReplyCountPreview() {
    PostRewardsReplyCount(postForTest, 0, {}, {}, {})
}