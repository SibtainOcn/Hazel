/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.hazel.android.HazelApp
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The Wi-Fi only rule, shared by the yt-dlp and gallery-dl queues so both hold and resume alike.
 *
 * A held queue registers a resume here. All of them run once the default network is Wi-Fi or
 * Ethernet, or once the setting is turned off. The default network is watched rather than any
 * Wi-Fi network: a Wi-Fi that is up but not yet the default would pass a wait and fail the
 * check that follows, over and over.
 */
object WifiGate {

    private val lock = Any()
    private val waiting = LinkedHashMap<String, () -> Unit>()
    private var cm: ConnectivityManager? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var settingWatch: Job? = null
    private var appContext: Context? = null

    const val YT_DLP = "yt-dlp"
    const val GALLERY = "gallery"

    /**
     * Ethernet counts: a dock or adapter spends nobody's allowance. A VPN reports the transport
     * it runs over alongside its own, so a VPN over Wi-Fi is still Wi-Fi here.
     */
    fun onWifiOrEthernet(caps: NetworkCapabilities?): Boolean =
        caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))

    /** True when Wi-Fi only is on and the default network is neither Wi-Fi nor Ethernet. */
    suspend fun blocked(context: Context): Boolean {
        if (!SettingsRepository.getWifiOnly(context).first()) return false
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = runCatching { manager.activeNetwork?.let { manager.getNetworkCapabilities(it) } }.getOrNull()
        return !onWifiOrEthernet(caps)
    }

    /** Runs [resume] once downloads may go ahead; a later hold by the same [owner] replaces it. */
    fun hold(context: Context, owner: String, resume: () -> Unit) {
        val app = context.applicationContext
        synchronized(lock) {
            appContext = app
            waiting[owner] = resume
            if (settingWatch == null) {
                settingWatch = HazelApp.instance.applicationScope.launch {
                    SettingsRepository.getWifiOnly(app).first { !it }
                    open()
                }
            }
            if (callback == null) listen(app)
        }
    }

    /** Drops [owner]'s pending resume, e.g. when its queue was cancelled while held. */
    fun release(owner: String) {
        synchronized(lock) {
            waiting.remove(owner)
            if (waiting.isEmpty()) stopWatching()
        }
    }

    private fun listen(app: Context) {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return
        val watcher = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (onWifiOrEthernet(runCatching { manager.getNetworkCapabilities(network) }.getOrNull())) open()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (onWifiOrEthernet(caps)) open()
            }
        }
        if (runCatching { manager.registerDefaultNetworkCallback(watcher) }.isSuccess) {
            cm = manager
            callback = watcher
        }
    }

    private fun stopWatching() {
        callback?.let { cb -> runCatching { cm?.unregisterNetworkCallback(cb) } }
        callback = null
        cm = null
        settingWatch?.cancel()
        settingWatch = null
    }

    private fun open() {
        val resumes = synchronized(lock) {
            if (waiting.isEmpty()) return
            stopWatching()
            waiting.values.toList().also { waiting.clear() }
        }
        appContext?.let { DownloadNotificationHelper.cancelWaitingForWifi(it) }
        resumes.forEach { runCatching { it() } }
    }
}
