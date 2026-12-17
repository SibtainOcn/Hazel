package com.hazel.android.update

import android.content.pm.PackageManager
import com.hazel.android.HazelApp
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import rikka.sui.Sui
import kotlin.coroutines.resume

/** Shizuku or Sui: runs `pm install` with shell rights, so an update installs in the background. */
internal object ShizukuInstall {
    const val SUPPORTED = true
    private const val REQUEST_CODE = 4801

    @Volatile
    private var suiChecked = false

    /** Sui hands its service over only after this; plain Shizuku comes through its provider. */
    private fun ensureSui() {
        if (suiChecked) return
        suiChecked = true
        runCatching { Sui.init(HazelApp.instance.packageName) }
    }

    fun running(): Boolean {
        ensureSui()
        return runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)
    }

    fun granted(): Boolean =
        running() && runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    /** Asks Shizuku for its permission; true once granted. */
    suspend fun requestPermission(): Boolean {
        if (!running()) return false
        if (granted()) return true
        return suspendCancellableCoroutine { cont ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != REQUEST_CODE) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    if (cont.isActive) cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            cont.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
            runCatching { Shizuku.requestPermission(REQUEST_CODE) }.onFailure {
                Shizuku.removeRequestPermissionResultListener(listener)
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /** A process running as Shizuku's user (shell or root). The API keeps this method private. */
    fun newProcess(command: Array<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        )
        method.isAccessible = true
        return method.invoke(null, command, null, null) as Process
    }
}
