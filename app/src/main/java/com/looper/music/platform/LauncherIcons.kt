package com.looper.music.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches the home screen icon by enabling one <activity-alias> from
 * AndroidManifest.xml and disabling the rest.
 */
class LauncherIcons(private val context: Context) {
    companion object {
        const val DEFAULT = "default"

        val aliases: Map<String, String> = mapOf(
            DEFAULT to "com.looper.music.LauncherDefault",
            "lime_peek" to "com.looper.music.LauncherLimePeek",
            "white_peek" to "com.looper.music.LauncherWhitePeek",
            "red_peek" to "com.looper.music.LauncherRedPeek",
            "dark_peek" to "com.looper.music.LauncherDarkPeek",
            "lime_headphones" to "com.looper.music.LauncherLimeHeadphones",
            "white_headphones" to "com.looper.music.LauncherWhiteHeadphones",
            "red_headphones" to "com.looper.music.LauncherRedHeadphones",
            "dark_headphones" to "com.looper.music.LauncherDarkHeadphones",
            "light_play" to "com.looper.music.LauncherLightPlay",
            "dark_play" to "com.looper.music.LauncherDarkPlay",
            "lime_play" to "com.looper.music.LauncherLimePlay",
            "red_play" to "com.looper.music.LauncherRedPlay",
        )
    }

    private fun component(cls: String) = ComponentName(context.packageName, cls)

    fun getCurrentIconId(): String {
        val pm = context.packageManager
        return aliases.entries.firstOrNull { (id, cls) ->
            when (pm.getComponentEnabledSetting(component(cls))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id == DEFAULT
                else -> false
            }
        }?.key ?: DEFAULT
    }

    fun setIcon(id: String): Result<Unit> {
        val target = aliases[id] ?: return Result.failure(IllegalArgumentException("Unknown icon: $id"))
        return runCatching {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                component(target),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            for (cls in aliases.values) {
                if (cls == target) continue
                pm.setComponentEnabledSetting(
                    component(cls),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
