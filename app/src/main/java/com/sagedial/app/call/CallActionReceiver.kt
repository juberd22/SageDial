package com.sagedial.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sagedial.app.InCallActivity

class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_ANSWER_CALL -> {
                CallManager.answer()
                val openUi = Intent(context, InCallActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                }
                try {
                    context.startActivity(openUi)
                } catch (_: Exception) {
                    // Android Telecom will still handle active call audio if launch is blocked
                }
            }
            ACTION_DECLINE_CALL -> {
                CallManager.hangUp()
            }
            ACTION_HANG_UP_CALL -> {
                CallManager.hangUp()
            }
        }
    }

    companion object {
        const val ACTION_ANSWER_CALL = "com.sagedial.app.action.ANSWER_CALL"
        const val ACTION_DECLINE_CALL = "com.sagedial.app.action.DECLINE_CALL"
        const val ACTION_HANG_UP_CALL = "com.sagedial.app.action.HANG_UP_CALL"
    }
}
