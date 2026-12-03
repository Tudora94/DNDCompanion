package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.requests.CreateJournalEntryRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateJournalEntryRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.GetJournalResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.JournalEntryResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface JournalService {
    @GET("api/Journal/GetJournal/{userId}/{campaignId}")
    suspend fun getJournal(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<GetJournalResponse>

    @POST("api/Journal/CreateJournalEntry")
    suspend fun createEntry(@Body request: CreateJournalEntryRequest): Response<JournalEntryResponse>

    @PUT("api/Journal/UpdateJournalEntry")
    suspend fun updateEntry(@Body request: UpdateJournalEntryRequest): Response<JournalEntryResponse>

    @DELETE("api/Journal/DeleteJournalEntry/{userId}/{entryId}")
    suspend fun deleteEntry(@Path("userId") userId: Int, @Path("entryId") entryId: Int): Response<JournalEntryResponse>
}
