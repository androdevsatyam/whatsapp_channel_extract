package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val appCheckConfigured = AtomicBoolean(false)

/**
 * Ensures the default FirebaseApp is initialized in the current process, including when
 * AccessibilityService or FloatingTrackballService runs before MainActivity.
 */
@Synchronized
fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    // 1. Standard resource-based initialization via google-services plugin
    runCatching { FirebaseApp.initializeApp(appContext) }
        .getOrNull()
        ?.let { return it }

    // 2. Fallback: explicitly look up google-services string resources across candidate packages
    val options = resolveFirebaseOptionsFromResources(appContext)
    if (options != null) {
        return runCatching {
            FirebaseApp.initializeApp(appContext, options)
        }.onFailure {
            Log.e(TAG, "Explicit FirebaseApp.initializeApp(context, options) failed", it)
        }.getOrNull()
    }

    Log.e(
        TAG,
        "Firebase resources (google_app_id / google_api_key) were not found in APK resources for ${appContext.packageName}."
    )
    return null
}

private fun resolveFirebaseOptionsFromResources(context: Context): FirebaseOptions? {
    val packages = listOf(
        context.packageName,
        BuildConfig.APPLICATION_ID,
        "com.example"
    ).distinct()

    fun findString(name: String): String? {
        for (pkg in packages) {
            val id = context.resources.getIdentifier(name, "string", pkg)
            if (id != 0) {
                val value = runCatching { context.getString(id) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    val appId = findString("google_app_id") ?: return null
    val apiKey = findString("google_api_key") ?: return null

    val builder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)

    findString("project_id")?.let { builder.setProjectId(it) }
    findString("gcm_defaultSenderId")?.let { builder.setGcmSenderId(it) }
    findString("google_storage_bucket")?.let { builder.setStorageBucket(it) }

    return builder.build()
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseAppInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check installation because FirebaseApp could not be initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheckConfigured.set(true)
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    appCheckConfigured.set(true)
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Safe entry point for background services (AccessibilityService / BroadcastDigestProcessor)
 * to guarantee FirebaseApp and App Check are ready without clobbering MainActivity's debug token.
 */
fun ensureAppCheckConfiguredForService(context: Context): Boolean {
    val app = ensureFirebaseAppInitialized(context) ?: return false
    if (!appCheckConfigured.get()) {
        configureAppCheck(context.applicationContext ?: context, null)
    }
    return FirebaseApp.getApps(context.applicationContext ?: context).isNotEmpty() && app != null
}
