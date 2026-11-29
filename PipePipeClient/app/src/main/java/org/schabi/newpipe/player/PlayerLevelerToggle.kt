package org.schabi.newpipe.player

import android.graphics.Paint
import android.widget.TextView
import android.widget.Toast
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R

/**
 * PipePipe Leveler: кнопка «Ровно» в плеере — одним нажатием включает или выключает всю
 * обработку звука (выравнивание, шумоподавление, разборчивую речь). Это тот же переключатель,
 * что «Ровная громкость» в настройках; звук меняется сразу, без перезапуска видео.
 */
object PlayerLevelerToggle {

    @JvmStatic
    fun setup(player: Player) {
        val button = player.binding.levelerToggle
        button.setOnClickListener {
            val c = player.context
            val prefs = PreferenceManager.getDefaultSharedPreferences(c)
            val key = c.getString(R.string.leveler_enabled_key)
            val enabled = !prefs.getBoolean(key, true)
            prefs.edit().putBoolean(key, enabled).apply()
            render(player)
            Toast.makeText(
                c,
                if (enabled) R.string.leveler_toggle_on else R.string.leveler_toggle_off,
                Toast.LENGTH_SHORT
            ).show()
        }
        render(player)
    }

    /** Вид кнопки по настройке: включено — ярко, выключено — тускло и зачёркнуто. */
    @JvmStatic
    fun render(player: Player) {
        val binding = player.binding ?: return
        val button: TextView = binding.levelerToggle
        val c = player.context
        val enabled = PreferenceManager.getDefaultSharedPreferences(c)
            .getBoolean(c.getString(R.string.leveler_enabled_key), true)
        button.alpha = if (enabled) 1f else 0.45f
        button.paintFlags = if (enabled) {
            button.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        } else {
            button.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        button.contentDescription = c.getString(
            if (enabled) R.string.leveler_toggle_on else R.string.leveler_toggle_off
        )
    }
}
