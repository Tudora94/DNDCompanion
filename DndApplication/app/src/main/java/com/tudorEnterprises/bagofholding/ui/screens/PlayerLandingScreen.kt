package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.ui.components.SettingsButton
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.navigation.GetCharacterButtons
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlayerLandingScreen(navController: NavController) {
    val context = LocalContext.current
    val sql = CharacterSqlActivity(context)


    // Leaving a character behind: the player nav belongs to the character that was open.
    LaunchedEffect(Unit) { PlayerContext.clear() }

    DndApplicationTheme {

        val characters by sql.getAllCharacters()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(Unit) {
            while (true) {
                CharacterRefreshService(context, sql).fetchAndUpdateCharacter()
                delay(5000)
            }
        }

        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                ScreenHeader("Your characters", modifier = Modifier.padding(horizontal = 16.dp), actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) })
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (characters.isEmpty()) {
                        item { EmptyState("No characters yet. Create one to get started.") }
                    }
                    items(characters) { characterName ->
                        GetCharacterButtons(
                            characterName,
                            {
                                deleteCharacter(characterName, sql, context)
                            },
                            navController
                        )
                    }
                }
                // The creation wizard; it has a "Skip, just a name" option for the old quick path.
                PrimaryButton(
                    "Create a character",
                    onClick = { navController.navigate(Screen.CharacterWizard.route) },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

private fun deleteCharacter(characterNameData: CharacterNameData, sql: CharacterSqlActivity, context: Context) {
    CoroutineScope(Dispatchers.IO).launch {
        if (CharacterHttp(context).deleteCharacter(characterNameData.syncCharacterId))
        {
            sql.deleteCharacterById(characterNameData.syncCharacterId)
            Log.d("DMLandingScreen", "campaign to delete is: ${characterNameData.syncCharacterId}")
        }
    }
}

/** Creates a character with only a name (the wizard's "Skip, just a name"). */
fun createNameOnlyCharacter(
    characterName: String,
    context: Context,
    sql: CharacterSqlActivity
) {
    CoroutineScope(Dispatchers.IO).launch {

        val updateTime = Instant.now().epochSecond

        val syncCharacterId = CharacterHttp(context).newCharacter(
            characterName,
            updateTime
        )

        Log.i("character", "new character ID: $syncCharacterId")

        if (syncCharacterId != null) {
            sql.insertCharacterData(characterName, syncCharacterId, updateTime)
        }
    }
}


@Preview
@Composable
private fun GetScreen() {
    val navController = rememberNavController()
    PlayerLandingScreen(navController)
}