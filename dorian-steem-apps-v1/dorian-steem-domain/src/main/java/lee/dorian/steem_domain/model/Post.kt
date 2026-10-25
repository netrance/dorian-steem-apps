package lee.dorian.steem_domain.model

data class Post(
    val title: String,
    val thumbnailURL: String,
    val tags: List<String>,
    val imageURLs: List<String>,
    val app: String,
    val communityTag: String,
    val communityTitle: String,
    val content: String,
    val time: String,
    val depth: Int,
    val rewards: Float,
    val authorRewards: Float,
    val curationRewards: Float,
    val isPaidout: Boolean,
    val paidoutTime: String,
    val upvoteCount: Int,
    val downvoteCount: Int,
    val activeVotes: List<ActiveVote>,
    val promoted: Float,
    val account: String,
    val reputation: Int,
    val permlink: String,
    // Whether the post has ever been edited. The API reports the time of the last edit as the
    // creation time for a post that was never edited, so the two being equal is what says it
    // was not. This is the cheap way to tell: it comes with the post, while the edit history
    // itself is a separate call that most posts would make for nothing.
    val isEdited: Boolean = false
)
