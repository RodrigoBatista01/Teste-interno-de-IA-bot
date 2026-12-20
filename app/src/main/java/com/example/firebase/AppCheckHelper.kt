package com.example.firebase

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val appCheckInstalled = AtomicBoolean(false)
private val prefetchMutex = Mutex()

@Volatile
private var prefetchAttempted = false

@Volatile
private var firstAppCheckError: String? = null

@Volatile
private var runtimeKeyInfo: String = ""

@Volatile
var appCheckDiagnosticStatus: String = "Não inicializado"
    private set

fun configureAppCheck(context: Context, intent: Intent?) {
    if (!appCheckInstalled.compareAndSet(false, true)) {
        return
    }
    try {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val sha1Prefix = readApkSha1Prefix(appContext)

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures DebugAppCheckProviderFactory reads the secret immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
                appCheckDiagnosticStatus = "Debug | token recebido"
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
                appCheckDiagnosticStatus = "Debug | sem token no Intent"
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            runtimeKeyInfo = "pkg=${appContext.packageName} sha1=$sha1Prefix"
            Log.d(TAG, "DebugAppCheckProviderFactory installed. $runtimeKeyInfo")
        } else {
            val resId = appContext.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                appContext.packageName
            )
            if (resId != 0) {
                val siteKey = appContext.getString(resId).trim()
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    val keyPreview = siteKey.take(8)
                    runtimeKeyInfo = "pkg=${appContext.packageName} key=$keyPreview… sha1=$sha1Prefix"
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed. $runtimeKeyInfo")
                    appCheckDiagnosticStatus = "Release | reCAPTCHA configurado"
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                    appCheckDiagnosticStatus = "Release | recaptcha_site_key em branco"
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
                appCheckDiagnosticStatus = "Release | recaptcha_site_key ausente no APK"
            }
        }
    } catch (e: Exception) {
        appCheckInstalled.set(false)
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        appCheckDiagnosticStatus = "Erro init: ${e.javaClass.simpleName}: ${e.localizedMessage}"
    }
}

/**
 * Executa uma única tentativa inicial de obter o token do App Check antes da primeira chamada
 * ao Gemini. Se funcionar, o token fica em cache no SDK (zero chamadas extras). Se falhar,
 * captura o erro real original antes que o RetryManager do Firebase mascare as tentativas
 * seguintes como "Too many attempts.".
 */
suspend fun prefetchAppCheckTokenOnce() {
    if (prefetchAttempted) return
    prefetchMutex.withLock {
        if (prefetchAttempted) return
        prefetchAttempted = true
        try {
            val result = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
            if (result.token.isNotBlank()) {
                firstAppCheckError = null
                Log.d(TAG, "Initial App Check token prefetched successfully.")
            } else {
                firstAppCheckError = "token retornado vazio"
                Log.w(TAG, "Initial App Check token returned empty.")
            }
        } catch (e: Exception) {
            val rootCause = e.cause?.localizedMessage?.takeIf { it != e.localizedMessage }
            val detail = buildString {
                append(e.javaClass.simpleName)
                append(": ")
                append(e.localizedMessage ?: "sem detalhe")
                if (!rootCause.isNullOrBlank()) {
                    append(" | causa: ")
                    append(rootCause)
                }
            }
            firstAppCheckError = detail
            Log.e(TAG, "Initial App Check token fetch failed: $detail ($runtimeKeyInfo)", e)
        }
    }
}

suspend fun diagnoseAppCheckFailure(): String {
    val cachedError = firstAppCheckError
    val tokenCheck = if (!cachedError.isNullOrBlank()) {
        "erro real: $cachedError"
    } else {
        try {
            val result = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
            if (result.token.isNotBlank()) "token gerado localmente" else "token vazio"
        } catch (e: Exception) {
            Log.e(TAG, "App Check token fetch diagnostic failed", e)
            "falha ao gerar token (${e.localizedMessage ?: e.javaClass.simpleName})"
        }
    }
    val meta = if (runtimeKeyInfo.isNotBlank()) " | $runtimeKeyInfo" else ""
    return "Diagnóstico: $appCheckDiagnosticStatus$meta | $tokenCheck"
}

private fun readApkSha1Prefix(context: Context): String {
    return runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return "indisponivel"
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.take(4).joinToString(":") { "%02X".format(it) } + "…"
    }.getOrElse { "erro" }
}
