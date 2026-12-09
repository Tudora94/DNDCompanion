package com.tudorEnterprises.bagofholding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.ui.dialogs.AddOutcome
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryFilter
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryFilterChips
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryItemRow
import com.tudorEnterprises.bagofholding.ui.dialogs.NoLibraryMatches
import com.tudorEnterprises.bagofholding.ui.dialogs.filtered
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The GM's "From my library" rows (#234). The Add button used to fill the row, which left the item's name a width of
 * zero: the sheet looked empty, with an Add button in the middle of each very tall card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text measuring: in the default mode text is about 1 px per letter
@Config(sdk = [34], qualifiers = "w392dp-h848dp")
class LibrarySheetLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val items = listOf(
        LibraryItemResponse(1, "Ring of Protection", details = ItemDetails(category = 3, rarity = 3, attunement = true), usedIn = listOf("Lost Mine")),
        LibraryItemResponse(2, "Longsword +1", details = ItemDetails(category = 1, rarity = 2)),
        LibraryItemResponse(3, "Map of the Sunless Citadel", itemType = 2),
    )

    @Test
    fun eachItemShowsItsNameBesideACompactAddButton() {
        compose.setContent {
            Column(Modifier.width(352.dp)) {
                items.forEach { LibraryItemRow(it, adding = false, enabled = true, onAdd = {}) }
            }
        }

        // A Text is as wide as its words, so check it isn't squeezed: wider than a few letters and at most two lines
        // high. Squeezed to nothing, a name wraps one letter per line and is hundreds of dp tall.
        items.forEach {
            val bounds = compose.onNodeWithText(it.itemName).assertIsDisplayed().assertWidthIsAtLeast(60.dp).getBoundsInRoot()
            val height = bounds.bottom - bounds.top
            assertTrue("${it.itemName} is $height tall", height <= 60.dp)
        }
        compose.onNodeWithText("Used in Lost Mine").assertIsDisplayed()
        compose.onAllNodesWithText("Not in any campaign yet").assertCountEquals(2)

        // One Add per item, each narrower than half the row and to the right of its item's name.
        val adds = compose.onAllNodesWithText("Add").fetchSemanticsNodes()
        assertEquals(3, adds.size)
        val name = compose.onNodeWithText("Ring of Protection").getBoundsInRoot()
        val add = compose.onAllNodesWithText("Add")[0].getBoundsInRoot()
        val addWidth = add.right - add.left
        assertTrue("Add is $addWidth wide", addWidth < 176.dp)
        assertTrue("Add starts at ${add.left}, the name ends at ${name.right}", add.left >= name.right)
        // A card is one row high, not stretched by text wrapped one letter per line.
        assertTrue("Add's card is too tall", add.top < 120.dp)
    }

    @Test
    fun addingShowsOnTheButton() {
        compose.setContent { LibraryItemRow(items[0], adding = true, enabled = false, onAdd = {}) }
        compose.onNodeWithText("Adding…").assertIsDisplayed()
    }

    @Test
    fun chipsNarrowTheListAndClearFiltersBringsItBack() {
        compose.setContent {
            var filter by remember { mutableStateOf(LibraryFilter()) }
            Column(Modifier.width(352.dp)) {
                LibraryFilterChips(filter, onChange = { filter = it })
                val shown = items.filtered(filter)
                if (shown.isEmpty()) NoLibraryMatches(filter, onClear = { filter = filter.clearedChips() })
                shown.forEach { LibraryItemRow(it, adding = false, enabled = true, onAdd = {}) }
            }
        }
        compose.onAllNodesWithText("All").assertCountEquals(3)
        compose.onAllNodesWithText("Add").assertCountEquals(3)

        compose.onNodeWithText("Wondrous").performClick()
        compose.onNodeWithText("Ring of Protection").assertIsDisplayed()
        compose.onAllNodesWithText("Longsword +1").assertCountEquals(0)
        compose.onAllNodesWithText("Add").assertCountEquals(1)

        compose.onNodeWithText("Armour").performClick()
        compose.onAllNodesWithText("Add").assertCountEquals(0)
        compose.onNodeWithText("No library items match these filters.").assertIsDisplayed()

        compose.onNodeWithText("Clear filters").performClick()
        compose.onAllNodesWithText("Add").assertCountEquals(3)
    }

    @Test
    fun anAddShowsItsResultOnItsOwnRow() {
        compose.setContent {
            Column(Modifier.width(352.dp)) {
                LibraryItemRow(items[0], adding = false, enabled = true, outcome = AddOutcome(true, "Added to this campaign.")) {}
                LibraryItemRow(items[1], adding = false, enabled = true, outcome = AddOutcome(false, "Couldn't reach the server")) {}
                LibraryItemRow(items[2], adding = false, enabled = true) {}
            }
        }
        compose.onNodeWithText("Added to this campaign.").assertIsDisplayed()
        compose.onNodeWithText("Add another").assertIsDisplayed()
        compose.onNodeWithText("Couldn't reach the server").assertIsDisplayed()
        // The failed row and the untouched row both still offer a plain Add.
        compose.onAllNodesWithText("Add").assertCountEquals(2)
    }
}
