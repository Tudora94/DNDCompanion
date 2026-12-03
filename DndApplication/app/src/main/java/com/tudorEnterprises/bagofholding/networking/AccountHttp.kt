package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpValidateClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AccountHttp(val context: Context) {

    private val accountService = RetroFitHttpValidateClient.create(context)

    /** Permanently deletes the signed-in user's account on the server. Returns null on success, or an error message. */
    suspend fun deleteAccount(): String? {
        val userId = SecureStorage.getUserId(context)
        return try {
            val response = withContext(Dispatchers.IO) { accountService.deleteAccount(userId) }
            if (response.isSuccessful && response.body()?.success == true) {
                null
            } else {
                Log.e("AccountHttp", "Failed to delete account (${response.code()}): ${response.errorBody()?.string()}")
                "Your account couldn't be deleted. Please try again."
            }
        } catch (e: Exception) {
            Log.e("AccountHttp", "Failed to delete account: ${e.message}")
            "Couldn't reach the server. Check your connection and try again."
        }
    }
}
