package com.antigravity.nimilauncher.navigation

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.antigravity.nimilauncher.App
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager

/**
 * Bound service the Navigation SDK pushes turn-by-turn updates to (registered through
 * `Navigator.registerServiceForNavUpdates`). Each update is forwarded to [NavController].
 */
class NavInfoService : Service() {

    private val turnByTurn: TurnByTurnManager = TurnByTurnManager.createInstance()

    private val messenger = Messenger(
        object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what != TurnByTurnManager.MSG_NAV_INFO) {
                    super.handleMessage(msg)
                    return
                }
                val bundle = msg.data ?: return
                val info = turnByTurn.readNavInfoFromBundle(bundle) ?: return
                (application as App).navigation.onNavInfo(info)
            }
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder
}
