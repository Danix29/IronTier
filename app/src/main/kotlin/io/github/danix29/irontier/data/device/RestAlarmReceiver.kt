package io.github.danix29.irontier.data.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
internal class RestAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var alerts: RestAlerts

    override fun onReceive(context: Context, intent: Intent) {
        val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                alerts.restFinished(endsAt)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ENDS_AT = "ends_at"
    }
}
