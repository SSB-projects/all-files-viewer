package com.allview.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

data class AppOption(
    val packageName: String,
    val label: String
)

object AppRouterPrefs {
    private const val PREF_NAME = "allview_default_router"
    const val BUILT_IN = "ALLVIEW_BUILT_IN"

    fun getSavedAppForExt(context: Context, ext: String): String? {
        if (ext.isBlank()) return null
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(ext.lowercase(), null)
    }

    fun setSavedAppForExt(context: Context, ext: String, packageName: String) {
        if (ext.isBlank()) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(ext.lowercase(), packageName).apply()
    }

    fun clearSavedAppForExt(context: Context, ext: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(ext.lowercase()).apply()
    }

    fun getAllSavedRules(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.all.mapValues { it.value.toString() }
    }

    fun queryCompatibleApps(context: Context, mimeType: String): List<AppOption> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://com.allview.app/dummy"), mimeType)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }

        return resolveInfos
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map {
                AppOption(
                    packageName = it.activityInfo.packageName,
                    label = it.loadLabel(pm).toString()
                )
            }
            .sortedBy { it.label }
    }

    fun launchExternalApp(context: Context, uri: Uri, mimeType: String, packageName: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage(packageName)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}
