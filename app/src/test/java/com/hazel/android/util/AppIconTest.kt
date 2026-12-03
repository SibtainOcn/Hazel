package com.hazel.android.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
        assertEquals(AppIcon.SHARE_TARGETS.toSet(), AppIcon.shownTargets(context))

        AppIcon.setShown(context, AppIcon.GALLERY, false)
        AppIcon.setShown(context, AppIcon.INSTANT_GALLERY, false)
        AppIcon.apply(context, AppIcon.GLASS)
        assertEquals(AppIcon.GLASS, AppIcon.current(context))
        assertEquals(setOf(AppIcon.VIDEO, AppIcon.INSTANT), AppIcon.shownTargets(context))

        AppIcon.setShown(context, AppIcon.INSTANT, false)
        assertFalse(AppIcon.setShown(context, AppIcon.VIDEO, false))
        AppIcon.apply(context, AppIcon.CLASSIC)
        assertEquals(setOf(AppIcon.VIDEO), AppIcon.shownTargets(context))
    }
}
