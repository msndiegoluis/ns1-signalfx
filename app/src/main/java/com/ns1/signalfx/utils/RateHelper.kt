package com.ns1.signalfx.utils

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.ns1.signalfx.R

object RateHelper {

    private const val PREFS_NAME = "rate_prefs"
    private const val KEY_LAUNCH_COUNT = "launch_count"
    private const val KEY_SHOULD_SHOW = "should_show_dialog"
    private const val LAUNCH_THRESHOLD = 3

    fun appLaunched(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val shouldShow = prefs.getBoolean(KEY_SHOULD_SHOW, true)

        if (!shouldShow) return

        val count = prefs.getInt(KEY_LAUNCH_COUNT, 0) + 1
        prefs.edit().putInt(KEY_LAUNCH_COUNT, count).apply()

        if (count >= LAUNCH_THRESHOLD) {
            showRateDialog(context)
            prefs.edit().putInt(KEY_LAUNCH_COUNT, 0).apply()
        }
    }

    private fun showRateDialog(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        AlertDialog.Builder(context)
            .setTitle(R.string.rate_dialog_title)
            .setMessage(R.string.rate_dialog_message)
            .setPositiveButton(R.string.rate_dialog_ok) { _, _ ->
                AppRatingManager.openPlayStore(context)
                prefs.edit().putBoolean(KEY_SHOULD_SHOW, false).apply()
            }
            .setNegativeButton(R.string.rate_dialog_never) { _, _ ->
                prefs.edit().putBoolean(KEY_SHOULD_SHOW, false).apply()
            }
            .setNeutralButton(R.string.rate_dialog_later, null)
            .setCancelable(true)
            .show()
    }
}
