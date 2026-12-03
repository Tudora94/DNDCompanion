package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.HpBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveSessionLogicTest {

    @Test
    fun hpFractionClampsAndTreatsNoMaxAsFull() {
        assertEquals(0.5f, LiveSessionLogic.hpFraction(10, 20), 0.001f)
        assertEquals(0f, LiveSessionLogic.hpFraction(-3, 20), 0.001f)
        assertEquals(1f, LiveSessionLogic.hpFraction(25, 20), 0.001f)
        assertEquals(1f, LiveSessionLogic.hpFraction(7, 0), 0.001f)
    }

    @Test
    fun hpBands() {
        assertEquals(HpBand.HEALTHY, LiveSessionLogic.hpBand(11, 20))
        assertEquals(HpBand.HURT, LiveSessionLogic.hpBand(10, 20))
        assertEquals(HpBand.HURT, LiveSessionLogic.hpBand(6, 20))
        assertEquals(HpBand.CRITICAL, LiveSessionLogic.hpBand(5, 20))
        assertEquals(HpBand.CRITICAL, LiveSessionLogic.hpBand(0, 20))
    }

    @Test
    fun hpTextShowsTempOnlyWhenPresent() {
        assertEquals("HP 12/20", LiveSessionLogic.hpText(12, 20, 0))
        assertEquals("HP 12/20 (+3)", LiveSessionLogic.hpText(12, 20, 3))
    }

    @Test
    fun typedAmounts() {
        assertEquals(13, LiveSessionLogic.parseAmount("13"))
        assertEquals(13, LiveSessionLogic.parseAmount(" 13 "))
        assertNull(LiveSessionLogic.parseAmount(""))
        assertNull(LiveSessionLogic.parseAmount("0"))
        assertNull(LiveSessionLogic.parseAmount("abc"))
        assertNull(LiveSessionLogic.parseAmount("10000"))
    }

    @Test
    fun lootLabelMentionsSecretsForTheDm() {
        assertEquals("Item", LiveSessionLogic.lootLabel(0, 0))
        assertEquals("Quest item · 1 secret section", LiveSessionLogic.lootLabel(1, 1))
        assertEquals("Handout · 2 secret sections", LiveSessionLogic.lootLabel(2, 2))
    }

    @Test
    fun parsesTheServersLiveStateJson() {
        // Shape copied from a real GetLiveSession response in the server tests.
        val json = """{"success":true,"message":"live session","session":{"id":1,"campaignId":1,"campaignName":"Camp","sessionNumber":1,"status":1,"startedTime":1,"updateTime":2},
            "isDm":false,"attendees":[{"characterId":1,"ownerUserId":2,"name":"Svalbard","className":"Bard","level":3,"currentHp":18,"maxHp":20,"tempHp":0,"armorClass":14,
            "conditions":["Prone"],"items":[{"id":5,"name":"Amulet of Whispers","itemType":1,"sectionCount":0}]}],"events":[],"loot":[],
            "notices":[{"id":1,"characterId":1,"title":"You received: Amulet of Whispers","body":"Quest item"}]}"""
        val state = Gson().fromJson(json, LiveSessionState::class.java)
        assertEquals(1, state.session?.sessionNumber)
        assertEquals(listOf("Prone"), state.attendees!![0].conditions)
        assertEquals("Amulet of Whispers", state.attendees!![0].items!![0].name)
        assertEquals("Quest item", state.notices!![0].body)
    }

    @Test
    fun noLiveSessionParsesToNullSession() {
        val state = Gson().fromJson("""{"success":true,"message":"no live session","session":null,"isDm":true,"attendees":[],"events":[],"loot":[],"notices":[]}""", LiveSessionState::class.java)
        assertNull(state.session)
    }
}
