package lee.dorian.steem_domain.usecase

import kotlinx.coroutines.test.runTest
import lee.dorian.steem_data.repository.SteemRepositoryImpl
import lee.dorian.steem_domain.model.ApiResult
import lee.dorian.steem_test.CommonPartOfViewModelTest
import lee.dorian.steem_test.TestData
import org.junit.Assert
import org.junit.Test

class ReadPostAndRepliesUseCaseTest : CommonPartOfViewModelTest() {

    val author = "dorian-lee"
    val authorInvalid = "dorian-invalid"
    val permlink = "1000"
    val readPostAndRepliesUseCase = ReadPostAndRepliesUseCase(
        SteemRepositoryImpl(dispatcher),
        dispatcher
    )

    // Test case 1: Read a post of @dorian-lee account.
    @Test
    fun invoke_case1() = runTest {
        val apiResult = readPostAndRepliesUseCase(author, permlink)
        Assert.assertTrue(apiResult is ApiResult.Success)
        with(apiResult as ApiResult.Success) {
            Assert.assertTrue(data.isNotEmpty())
            Assert.assertTrue(data[0].account == author)
            Assert.assertTrue(data[0].permlink == permlink)
        }
    }

    // Test case 2: Read a post of an invalid account.
    @Test
    fun invoke_case2() = runTest {
        val apiResult = readPostAndRepliesUseCase(authorInvalid, permlink)
        Assert.assertTrue(apiResult is ApiResult.Success)
        with(apiResult as ApiResult.Success) {
            Assert.assertTrue(data.isEmpty())
        }
    }

    // Test case 3: isEdited says whether the post has ever been edited. The post screen uses it
    // to decide whether to offer the edit history at all, so that an unedited post costs no
    // extra call. It is read from the post itself, not from content_history_api, and these two
    // posts are the same ones that back the content history tests.
    @Test
    fun invoke_case3() = runTest {
        val (editedAuthor, editedPermlink) = TestData.multipleRevisionsContentLink
        val editedResult = readPostAndRepliesUseCase(editedAuthor, editedPermlink)
        Assert.assertTrue(editedResult is ApiResult.Success)
        with(editedResult as ApiResult.Success) {
            Assert.assertTrue(data.isNotEmpty())
            Assert.assertTrue(data[0].isEdited)
        }

        val (author, permlink) = TestData.singleRevisionContentLink
        val neverEditedResult = readPostAndRepliesUseCase(author, permlink)
        Assert.assertTrue(neverEditedResult is ApiResult.Success)
        with(neverEditedResult as ApiResult.Success) {
            Assert.assertTrue(data.isNotEmpty())
            Assert.assertFalse(data[0].isEdited)
        }
    }

}