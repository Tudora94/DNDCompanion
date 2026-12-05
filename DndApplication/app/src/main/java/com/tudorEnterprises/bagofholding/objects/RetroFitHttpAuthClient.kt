package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.tudorEnterprises.bagofholding.constants.baseUrl
import com.tudorEnterprises.bagofholding.interfaces.CampaignService
import com.tudorEnterprises.bagofholding.interfaces.CharacterService
import com.tudorEnterprises.bagofholding.interfaces.InventoryService
import com.tudorEnterprises.bagofholding.interfaces.JournalService
import com.tudorEnterprises.bagofholding.interfaces.LoginService
import com.tudorEnterprises.bagofholding.interfaces.PrepService
import com.tudorEnterprises.bagofholding.interfaces.GmService
import com.tudorEnterprises.bagofholding.interfaces.RulesService
import com.tudorEnterprises.bagofholding.interfaces.SessionService
import com.tudorEnterprises.bagofholding.networking.JwtHandler
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** Screenshot tests only: answers every request in place of the server. Always null in the app. */
@VisibleForTesting
internal var fakeServerForTests: Interceptor? = null

/** A client that signs requests with the user's token. */
private fun authedClient(context: Context): OkHttpClient = OkHttpClient.Builder()
    .apply { fakeServerForTests?.let { addInterceptor(it) } }
    .addInterceptor(JwtHandler(context))
    .build()

object RetroFitHttpAuthClient {
    val api: LoginService by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .apply { fakeServerForTests?.let { client(OkHttpClient.Builder().addInterceptor(it).build()) } }
            .build()
            .create(LoginService::class.java)
    }
}

object RetroFitHttpValidateClient {
    fun create(context: Context): LoginService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl) // Replace with actual base URL
            .addConverterFactory(GsonConverterFactory.create())
            .client(client) // Attach OkHttpClient with the interceptor
            .build()
            .create(LoginService::class.java)
    }
}

object RetroFitHttpCampaignClient {
    fun create(context: Context): CampaignService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl) // Replace with actual base URL
            .addConverterFactory(GsonConverterFactory.create())
            .client(client) // Attach OkHttpClient with the interceptor
            .build()
            .create(CampaignService::class.java)
    }
}

object RetroFitHttpCharacterClient {
    fun create(context: Context): CharacterService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl) // Replace with actual base URL
            .addConverterFactory(GsonConverterFactory.create())
            .client(client) // Attach OkHttpClient with the interceptor
            .build()
            .create(CharacterService::class.java)
    }

    object RetroFitHttpInventoryClient {
        fun create(context: Context): InventoryService {
            val client = authedClient(context)

            return Retrofit.Builder()
                .baseUrl(baseUrl) // Replace with actual base URL
                .addConverterFactory(GsonConverterFactory.create())
                .client(client) // Attach OkHttpClient with the interceptor
                .build()
                .create(InventoryService::class.java)
        }
    }

}

object RetroFitHttpJournalClient {
    fun create(context: Context): JournalService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(JournalService::class.java)
    }
}

object RetroFitHttpSessionClient {
    fun create(context: Context): SessionService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(SessionService::class.java)
    }
}

object RetroFitHttpPrepClient {
    fun create(context: Context): PrepService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(PrepService::class.java)
    }
}

object RetroFitHttpRulesClient {
    fun create(context: Context): RulesService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(RulesService::class.java)
    }
}

object RetroFitHttpGmClient {
    fun create(context: Context): GmService {
        val client = authedClient(context)

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(GmService::class.java)
    }
}
