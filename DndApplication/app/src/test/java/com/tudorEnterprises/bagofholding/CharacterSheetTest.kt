package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataStorage.tables.toData
import com.tudorEnterprises.bagofholding.dataStorage.tables.toSheet
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.ui.screens.withHpChange
import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterSheetTest {

    @Test
    fun abilityModifiersRoundDown() {
        val expected = mapOf(1 to -5, 8 to -1, 9 to -1, 10 to 0, 11 to 0, 12 to 1, 15 to 2, 17 to 3, 20 to 5, 30 to 10)
        expected.forEach { (score, modifier) -> assertEquals("score $score", modifier, CharacterMath.abilityModifier(score)) }
    }

    @Test
    fun proficiencyBonusFollowsLevelBands() {
        val expected = mapOf(1 to 2, 4 to 2, 5 to 3, 8 to 3, 9 to 4, 12 to 4, 13 to 5, 16 to 5, 17 to 6, 20 to 6)
        expected.forEach { (level, bonus) -> assertEquals("level $level", bonus, CharacterMath.proficiencyBonus(level)) }
    }

    @Test
    fun modifiersFormatWithSign() {
        assertEquals("+3", CharacterMath.formatModifier(3))
        assertEquals("+0", CharacterMath.formatModifier(0))
        assertEquals("-1", CharacterMath.formatModifier(-1))
    }

    @Test
    fun hpChangesClampAndUseTempHpFirst() {
        val sheet = CharacterSheet(maxHp = 20, currentHp = 12, tempHp = 3)
        assertEquals(20, sheet.withHpChange(50).currentHp)          // healing stops at max
        assertEquals(0, sheet.copy(tempHp = 0).withHpChange(-50).currentHp) // damage stops at 0
        val hit = sheet.withHpChange(-5)                             // 3 from temp, 2 from HP
        assertEquals(0, hit.tempHp)
        assertEquals(10, hit.currentHp)
        val small = sheet.withHpChange(-1)                           // all from temp
        assertEquals(2, small.tempHp)
        assertEquals(12, small.currentHp)
        assertEquals(25, CharacterSheet(maxHp = 0, currentHp = 20).withHpChange(5).currentHp) // no max set: no ceiling
    }

    @Test
    fun sheetSurvivesLocalCacheRoundTrip() {
        val sheet = CharacterSheet(characterId = 4, className = "Bard", level = 3, conditions = listOf("Prone"), notes = "hi", updateTime = 99, exists = true)
        assertEquals(sheet, sheet.toData().toSheet())
    }
}
