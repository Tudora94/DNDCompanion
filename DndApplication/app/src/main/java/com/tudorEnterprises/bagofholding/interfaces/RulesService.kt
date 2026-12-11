package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface RulesService {
    /** The rules (SRD 5.2.1) for the creation wizard. Pass the cached revision to get upToDate instead of the entries. */
    @GET("api/Rules/GetRules/{userId}/{rulesVersion}")
    suspend fun getRules(
        @Path("userId") userId: Int,
        @Path("rulesVersion") rulesVersion: String,
        @Query("revision") revision: String?,
    ): Response<GetRulesResponse>

    /**
     * One kind of rules entry (e.g. `monster`), for the reference kinds GetRules leaves out (#204). Pass the cached
     * revision to get upToDate instead of the entries.
     */
    @GET("api/Rules/GetKind/{userId}/{rulesVersion}/{kind}")
    suspend fun getKind(
        @Path("userId") userId: Int,
        @Path("rulesVersion") rulesVersion: String,
        @Path("kind") kind: String,
        @Query("revision") revision: String?,
    ): Response<GetRulesResponse>
}
