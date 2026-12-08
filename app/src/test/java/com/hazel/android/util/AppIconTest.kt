package com.hazel.android.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.hazel.android.data.ShareMenuBackup
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppIconTest {

    @Test
    fun `every icon's share entry reads back as its target, so shares open the same sheet`() {
        listOf(AppIcon.VIDEO, AppIcon.INSTANT, AppIcon.GALLERY, AppIcon.INSTANT_GALLERY).forEach { target ->
            listOf("", "White", "Glass").forEach { suffix ->
                assertEquals(target, AppIcon.baseName("com.hazel.android.$target$suffix"))
            }
        }
        assertEquals("ShareOverlayActivity", AppIcon.baseName("com.hazel.android.ui.share.ShareOverlayActivity"))
    }

    @Test
    fun `hidden share entries stay hidden across icon changes, and the last one never hides`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Hazel Adaptive is off until turned on.
        assertEquals(AppIcon.SHARE_TARGETS.toSet() - AppIcon.ADAPTIVE - AppIcon.SAVE, AppIcon.shownTargets(context))

        AppIcon.setShown(context, AppIcon.GALLERY, false)
        AppIcon.setShown(context, AppIcon.INSTANT_GALLERY, false)
        AppIcon.apply(context, AppIcon.GLASS)
        assertEquals(AppIcon.GLASS, AppIcon.current(context))
        assertEquals(setOf(AppIcon.VIDEO, AppIcon.INSTANT), AppIcon.shownTargets(context))

        AppIcon.setShown(context, AppIcon.INSTANT, false)
        assertFalse(AppIcon.setShown(context, AppIcon.VIDEO, false))
        AppIcon.setShown(context, AppIcon.ADAPTIVE, true)
        AppIcon.setShown(context, AppIcon.VIDEO, false)
        AppIcon.apply(context, AppIcon.CLASSIC)
        assertEquals(setOf(AppIcon.ADAPTIVE), AppIcon.shownTargets(context))
    }

    @Test
    fun `a restored backup brings back which share entries show`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppIcon.setShown(context, AppIcon.ADAPTIVE, true)
        AppIcon.setShown(context, AppIcon.GALLERY, false)
        ShareMenuBackup.save(context)
        val saved = AppIcon.shownTargets(context)

        AppIcon.setShown(context, AppIcon.GALLERY, true)
        AppIcon.setShown(context, AppIcon.ADAPTIVE, false)
        ShareMenuBackup.restore(context)
        assertEquals(saved, AppIcon.shownTargets(context))
    }
}
