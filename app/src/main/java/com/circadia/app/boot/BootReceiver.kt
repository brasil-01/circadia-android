package com.circadia.app.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.circadia.app.core.Prefs
import com.circadia.app.service.FilterService

/**
 * Reinicia o filtro após o aparelho ligar ou o app ser atualizado,
 * mantendo a promessa de "100% automático".
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val prefs = Prefs(context)
            if (prefs.enabled) {
                FilterService.start(context)
            }
        }
    }
}
