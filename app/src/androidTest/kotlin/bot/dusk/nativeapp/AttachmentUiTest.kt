package bot.dusk.nativeapp

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import bot.dusk.nativeapp.data.Appearance
import bot.dusk.nativeapp.data.Upload
import bot.dusk.nativeapp.ui.chat.ComposerBar
import bot.dusk.nativeapp.ui.chat.ComposerState
import bot.dusk.nativeapp.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A failed upload is never silent: it shows why, offers Retry, and holds Send until it is retried or removed. */
@RunWith(AndroidJUnit4::class)
class AttachmentUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun failedUploadShowsWhyOffersRetryAndHoldsSend() = rule.explained("attachments") {
        val state = ComposerState()
        val retried = mutableListOf<String>()
        rule.setContent {
            DuskTheme(Appearance()) {
                Box(Modifier.fillMaxSize()) {
                    ComposerBar(
                        state, working = false, enabled = true, placeholder = "Message",
                        onSend = {}, onStop = {}, onPhotos = {}, onCamera = {}, onFiles = {}, onVoice = null,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        onRetryUpload = { retried += it.id },
                    )
                }
            }
        }
        rule.runOnUiThread {
            state.uploads += Upload("ok", "cat.jpg", "image/jpeg", 1_000, path = "uploads/cat.jpg", image = true)
            state.uploads += Upload("bad", "scan.heic", "image/heic", 2_000, failed = "Upload refused (413)", image = true, sourceUri = "content://test/scan")
        }
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("composer.uploadError")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("composer.uploadError").assertIsDisplayed()
        assertFalse("Send waits while an upload has failed", state.canSend)
        saveShot("60-upload-failed")

        rule.onNodeWithTag("composer.uploadRetry").performClick()
        assertEquals(listOf("bad"), retried)

        rule.runOnUiThread {
            val at = state.uploads.indexOfFirst { it.id == "bad" }
            state.uploads[at] = state.uploads[at].copy(failed = null, path = "uploads/scan.jpg", mime = "image/jpeg", name = "scan.jpg")
        }
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("composer.uploadError")).fetchSemanticsNodes().isEmpty() }
        assertTrue("Send is ready once every upload is in", state.canSend)
        saveShot("61-upload-retried")
    }
}
