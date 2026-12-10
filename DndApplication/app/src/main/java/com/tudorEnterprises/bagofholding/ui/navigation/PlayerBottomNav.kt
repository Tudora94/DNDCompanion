package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.constants.diceRoute
import com.tudorEnterprises.bagofholding.constants.liveSessionPlayerRoute
import com.tudorEnterprises.bagofholding.constants.playerCombatRoute
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.objects.playerTabsFor
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import kotlinx.coroutines.delay

/** How often the bar checks whether the GM has started a session or a fight, on screens that don't already. */
private const val TABLE_CHECK_MS = 5000L

/**
 * The player's bottom bar: Table, Sheet, Dice, Combat and Journal, the same in and out of a session (#241). Outside a
 * session the Table icon is dimmed and opens a "No live session right now" page. Combat gets a dot while a fight is on. Shows nothing when the screen
 * isn't about the character the player opened or their campaign. Pass the character or the campaign this screen is
 * about. Screens that poll the live session themselves pass [watchTable] = false and report what they see to
 * [PlayerContext.tableSeen].
 */
@Composable
fun PlayerBottomNav(
    navController: NavController,
    selected: PlayerTab,
    characterId: Int? = null,
    campaignId: Int? = null,
    watchTable: Boolean = true,
) {
    val seat = PlayerContext.seat
    val table = PlayerContext.table
    val tabs = playerTabsFor(seat, characterId, campaignId)
    if (seat == null || tabs.isEmpty()) return
    val seatCampaignId = seat.campaignId ?: return
    val context = LocalContext.current

    if (watchTable) {
        LaunchedEffect(seatCampaignId) {
            val http = SessionHttp(context)
            while (true) {
                http.getLiveSession(seatCampaignId)?.let { live ->
                    PlayerContext.tableSeen(TableStatus(sessionLive = live.session != null, fighting = live.session != null && live.encounter != null))
                }
                delay(TABLE_CHECK_MS)
            }
        }
    }

    Column(Modifier.fillMaxWidth().background(AppColors.Field).navigationBarsPadding()) {
        HorizontalDivider(color = AppColors.Border, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            tabs.forEach { tab ->
                val on = tab == selected
                val idle = tab == PlayerTab.Table && !table.sessionLive && !on
                val tint = when {
                    on -> AppColors.GoldLight
                    idle -> AppColors.Dim
                    else -> AppColors.Muted
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { this.selected = on }
                        .clickable(role = Role.Tab) {
                            if (on) return@clickable
                            val route = when (tab) {
                                PlayerTab.Table -> liveSessionPlayerRoute(seatCampaignId, seat.characterId)
                                PlayerTab.Sheet -> characterSheetRoute(seat.characterId, seat.characterName, canEdit = true)
                                PlayerTab.Dice -> diceRoute(seat.characterId, seat.characterName)
                                PlayerTab.Combat -> playerCombatRoute(seatCampaignId, seat.characterId)
                                PlayerTab.Journal -> campaignJournalRoute(seatCampaignId, seat.campaignName.orEmpty())
                            }
                            navController.navigate(route) {
                                // Tabs replace each other above Your characters, so Back goes to the list.
                                popUpTo(Screen.PlayerLanding.route)
                                launchSingleTop = true
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            when (tab) {
                                PlayerTab.Table -> CanvasIcons.TableTop
                                PlayerTab.Sheet -> CanvasIcons.Sheet
                                PlayerTab.Dice -> CanvasIcons.Dice
                                PlayerTab.Combat -> CanvasIcons.Sword
                                PlayerTab.Journal -> CanvasIcons.Journal
                            },
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        if (tab == PlayerTab.Combat && table.fighting && !on) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(8.dp).clip(CircleShape).background(AppColors.Hurt))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(tab.label, color = tint, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
