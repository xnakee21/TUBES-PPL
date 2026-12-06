package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VerifyScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueBg
import com.example.ui.theme.SurfaceLightBg
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextTertiary
import com.example.ui.viewmodel.SignatureViewModel

import com.example.ui.screens.BatchVerifyScreen
import com.example.ui.screens.BiometricEvaluationScreen
import com.example.ui.screens.SignaturePracticeScreen
import com.example.ui.viewmodel.EvaluationViewModel

enum class AppScreen {
    HOME,
    VERIFY,
    RESULT,
    HISTORY,
    SETTINGS,
    BATCH_VERIFY,
    PRACTICE,
    BIOMETRIC_EVALUATION
}

data class NavItem(
    val screen: AppScreen,
    val title: String,
    val icon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val signatureViewModel: SignatureViewModel by viewModels()
    private val evaluationViewModel: EvaluationViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                SignatureApp(
                    viewModel = signatureViewModel,
                    evaluationViewModel = evaluationViewModel
                )
            }
        }
    }
}

@Composable
fun SignatureApp(
    viewModel: SignatureViewModel,
    evaluationViewModel: EvaluationViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    var previousScreen by remember { mutableStateOf(AppScreen.HOME) }

    fun navigateTo(screen: AppScreen) {
        previousScreen = currentScreen
        currentScreen = screen
    }

    if (showSplash) {
        SplashScreen(
            onAnimationFinished = { showSplash = false }
        )
    } else {
        // BackHandler support
        BackHandler(enabled = currentScreen != AppScreen.HOME) {
            currentScreen = when (currentScreen) {
                AppScreen.RESULT -> AppScreen.VERIFY
                AppScreen.BATCH_VERIFY -> AppScreen.HOME
                AppScreen.PRACTICE -> AppScreen.HOME
                AppScreen.BIOMETRIC_EVALUATION -> AppScreen.SETTINGS
                AppScreen.SETTINGS -> previousScreen
                else -> AppScreen.HOME
            }
        }

        val navItems = listOf(
            NavItem(AppScreen.HOME, "Beranda", Icons.Default.Home, "nav_home"),
            NavItem(AppScreen.VERIFY, "Verifikasi", Icons.Default.VerifiedUser, "nav_verify"),
            NavItem(AppScreen.HISTORY, "Riwayat", Icons.Default.History, "nav_history"),
            NavItem(AppScreen.SETTINGS, "Pengaturan", Icons.Default.Settings, "nav_settings")
        )

        val showBottomBar = currentScreen in listOf(
            AppScreen.HOME,
            AppScreen.VERIFY,
            AppScreen.HISTORY,
            AppScreen.SETTINGS
        )

        Scaffold(
            modifier = Modifier
                .fillMaxSize(),
            containerColor = SurfaceLightBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showBottomBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        NavigationBar(
                            containerColor = SurfaceLightCard,
                            contentColor = TextPrimary,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x1A0F172A), spotColor = Color(0x140F172A))
                                .clip(RoundedCornerShape(24.dp))
                                .border(1.dp, SurfaceLightBorder, RoundedCornerShape(24.dp))
                                .testTag("main_navigation_bar")
                        ) {
                            navItems.forEach { item ->
                                val selected = currentScreen == item.screen
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.screen) },
                                    icon = {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.title,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.title,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PrimaryBlue,
                                        selectedTextColor = PrimaryBlue,
                                        indicatorColor = PrimaryBlueBg,
                                        unselectedIconColor = TextTertiary,
                                        unselectedTextColor = TextTertiary
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Crossfade(
                targetState = currentScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    ),
                label = "screen_transition"
            ) { screen ->
                when (screen) {
                    AppScreen.HOME -> {
                        HomeScreen(
                            viewModel = viewModel,
                            onNavigateToVerify = { navigateTo(AppScreen.VERIFY) },
                            onNavigateToHistory = { navigateTo(AppScreen.HISTORY) },
                            onNavigateToSettings = { navigateTo(AppScreen.SETTINGS) },
                            onNavigateToBatchVerify = { navigateTo(AppScreen.BATCH_VERIFY) },
                            onNavigateToPractice = { navigateTo(AppScreen.PRACTICE) },
                            onReplaySplash = { showSplash = true },
                            onSelectRecord = { _ ->
                                navigateTo(AppScreen.HISTORY)
                            }
                        )
                    }

                    AppScreen.VERIFY -> {
                        VerifyScreen(
                            viewModel = viewModel,
                            onVerificationCompleted = {
                                navigateTo(AppScreen.RESULT)
                            }
                        )
                    }

                    AppScreen.RESULT -> {
                        ResultScreen(
                            viewModel = viewModel,
                            onBackToHome = {
                                viewModel.resetVerification()
                                navigateTo(AppScreen.HOME)
                            },
                            onVerifyAnother = {
                                viewModel.resetVerification()
                                navigateTo(AppScreen.VERIFY)
                            }
                        )
                    }

                    AppScreen.HISTORY -> {
                        HistoryScreen(viewModel = viewModel)
                    }

                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = {
                                navigateTo(previousScreen)
                            },
                            onReplaySplash = { showSplash = true },
                            onNavigateToEvaluation = {
                                navigateTo(AppScreen.BIOMETRIC_EVALUATION)
                            }
                        )
                    }

                    AppScreen.BATCH_VERIFY -> {
                        BatchVerifyScreen(
                            viewModel = viewModel,
                            onBack = {
                                navigateTo(AppScreen.HOME)
                            }
                        )
                    }

                    AppScreen.PRACTICE -> {
                        SignaturePracticeScreen(
                            viewModel = viewModel,
                            onBack = {
                                navigateTo(AppScreen.HOME)
                            }
                        )
                    }

                    AppScreen.BIOMETRIC_EVALUATION -> {
                        BiometricEvaluationScreen(
                            viewModel = evaluationViewModel,
                            onBack = {
                                navigateTo(AppScreen.SETTINGS)
                            }
                        )
                    }
                }
            }
        }
    }
}
