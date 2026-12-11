package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.requests.AddMonstersRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustHpRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustMonsterHpRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.BeginCombatRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.CombatantRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.DeathSaveRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveCoinsRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.NpcActionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RequestRollRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SendRollRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetFateRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UndoRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UseItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetInitiativeRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetMonsterConditionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.StartEncounterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToAllRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.MarkNoticesSeenRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetConditionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SimpleSessionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.StartSessionRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.SessionActionResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface SessionService {
    @GET("api/Session/GetLiveSession/{userId}/{campaignId}")
    suspend fun getLiveSession(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<LiveSessionState>

    @GET("api/Session/GetSessionHistory/{userId}/{campaignId}")
    suspend fun getSessionHistory(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<com.tudorEnterprises.bagofholding.dataModels.responses.SessionHistoryResponse>

    @GET("api/Session/GetSessionRecap/{userId}/{sessionId}")
    suspend fun getSessionRecap(@Path("userId") userId: Int, @Path("sessionId") sessionId: Int): Response<com.tudorEnterprises.bagofholding.dataModels.responses.SessionRecapResponse>

    @POST("api/Session/StartSession")
    suspend fun startSession(@Body request: StartSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/AdjustHp")
    suspend fun adjustHp(@Body request: AdjustHpRequest): Response<SessionActionResponse>

    @POST("api/Session/SetCondition")
    suspend fun setCondition(@Body request: SetConditionRequest): Response<SessionActionResponse>

    @POST("api/Session/GiveItem")
    suspend fun giveItem(@Body request: GiveItemRequest): Response<SessionActionResponse>

    @POST("api/Session/GiveItemToAll")
    suspend fun giveItemToAll(@Body request: GiveItemToAllRequest): Response<SessionActionResponse>

    @POST("api/Session/LongRest")
    suspend fun longRest(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/ShortRest")
    suspend fun shortRest(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/EndShortRest")
    suspend fun endShortRest(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/SpendHitDice")
    suspend fun spendHitDice(@Body request: com.tudorEnterprises.bagofholding.dataModels.requests.SpendHitDiceRequest): Response<SessionActionResponse>

    @POST("api/Session/EndSession")
    suspend fun endSession(@Body request: SimpleSessionRequest): Response<EndSessionResponse>

    @POST("api/Session/StartEncounter")
    suspend fun startEncounter(@Body request: StartEncounterRequest): Response<SessionActionResponse>

    @POST("api/Session/AddMonsters")
    suspend fun addMonsters(@Body request: AddMonstersRequest): Response<SessionActionResponse>

    @POST("api/Session/SetInitiative")
    suspend fun setInitiative(@Body request: SetInitiativeRequest): Response<SessionActionResponse>

    @POST("api/Session/BeginCombat")
    suspend fun beginCombat(@Body request: BeginCombatRequest): Response<SessionActionResponse>

    @POST("api/Session/RollForMonsters")
    suspend fun rollForMonsters(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/PreviousTurn")
    suspend fun previousTurn(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/RemoveCombatant")
    suspend fun removeCombatant(@Body request: CombatantRequest): Response<SessionActionResponse>

    @POST("api/Session/RevealCombatantName")
    suspend fun revealCombatantName(@Body request: CombatantRequest): Response<SessionActionResponse>

    @POST("api/Session/SetFate")
    suspend fun setFate(@Body request: SetFateRequest): Response<SessionActionResponse>

    @POST("api/Session/Undo")
    suspend fun undo(@Body request: UndoRequest): Response<SessionActionResponse>

    @POST("api/Session/NpcAction")
    suspend fun npcAction(@Body request: NpcActionRequest): Response<SessionActionResponse>

    @POST("api/Session/RequestRoll")
    suspend fun requestRoll(@Body request: RequestRollRequest): Response<SessionActionResponse>

    @POST("api/Session/SendRoll")
    suspend fun sendRoll(@Body request: SendRollRequest): Response<SessionActionResponse>

    @POST("api/Session/CloseRoll")
    suspend fun closeRoll(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/DeathSave")
    suspend fun deathSave(@Body request: DeathSaveRequest): Response<SessionActionResponse>

    @POST("api/Session/UseItem")
    suspend fun useItem(@Body request: UseItemRequest): Response<SessionActionResponse>

    @POST("api/Session/GiveCoins")
    suspend fun giveCoins(@Body request: GiveCoinsRequest): Response<SessionActionResponse>

    @POST("api/Session/SkipEncounterGold")
    suspend fun skipEncounterGold(@Body request: com.tudorEnterprises.bagofholding.dataModels.requests.SkipEncounterGoldRequest): Response<SessionActionResponse>

    @POST("api/Session/NextTurn")
    suspend fun nextTurn(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/AdjustMonsterHp")
    suspend fun adjustMonsterHp(@Body request: AdjustMonsterHpRequest): Response<SessionActionResponse>

    @POST("api/Session/SetMonsterCondition")
    suspend fun setMonsterCondition(@Body request: SetMonsterConditionRequest): Response<SessionActionResponse>

    @POST("api/Session/EndCombat")
    suspend fun endCombat(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/MarkNoticesSeen")
    suspend fun markNoticesSeen(@Body request: MarkNoticesSeenRequest): Response<SessionActionResponse>
}
