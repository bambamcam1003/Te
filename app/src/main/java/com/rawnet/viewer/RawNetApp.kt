package com.rawnet.viewer

import android.app.Application
import com.rawnet.viewer.data.AppDatabase
import com.rawnet.viewer.data.PacketRepository

class RawNetApp : Application() {

    val repository: PacketRepository by lazy {
        PacketRepository(AppDatabase.get(this).packetDao())
    }
}
