package com.admiral456.purecast.playback

import android.content.Context
import com.admiral456.purecast.server.DlnaMediaServer
import com.admiral456.purecast.server.LocalMediaServer

object PureCastRuntime {
    @Volatile
    private var server: LocalMediaServer? = null

    @Volatile
    private var dlnaMediaServer: DlnaMediaServer? = null

    @Synchronized
    fun getMediaServer(context: Context): LocalMediaServer {
        server?.let { return it }
        return LocalMediaServer(context.applicationContext).also { server = it }
    }

    @Synchronized
    fun getDlnaMediaServer(context: Context): DlnaMediaServer {
        dlnaMediaServer?.let { return it }
        return DlnaMediaServer(context.applicationContext).also { dlnaMediaServer = it }
    }

    @Synchronized
    fun shutdown() {
        dlnaMediaServer?.close()
        dlnaMediaServer = null
        server?.close()
        server = null
    }
}
