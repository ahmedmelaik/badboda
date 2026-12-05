package com.melaik.badboda

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.melaik.badboda.core.model.BadbodaThemeStyle

/** Switches the launcher icon to match the chosen theme (one alias per theme). */
object ThemeIcon {
    private fun alias(context: Context, style: BadbodaThemeStyle) =
        ComponentName(context, "com.melaik.badboda.Launcher_${style.name}")

    fun apply(context: Context, style: BadbodaThemeStyle) {
        val pm = context.packageManager
        val wanted = alias(context, style)
        val current = runCatching { pm.getComponentEnabledSetting(wanted) }.getOrNull()
        val alreadyOn = current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && style == BadbodaThemeStyle.CINEMA)
        if (alreadyOn && BadbodaThemeStyle.entries.none { it != style && isOn(pm, alias(context, it), it) }) return
        // turn the new one on first so the app always has a launcher entry
        runCatching {
            pm.setComponentEnabledSetting(
                wanted,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        BadbodaThemeStyle.entries.filter { it != style }.forEach { other ->
            runCatching {
                pm.setComponentEnabledSetting(
                    alias(context, other),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    private fun isOn(pm: PackageManager, name: ComponentName, style: BadbodaThemeStyle): Boolean {
        val state = runCatching { pm.getComponentEnabledSetting(name) }.getOrNull()
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && style == BadbodaThemeStyle.CINEMA)
    }
}
