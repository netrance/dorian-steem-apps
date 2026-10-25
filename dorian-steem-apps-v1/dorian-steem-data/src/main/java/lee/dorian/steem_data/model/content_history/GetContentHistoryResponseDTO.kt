package lee.dorian.steem_data.model.content_history

import com.google.gson.Gson
import lee.dorian.steem_domain.model.ContentHistory
import org.bitbucket.cowwoc.diffmatchpatch.DiffMatchPatch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedList
import java.util.Locale

data class GetContentHistoryResponseDTO(
    val code: Int?,
    val error: String?,
    val result: ContentHistoryResultDTO?
)

data class ContentHistoryResultDTO(
    val cols: ContentHistoryColsDTO?,
    val rows: List<List<Any>>?
) {
    // The rows are the revisions of one post in ascending time order, the first one being the
    // post as it was published. content_history_api has no ordering parameter, so this order
    // is fixed, and the ascending order is what the carry-forward below depends on.
    fun toContentHistoryList(): List<ContentHistoryDTO> {
        val timeIdx = cols?.time ?: DEFAULT_TIME_INDEX
        val jsonMetadataIdx = cols?.json_metadata ?: DEFAULT_JSON_METADATA_INDEX
        val titleIdx = cols?.title ?: DEFAULT_TITLE_INDEX
        val bodyIdx = cols?.body ?: DEFAULT_BODY_INDEX

        // An empty title or json_metadata means "this revision does not report that field",
        // not "the field was empty". It is filled in from the latest earlier revision that did
        // report one, so that every item is a whole post rather than a list of what changed.
        //
        // What makes this the right reading, rather than a guess: chainsmokerslav/python-04-39
        // has three revisions and only the first reports a title, yet the post still carries
        // that title today. Reading the empty ones as "no title" would show two revisions of a
        // titleless post that never existed. (the response examples at the bottom of this file
        // show the rows)
        //
        // The two fields are carried forward independently, because a revision can report one
        // and not the other.
        var lastTitle = ""
        var lastJsonMetadata = ""

        // The body is rebuilt as the rows are walked, because an edit may report the body as a
        // diff patch against the previous revision instead of as whole text.
        //
        // Which one it is cannot be predicted. It is not a property of the app the edit was
        // made with: across 12 edits, steemit/0.2 sent a patch 4 times and whole text once,
        // and steemitkorea/0.1 sent a patch twice and whole text once. It is not about size
        // either — an edit that changed no part of the body resent all 800 characters of it,
        // while elsewhere a 62-character body was edited with a 71-character patch. So the
        // decision is made on the shape of the string, never on the app.
        //
        // It is also not rare: 10 of those 12 edits were patches. Measuring it against the
        // number of posts or of rows understates it badly, because a post's first revision is
        // never a patch.
        var lastBody = ""

        return rows?.mapNotNull { row ->
            val time = (row.getOrNull(timeIdx) as? Double)?.toLong() ?: return@mapNotNull null
            val title = row.getOrNull(titleIdx) as? String ?: ""
            val jsonMetadata = row.getOrNull(jsonMetadataIdx) as? String ?: ""
            if (title.isNotEmpty()) {
                lastTitle = title
            }
            if (jsonMetadata.isNotEmpty()) {
                lastJsonMetadata = jsonMetadata
            }

            lastBody = (row.getOrNull(bodyIdx) as? String ?: "").toWholeBody(lastBody)

            ContentHistoryDTO(
                time = time,
                title = lastTitle,
                body = lastBody,
                jsonMetadata = lastJsonMetadata
            )
        } ?: listOf()
    }

    fun toContentHistories(): List<ContentHistory> {
        return toContentHistoryList().map { it.toContentHistory() }
    }

    // Turns whatever the row reports as the body into the whole body of that revision, given
    // the whole body of the one before it.
    //
    // A patch is applied the way the blockchain applies it, with the same algorithm. When it
    // cannot be applied the revision reports that it could not be restored, rather than
    // falling back to the previous body: a reader cannot tell a stale body from a real one,
    // and showing the wrong text as if it were right is worse than showing none.
    private fun String.toWholeBody(previousBody: String): String {
        if (!startsWith(PATCH_PREFIX)) {
            return this
        }

        return try {
            val diffMatchPatch = DiffMatchPatch()
            val patches = LinkedList(diffMatchPatch.patchFromText(this))
            val (patched, applied) = diffMatchPatch.patchApply(patches, previousBody)
            when {
                (applied as BooleanArray).all { it } -> patched as String
                else -> UNRESTORABLE_BODY
            }
        } catch (e: Exception) {
            e.printStackTrace()
            UNRESTORABLE_BODY
        }
    }

    companion object {
        const val DEFAULT_TIME_INDEX = 0
        const val DEFAULT_JSON_METADATA_INDEX = 1
        const val DEFAULT_TITLE_INDEX = 2
        const val DEFAULT_BODY_INDEX = 3

        // How a diff-match-patch patch text begins. (e.g. "@@ -33,8 +33,30 @@")
        const val PATCH_PREFIX = "@@"

        // Shown in place of a revision whose patch could not be applied. It is markdown,
        // because it goes where the body goes and is rendered the same way.
        const val UNRESTORABLE_BODY = "> *이 개정판의 본문은 복원할 수 없습니다.*"
    }
}

