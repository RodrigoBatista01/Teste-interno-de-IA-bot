package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
var appCheckDiagnosticStatus: String = "Não inicializado"
    private set

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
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
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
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
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        appCheckDiagnosticStatus = "Erro init: ${e.javaClass.simpleName}: ${e.localizedMessage}"
    }
}

suspend fun diagnoseAppCheckFailure(): String {
    val tokenCheck = try {
        val result = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        if (result.token.isNotBlank()) "token gerado localmente" else "token vazio"
    } catch (e: Exception) {
        Log.e(TAG, "App Check token fetch diagnostic failed", e)
        "falha ao gerar token (${e.localizedMessage ?: e.javaClass.simpleName})"
    }
    return "Diagnóstico: $appCheckDiagnosticStatus | $tokenCheck"
}
