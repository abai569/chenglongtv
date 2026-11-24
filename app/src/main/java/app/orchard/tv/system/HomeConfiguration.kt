package app.orchard.tv.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.guard.HomeGuardService

/** Read-only system probes; changes are made through the system's own settings UI. */
object HomeConfiguration {
    private const val PREFS = "home_configuration"
    private const val ORIGINAL = "original_home"

    data class State(
        val home: String?,
        val standInInstalled: Boolean,
        val guardEnabled: Boolean,
        val guardRunning: Boolean,
        val original: String?,
        val restoring: Boolean,
    )

    fun read(context: Context): State {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val home = context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.let { ComponentName(it.packageName, it.name).flattenToString() }
            ?.takeUnless { it.contains("ResolverActivity") || it.contains("ChooserActivity") }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return State(
            home,
            runCatching { context.packageManager.getPackageInfo("com.ts.launcher", 0) }.isSuccess,
            GuardSetup.isEnabled(context),
            HomeGuardService.isRunning,
            prefs.getString(ORIGINAL, null),
            prefs.getBoolean("restoring", false),
        )
    }

    fun rememberOriginal(context: Context): State {
        val state = read(context)
        if (state.original == null && state.home != null &&
            !state.home.startsWith(context.packageName + "/") && !state.home.startsWith("com.ts.launcher/")) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ORIGINAL, state.home).commit()
        }
        return read(context)
    }

    fun begin(context: Context, restoring: Boolean) {
        rememberOriginal(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("restoring", restoring).commit()
    }
}
