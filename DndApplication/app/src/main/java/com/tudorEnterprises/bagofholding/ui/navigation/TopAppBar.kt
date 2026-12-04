package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.R
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

/** Top bar colours: the plum background, a gold title and light icons (#170). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun appTopBarColors(): TopAppBarColors = TopAppBarDefaults.centerAlignedTopAppBarColors(
    containerColor = AppColors.Background,
    titleContentColor = AppColors.Gold,
    navigationIconContentColor = AppColors.Text,
    actionIconContentColor = AppColors.Text,
)

/** The app's name in the top bar, in gold Cinzel capitals. */
@Composable
fun AppBarTitle() {
    Text(
        LocalContext.current.getString(R.string.app_name).uppercase(),
        style = HeadingStyle.copy(fontSize = 20.sp, letterSpacing = 2.sp, color = AppColors.Gold),
    )
}

/** The top bar for screens before signing in. */
@Composable
@Preview
@OptIn(ExperimentalMaterial3Api::class)
fun GetAppBarTop() {
    DndApplicationTheme {
        CenterAlignedTopAppBar(
            colors = appTopBarColors(),
            title = { AppBarTitle() },
        )
    }
}
