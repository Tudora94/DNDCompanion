package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.KeyStore

object SecureStorage {
    private const val FILE_NAME = "secure_prefs"

    /**
     * Opens the encrypted login storage. If it can't be decrypted, for example because the file was
     * restored from a backup onto a device that doesn't have its Android Keystore key (AEADBadTagException),
     * it is deleted and recreated empty rather than crashing the app. The user just has to sign in again.
     * If that still fails, the Keystore master key is deleted and recreated too.
     */
    /** Screenshot tests only: plain preferences, as the JVM has no Android Keystore. */
    @VisibleForTesting
    internal var plainForTests = false

    @Synchronized
    private fun getPreferences(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        if (plainForTests) return appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        return openWithRecovery(
            open = { createPreferences(appContext) },
            resetSteps = listOf(
                { appContext.deleteSharedPreferences(FILE_NAME) },
                {
                    deleteMasterKey()
                    appContext.deleteSharedPreferences(FILE_NAME)
                },
            ),
            onReset = { attempt, error ->
                Log.w("SecureStorage", "Couldn't open $FILE_NAME (attempt $attempt); resetting it. You'll need to sign in again.", error)
            },
        )
    }

    private fun createPreferences(context: Context): SharedPreferences =
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

    private fun deleteMasterKey() {
        try {
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
        } catch (e: Exception) {
            Log.w("SecureStorage", "Couldn't delete the master key", e)
        }
    }

    fun saveToken(context: Context, token: String) {
        getPreferences(context).edit().putString("jwt_token", token).apply()
    }

    fun getToken(context: Context): String? {
        return getPreferences(context).getString("jwt_token", null)
    }

    fun clearToken(context: Context) {
        getPreferences(context).edit().remove("jwt_token").apply()
    }

    fun saveRefreshToken(context: Context, token: String) {
        getPreferences(context).edit().putString("refresh_token", token).apply()
    }

    fun getRefreshToken(context: Context): String? {
        return getPreferences(context).getString("refresh_token", null)
    }

    fun clearRefreshToken(context: Context) {
        getPreferences(context).edit().remove("refresh_token").apply()
    }

    fun saveUserId(context: Context, userId: String) {
        getPreferences(context).edit().putString("userId", userId).apply()
    }

    fun getUserId(context: Context): String {
        return getPreferences(context).getString("userId", null) ?: "0"
    }

    fun clearUserId(context: Context) {
        getPreferences(context).edit().remove("userId").apply()
    }

    /** The name the user signed in with, for "Welcome back". */
    fun saveUsername(context: Context, username: String) {
        getPreferences(context).edit().putString("username", username).apply()
    }

    fun getUsername(context: Context): String? {
        return getPreferences(context).getString("username", null)
    }

    /** Removes everything stored here: the access token, refresh token and user id. */
    fun clearAll(context: Context) {
        getPreferences(context).edit().clear().commit()
    }

}