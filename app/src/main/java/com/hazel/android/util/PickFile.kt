package com.hazel.android.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

/**
 * Picks one file through ACTION_GET_CONTENT, so the system picker lists apps that hand over
 * files (gallery, file managers, archive apps) next to storage and cloud roots. The link is
 * readable for the current task only, so the caller copies the file before working on it.
 */
class PickFile : ActivityResultContract<Array<String>, Uri?>() {

    override fun createIntent(context: Context, input: Array<String>): Intent =
        Intent(Intent.ACTION_GET_CONTENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.singleOrNull() ?: "*/*")
            .apply { if (input.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, input) }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}
