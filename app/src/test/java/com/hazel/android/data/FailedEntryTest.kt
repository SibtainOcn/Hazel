package com.hazel.android.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FailedEntryTest {

    private val url = "https://example.com/watch?v=123"

    private fun failure(entryId: String? = null, id: Long = 1L, link: String = url) = FailedDownload(
        id = id, url = link, title = "t", author = "a", thumbnail = null, isVideo = true,
        errorLog = "HTTP 403", entryId = entryId
    )

    @Test
    fun theEntryAFailureBelongsToSurvivesARoundTrip() {
        val entries = listOf(failure("00000000000000a1", id = 1L), failure(id = 2L))
        val back = FailedDownloadRepository.decode(FailedDownloadRepository.encode(entries))
        assertEquals(entries, back)
        assertNull(back.last().entryId)
    }

    @Test
    fun oneEntryFailingDoesNotReplaceAnotherEntryOfTheSameLink() = with(FailedDownloadRepository) {
        assertFalse(failure("00000000000000a1").replacedBy(failure("00000000000000a2")))
        assertTrue(failure("00000000000000a1").replacedBy(failure("00000000000000a1")))
    }

    @Test
    fun aLinksOwnFailureIsReplacedByAnyNewerFailureOfIt() = with(FailedDownloadRepository) {
        assertTrue(failure().replacedBy(failure("00000000000000a1")))
        assertTrue(failure().replacedBy(failure()))
        assertFalse(failure().replacedBy(failure(link = "https://example.com/other")))
    }

    @Test
    fun aReadFailureOfTheLinkLeavesAnEntrysFailure() = with(FailedDownloadRepository) {
        assertFalse(failure("00000000000000a1").replacedBy(failure()))
    }

    @Test
    fun aBackupAddsEachEntrysFailureButNotTheLinksTwice() {
        val mine = FailedDownloadRepository.encode(listOf(failure("00000000000000a1", id = 1L), failure(id = 2L)))
        val theirs = FailedDownloadRepository.encode(
            listOf(failure("00000000000000a2", id = 3L), failure(id = 4L), failure("00000000000000a1", id = 5L))
        )
        val merged = FailedDownloadRepository.decode(BackupRepository.mergeLists(mine, theirs, "entryId|url"))
        assertEquals(listOf(1L, 2L, 3L), merged.map { it.id })
    }
}
