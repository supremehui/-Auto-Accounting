package com.autoaccounting.supreme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.ui.layouts.ExtractHome
import com.autoaccounting.supreme.ui.layouts.MarketScreen
import com.autoaccounting.supreme.ui.layouts.SettingsScreen
import com.autoaccounting.supreme.ui.theme.AutoAccountingTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // DatabaseProvider.init 内部已有判断，直接调用是安全的
        DatabaseProvider.init(applicationContext)
        setContent {
            AutoAccountingTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainAppStructure()
                }
            }
        }
    }
}

@Composable
fun MainAppStructure() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isDark = isSystemInDarkTheme()

    // 定义 Tab 顺序，用于计算滑动方向
    val tabOrder = listOf("home", "stats", "settings")
    val currentTabIndex = tabOrder.indexOf(currentRoute ?: "home")

    val appBackgroundColor = if (isDark) Color(0xFF121212) else Color(0xFFF4F6F9)

    Scaffold(
        containerColor = appBackgroundColor,
        bottomBar = {
            NavigationBar(
                containerColor = if (isDark) Color(0xFF1E1E1E) else Color.White,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                    label = { Text("记录") },
                    selected = currentRoute == "home",
                    onClick = {
                        navController.navigate("home") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Rounded.Store, contentDescription = null) },
                    label = { Text("统计") },
                    selected = currentRoute == "stats",
                    onClick = {
                        navController.navigate("stats") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("设置") },
                    selected = currentRoute == "settings",
                    onClick = {
                        navController.navigate("settings") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(innerPadding),
            // 【核心优化】智能滑动动画：根据 Tab 索引决定左右滑动方向
            enterTransition = {
                val initialIndex = tabOrder.indexOf(initialState.destination.route)
                val targetIndex = tabOrder.indexOf(targetState.destination.route)
                if (targetIndex > initialIndex) {
                    slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) + fadeIn(animationSpec = tween(300))
                } else {
                    slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(300)) + fadeIn(animationSpec = tween(300))
                }
            },
            exitTransition = {
                val initialIndex = tabOrder.indexOf(initialState.destination.route)
                val targetIndex = tabOrder.indexOf(targetState.destination.route)
                if (targetIndex > initialIndex) {
                    slideOutHorizontally(targetOffsetX = { -it / 2 }, animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
                } else {
                    slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
                }
            }
        ) {
            composable("home") { ExtractHome() }
            composable("stats") { MarketScreen() }
            composable("settings") { SettingsScreen() }
        }
    }
}