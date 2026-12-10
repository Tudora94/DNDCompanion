package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.R
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataModels.requests.LoginRequest
import com.tudorEnterprises.bagofholding.networking.validateHttp
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpAuthClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.dialogs.LoadingDialog
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(navController: NavController) {
    val context = LocalContext.current

    MainLoginWindow(navController = navController, context = context)
}

@Composable
private fun MainLoginWindow(navController: NavController, context: Context) {

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var showDialog by remember { mutableStateOf(false) }
    var dialogMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }

    fun loginRequest(context: Context, showDialog: (Boolean, String?) -> Unit) {
        CoroutineScope(Dispatchers.Main).launch {
            showDialog(true, "Logging in...") // Show spinner
            SecureStorage.clearAll(context)
            try {
                val response = withContext(Dispatchers.IO) {
                    RetroFitHttpAuthClient.api.login(LoginRequest(username.trim(), password))
                }

                if (response.isSuccessful && response.body()?.success == true) {
                    val body = response.body()
                    body?.token?.let {
                        SecureStorage.saveToken(context, it)
                    }
                    body?.refreshToken?.let {
                        SecureStorage.saveRefreshToken(context, it)
                    }
                    body?.user?.let {
                        SecureStorage.saveUserId(context, it.toString())
                    }
                    SecureStorage.saveUsername(context, username.trim())
                    showDialog(false, response.body()?.message)

                    navController.navigate(Screen.DmOrPlayer.route)
                } else {
                    Log.d("login Request", "Login Failed: ${response.code()} - ${response.errorBody()?.string()}")
                    showDialog(false, response.body()?.message ?: "Unknown Error")
                }
            } catch (e: Exception) {
                showDialog(false, "Error: failed to connect $e")
            }
        }
    }

    fun showLoginDialog(loading: Boolean, message: String?) {
        showDialog = true
        isLoading = loading
        if (message != null) {
            dialogMessage = message
        }
    }

    //check for token here and navigate to DmOrPlayer if it exists
    LaunchedEffect(Unit) {
        if(checkValidToken(context)) {
            navController.navigate(Screen.DmOrPlayer.route)
        }
    }

    DndApplicationTheme {
        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(modifier = Modifier.height(32.dp))
                Image(
                    painter = painterResource(R.drawable.app_badge),
                    contentDescription = null,
                    modifier = Modifier.size(148.dp),
                )
                Text(
                    text = context.getString(R.string.app_name),
                    style = HeadingStyle.copy(fontSize = 30.sp, letterSpacing = 1.sp, color = AppColors.Gold),
                    textAlign = TextAlign.Center,
                )
                MutedText("Your table, in your pocket.")
                Spacer(modifier = Modifier.height(16.dp))

                AppTextField(value = username, onValueChange = { username = it }, label = "Username", labelAbove = true)
                AppTextField(value = password, onValueChange = { password = it }, label = "Password", password = true, labelAbove = true)
                Spacer(modifier = Modifier.height(4.dp))

                if (showDialog) {
                    LoadingDialog(isLoading, dialogMessage) { showDialog = false }
                }

                PrimaryButton("Log in", onClick = { loginRequest(context, ::showLoginDialog) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MutedText("New adventurer?")
                    TextButton(onClick = { navController.navigate(Screen.CreateUser.route) }) {
                        Text("Create an account", color = AppColors.GoldLight)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private suspend fun checkValidToken(context: Context): Boolean {
    val token = SecureStorage.getToken(context)
    val userId = SecureStorage.getUserId(context)

    if(token == null || userId == "0") {
        Log.d("LoginScreen", "No token or userId found, navigating to login")
        return false
    }

    try {
        //make http call to auth server to check if token is valid
        return withContext(Dispatchers.IO) {
            validateHttp(context).validateToken(userId)
        }
    } catch (e: Exception) {
        Log.e("LoginScreen", "Error navigating to DmOrPlayer: $e")
    }

    return false
}

@Preview
@Composable
private fun LoginPreview(){
    val navController = rememberNavController()
    val context = LocalContext.current
    MainLoginWindow(navController, context)
}
