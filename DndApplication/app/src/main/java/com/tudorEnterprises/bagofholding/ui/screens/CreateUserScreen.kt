package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateUserRequest
import com.tudorEnterprises.bagofholding.objects.RegistrationValidation
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpAuthClient
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CreateUserScreen(navController: NavController) {

    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var showDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var responseMessage by remember { mutableStateOf("") }
    var isSuccess by remember { mutableStateOf(false) }

    fun registerUserRequest() {

        // Blank or malformed usernames never reach the server (#248), which checks the same rules.
        val problem = RegistrationValidation.problem(username, email, password, confirmPassword)
        if (problem != null) {
            Log.d("CreateUserScreen", "Form refused: $problem")
            responseMessage = problem
            isSuccess = false
            showDialog = true
            return
        }

        showDialog = true
        isLoading = true
        responseMessage = ""

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetroFitHttpAuthClient.api.register(
                    CreateUserRequest(
                        email.trim(),
                        RegistrationValidation.normalizeUsername(username),
                        password,
                        confirmPassword
                    )
                )

                withContext(Dispatchers.Main) {
                    isLoading = false
                    if(response.isSuccessful) {
                        if (response.body()?.success == true) {
                            responseMessage = "Registration successful!"
                            isSuccess = true
                        } else {
                            responseMessage = "Register Failed: ${
                                response.body()?.message
                            }"
                            isSuccess = false
                        }
                    } else {
                        responseMessage = "Register Failed: ${response.code()} - ${
                            response.errorBody()?.string()
                        }"
                        isSuccess = false
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLoading = false
                    responseMessage = "Error: ${e.message}"
                    isSuccess = false
                }
            }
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ScreenHeader("Create an account", onBack = { navController.navigateUp() })
                AppTextField(value = username, onValueChange = { username = it }, label = "Username", labelAbove = true)
                AppTextField(value = email, onValueChange = { email = it }, label = "Email", keyboardType = KeyboardType.Email, labelAbove = true)
                AppTextField(value = password, onValueChange = { password = it }, label = "Password", password = true, labelAbove = true)
                AppTextField(value = confirmPassword, onValueChange = { confirmPassword = it }, label = "Confirm password", password = true, labelAbove = true)
                Spacer(modifier = Modifier.height(4.dp))
                PrimaryButton("Create account", onClick = { registerUserRequest() })
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {
                TextButton(onClick = {
                    showDialog = false
                    if (isSuccess) {
                        navController.popBackStack() // Navigate back on success
                    }
                }) {
                    Text(if (isSuccess) "Log in" else "OK")
                }
            },
            title = { Text("Create an account") },
            text = {
                if (isLoading) {
                    CircularProgressIndicator()
                } else {
                    Text(responseMessage)
                }
            }
        )
    }
}

@Preview
@Composable
private fun ViewCreateUserScreen() {
    val navController = rememberNavController()
    CreateUserScreen(navController)
}