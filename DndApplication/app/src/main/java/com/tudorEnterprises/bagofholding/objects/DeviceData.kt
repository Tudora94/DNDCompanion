package com.tudorEnterprises.bagofholding.objects

import android.content.Context

/** Everything the app keeps on the device for the signed-in user. */
object DeviceData {

    /** The Room databases created by the *SqlActivity classes in dataStorage. */
    private val databases = listOf(
        "campaign_database",
        "campaign_Characters_database",
        "character_database",
        "inventory_database",
        "journal_database",
    )

    /** Signs the user out and removes their tokens and all cached data from the device. */
    fun clearAll(context: Context) {
        SecureStorage.clearAll(context)
        databases.forEach { context.deleteDatabase(it) }
    }
}
