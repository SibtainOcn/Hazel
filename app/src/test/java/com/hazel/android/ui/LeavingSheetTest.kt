package com.hazel.android.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.hazel.android.ui.components.LeavingSheet
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What is typed on an open sheet is still there after Android makes the screen anew. */
@RunWith(RobolectricTestRunner::class)
class LeavingSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun typedTextOutlivesARebuiltScreen() {
        val restore = StateRestorationTester(compose)
        var target: MutableState<String?>? = null
        var typed: MutableState<String>? = null
        restore.setContent {
            val open = rememberSaveable { mutableStateOf<String?>(null) }.also { target = it }
            LeavingSheet(open.value) { typed = rememberSaveable { mutableStateOf("") } }
        }
        repeat(2) { round ->
            compose.runOnIdle { target!!.value = "a" }
            compose.runOnIdle { typed!!.value = "typed $round" }
            restore.emulateSavedInstanceStateRestore()
            compose.runOnIdle { Assert.assertEquals("typed $round", typed!!.value) }
            compose.runOnIdle { target!!.value = null }
            compose.waitForIdle()
        }
        // Opened again it starts over.
        compose.runOnIdle { target!!.value = "a" }
        compose.runOnIdle { Assert.assertEquals("", typed!!.value) }
    }
}