data class ContentHistoryColsDTO(
    val time: Int?,
    val json_metadata: Int?,
    val title: Int?,
    val body: Int?
)

// One row of ContentHistoryResultDTO.rows, mapped to the order declared in "cols".
data class ContentHistoryDTO(
    val time: Long,             // Unix timestamp in seconds
    val title: String,
    val body: String,           // Markdown
    val jsonMetadata: String    // The raw JSON string of the revision, "" if it never had any
) {
    fun toContentHistory(): ContentHistory {
        val metadata = jsonMetadata.toContentHistoryMetadataDTO()

        return ContentHistory(
            time = time.toLocalTimeString(),
            title = title,
            body = body,
            tags = metadata?.getTags() ?: listOf(),
            app = metadata?.app ?: ""
        )
    }

    // json_metadata arrives as a raw JSON string, not as an object, so it is parsed here
    // rather than by the converter. It is written by the app that published the revision and
    // is not validated by anything, so a parse failure has to be survivable: it only costs
    // the tags and the app name of that one revision.
    private fun String.toContentHistoryMetadataDTO(): ContentHistoryMetadataDTO? {
        return try {
            Gson().fromJson(this, ContentHistoryMetadataDTO::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun Long.toLocalTimeString(): String {
        val sdf = SimpleDateFormat(TIME_FORMAT, Locale.US)
        return sdf.format(Date(this * 1000L))
    }

    companion object {
        const val TIME_FORMAT = "yyyy-MM-dd HH:mm"
    }
}

// The json_metadata of one revision. It is deliberately *not* JSONMetadataDTO, which models
// the metadata the official API returns.
//
// SDS rewrites json_metadata before storing it and adds "image":{} — an empty object, not an
// empty array — to a revision that has no images. JSONMetadataDTO declares image as
// List<String>?, so Gson gives up on the whole object and the tags are lost with it. This is
// the same trap the official API set with links / users. (see JSONMetadataDTO)
//
// Only the two fields the screen needs are declared, so there is nothing left to trip over.
// Gson ignores the rest, and they can be declared here if they are ever needed.
data class ContentHistoryMetadataDTO(
    val tags: Any?,      // String or List<String>, depending on the app
    val app: String?
) {

    fun getTags(): List<String> {
        return when (tags) {
            is String -> listOf(tags)
            is List<*> -> tags.filterIsInstance<String>()
            else -> listOf()
        }
    }

}

// Example of a successful response. The post was published in 2018 and edited once in 2025,
// and the second revision replaced both the title and the body with ".".
// {
//     "code": 0,
//     "result": {
//         "cols": {
//             "time": 0,
//             "json_metadata": 1,
//             "title": 2,
//             "body": 3
//         },
//         "rows": [
//             [
//                 1524481023,
//                 "{\"tags\":[\"kr\"],\"app\":\"steemit/0.1\",\"format\":\"markdown\"}",
//                 "장례 잘마무리 되었다고 합니다",
//                 "잘마무리 되었다고 합니다... \n저도 급하게 전달받아 이곳에 급하게 전달한다는게...."
//             ],
//             [
//                 1759138161,
//                 "{\"format\":\"markdown\",\"app\":\"steemit/0.2\"}",
//                 ".",
//                 "."
//             ]
//         ]
//     }
// }
//
// Example of a response where only the first revision reports a title.
// (chainsmokerslav/python-04-39) The post still carries that title today, which is why an
// empty title is read as "not reported here" rather than as an empty title. Note that the
// third row reports json_metadata while leaving title empty: the two are independent.
// {
//     "code": 0,
//     "result": {
//         "cols": { "time": 0, "json_metadata": 1, "title": 2, "body": 3 },
//         "rows": [
//             [1670284428, "{\"tags\":[...],\"app\":\"steemit/0.2\"}", "[하나하나Python] 04. ...", "..."],
//             [1670399253, "", "", "..."],
//             [1670816691, "{\"tags\":[...],\"app\":\"steemit/0.2\"}", "", "..."]
//         ]
//     }
// }
//
// Example of the json_metadata SDS writes for a revision with no images. (jeehun/6dz5d3)
// The official API returns no "image" key at all for this post; SDS adds it as an empty
// object. It is the reason ContentHistoryMetadataDTO does not declare "image".
// "{\"app\":\"steemitkorea/0.1\",\"category\":\"restaurant\",\"format\":\"markdown\",
//   \"lang\":\"ko\",\"tags\":[\"zzan\",\"dblog\",\"food\",\"life\",\"kr\",\"krsuccess\"],
//   \"image\":{}}"
//
// Example of a failed response. Both a non-existent author and a non-existent permlink are
// reported the same way, so the two cannot be told apart from the response.
// {
//     "code": -1,
//     "error": "Link could not be found: dorian-mobileapp/invalid987655321"
// }
