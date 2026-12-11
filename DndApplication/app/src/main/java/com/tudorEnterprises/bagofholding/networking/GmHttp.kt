package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CopyNpcRequest
import com.tudorEnterprises.bagofholding.dataModels.GmActionResponse
import com.tudorEnterprises.bagofholding.dataModels.KnownNpc
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.MonsterAttack
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcRequest
import com.tudorEnterprises.bagofholding.dataModels.NpcSection
import com.tudorEnterprises.bagofholding.dataModels.SaveMonsterRequest
import com.tudorEnterprises.bagofholding.dataModels.SaveNpcRequest
import com.tudorEnterprises.bagofholding.dataModels.SetNpcSectionRevealedRequest
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpGmClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/** GM tools: NPCs and monsters. Actions return (id, null) on success, otherwise (0, a message to show). */
class GmHttp(val context: Context) {
    private val service = RetroFitHttpGmClient.create(context)
    private val userId get() = SecureStorage.getUserId(context).toInt()

    /** NPCs in all the GM's campaigns, or null if they couldn't be loaded. */
    suspend fun getNpcs(): List<Npc>? = load {
        val r = service.getNpcs(userId)
        if (r.isSuccessful && r.body()?.success == true) r.body()?.npcs.orEmpty() else null
    }

    /** The NPCs a campaign's party has met, or null. */
    suspend fun getKnownNpcs(campaignId: Int): List<KnownNpc>? = load {
        val r = service.getKnownNpcs(userId, campaignId)
        if (r.isSuccessful && r.body()?.success == true) r.body()?.npcs.orEmpty() else null
    }

    suspend fun getMonsters(): List<Monster>? = load {
        val r = service.getMonsters(userId)
        if (r.isSuccessful && r.body()?.success == true) r.body()?.monsters.orEmpty() else null
    }

    suspend fun saveNpc(npc: Npc, sections: List<NpcSection>, currentHp: Int?): Pair<Int, String?> = send {
        service.saveNpc(
            SaveNpcRequest(
                userId, npc.id, npc.campaignId, npc.name.trim(), npc.shownName?.trim()?.ifEmpty { null }, npc.role.orEmpty().trim(),
                npc.location.orEmpty().trim(), npc.faction.orEmpty().trim(), npc.status, npc.attitude, npc.statMonsterId, npc.maxHp, currentHp,
                npc.armorClass, npc.initiativeBonus, npc.description.orEmpty(), npc.notes.orEmpty(), sections,
            )
        )
    }

    suspend fun introduce(npcId: Int) = send { service.introduceNpc(NpcRequest(userId, npcId)) }.second
    suspend fun revealName(npcId: Int) = send { service.revealNpcName(NpcRequest(userId, npcId)) }.second
    suspend fun healToFull(npcId: Int) = send { service.healNpc(NpcRequest(userId, npcId)) }.second
    suspend fun setSectionRevealed(sectionId: Int, revealed: Boolean) = send { service.setNpcSectionRevealed(SetNpcSectionRevealedRequest(userId, sectionId, revealed)) }.second
    suspend fun copyNpc(npcId: Int, toCampaignId: Int) = send { service.copyNpc(CopyNpcRequest(userId, npcId, toCampaignId)) }.second
    suspend fun deleteNpc(npcId: Int) = send { service.deleteNpc(userId, npcId) }.second
    /** Moves an NPC kept in GM tools into a campaign: the same person, HP and secrets included. */
    suspend fun moveToCampaign(npcId: Int, campaignId: Int) = send { service.moveNpcToCampaign(com.tudorEnterprises.bagofholding.dataModels.MoveNpcToCampaignRequest(userId, npcId, campaignId)) }.second

    suspend fun saveMonster(m: Monster): Pair<Int, String?> = send {
        service.saveMonster(
            SaveMonsterRequest(
                userId, m.id, m.name.trim(), m.shownName?.trim()?.ifEmpty { null }, m.hp, m.hpDice?.trim()?.ifEmpty { null }, m.armorClass,
                m.initiativeBonus, m.cr?.trim()?.ifEmpty { null }, m.abilities.orEmpty(),
                m.attacks.orEmpty().filter { it.name.isNotBlank() }.map { MonsterAttack(it.name.trim(), it.toHit, it.damage.orEmpty().trim()) },
                srdKey = m.srdKey,
            )
        )
    }

    suspend fun deleteMonster(monsterId: Int) = send { service.deleteMonster(userId, monsterId) }.second

    private suspend fun <T> load(call: suspend () -> T?): T? = try {
        withContext(Dispatchers.IO) { call() }
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "GM tools load failed: $ex")
        null
    }

    private suspend fun send(call: suspend () -> Response<GmActionResponse>): Pair<Int, String?> = try {
        val response = withContext(Dispatchers.IO) { call() }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) body.id to null
        else 0 to ((try { Gson().fromJson(response.errorBody()?.string(), GmActionResponse::class.java)?.message } catch (ex: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: body?.message?.takeIf { it.isNotBlank() } ?: "That didn't work")
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "GM tools request failed: $ex")
        0 to "Couldn't reach the server"
    }
}
