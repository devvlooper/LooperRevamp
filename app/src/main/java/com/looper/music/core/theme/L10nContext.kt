package com.looper.music.core.theme

import android.content.Context
import androidx.annotation.StringRes

/**
 * 1:1 port of `L10nContext` (`lib/core/utils/l10n.dart`).
 */
object L10nContext {
    fun str(context: Context, @StringRes resId: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(resId) else context.getString(resId, *args)
}
