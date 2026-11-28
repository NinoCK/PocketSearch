package com.bestassistant.skills

import android.content.Context

/** Whether the app with [packageName] is installed and can be opened (a music or navigation app). */
fun Context.hasApp(packageName: String): Boolean =
    runCatching { packageManager.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
