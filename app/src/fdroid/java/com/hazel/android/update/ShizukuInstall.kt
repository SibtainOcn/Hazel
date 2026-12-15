package com.hazel.android.update

/** F-Droid builds are updated by F-Droid, so they carry no Shizuku. */
internal object ShizukuInstall {
    const val SUPPORTED = false

    fun running(): Boolean = false

    fun granted(): Boolean = false

    suspend fun requestPermission(): Boolean = false

    fun newProcess(command: Array<String>): Process = throw UnsupportedOperationException()
}
