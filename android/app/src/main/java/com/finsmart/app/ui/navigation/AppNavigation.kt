package com.finsmart.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finsmart.app.ui.screens.*
import com.finsmart.app.ui.viewmodel.AuthViewModel
import com.finsmart.app.ui.viewmodel.DashboardViewModel

sealed class Screen(val route: String, val label: String) {
    object Dashboard : Screen("dashboard", "Главная")
    object Transactions : Screen("transactions", "Операции")
    object Offers : Screen("offers", "Скидки")
    object Profile : Screen("profile", "Профиль")
    object Goals : Screen("goals", "Цели")
}

val items = listOf(
    Screen.Dashboard,
    Screen.Transactions,
    Screen.Offers,
    Screen.Goals, Screen.Profile
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinSmartApp() {
    val authViewModel: AuthViewModel = viewModel()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()

    if (isLoggedIn == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (isLoggedIn == false) {
        AuthScreen(authViewModel)
    } else {
        AppMainScreen(authViewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppMainScreen(authViewModel: AuthViewModel) {
    val navController = rememberNavController()
    var revision by remember { mutableIntStateOf(0) }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Состояние для фильтрации скидок
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var historyMonth by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTransactionFilter by rememberSaveable { mutableStateOf(TransactionFilter.All) }

    val offerSetup by authViewModel.offerSetup.collectAsState()
    if (offerSetup) {
        AlertDialog(onDismissRequest = { authViewModel.offerSetup.value = false },
            title = { Text("Настроить план накоплений?") },
            text = { Text("Можно указать доходы и расходы сейчас или позже в профиле.") },
            confirmButton = { TextButton({ authViewModel.offerSetup.value = false; navController.navigate(Screen.Profile.route) }) { Text("Заполнить") } },
            dismissButton = { TextButton({ authViewModel.offerSetup.value = false }) { Text("Пропустить") } })
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                items.forEach { screen ->
                    NavigationBarItem(
                        icon = {
                            when (screen) {
                                Screen.Dashboard -> Icon(Icons.Filled.Home, contentDescription = null)
                                Screen.Transactions -> Icon(Icons.Filled.List, contentDescription = null)
                                Screen.Offers -> Icon(Icons.Filled.LocalOffer, contentDescription = null)
                                Screen.Profile -> Icon(Icons.Filled.Person, contentDescription = null)
                                Screen.Goals -> Icon(Icons.Filled.Star, contentDescription = null)
                            }
                        },
                        label = { Text(screen.label) },
                        selected = currentRoute == screen.route,
                        onClick = {
                            // СБРОС ФИЛЬТРА: если нажали на вкладку Скидки вручную, показываем все
                            if (screen == Screen.Offers) {
                                selectedCategory = null
                            }
                            if (screen == Screen.Transactions) {
                                historyMonth = null
                                selectedTransactionFilter = TransactionFilter.All
                            }
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Dashboard.route) {
                val dashboardViewModel: DashboardViewModel = viewModel()
                LaunchedEffect(revision) { if (revision > 0) dashboardViewModel.refresh() }
                DashboardScreen(
                    onNavigateToOffers = { category ->
                        selectedCategory = category
                        navController.navigate(Screen.Offers.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToTransactions = { filter, month ->
                        historyMonth = month
                        selectedTransactionFilter = filter
                        navController.navigate(Screen.Transactions.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToGoals = {
                        navController.navigate(Screen.Goals.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    viewModel = dashboardViewModel
                )
            }
            composable(Screen.Transactions.route) {
                TransactionsScreen(
                    onImportCompleted = { revision++ },
                    filter = selectedTransactionFilter,
                    month = historyMonth,
                    onMonthChanged = { historyMonth = it },
                    onFilterChanged = { filter ->
                        selectedTransactionFilter = filter
                    }
                )
            }

            composable(Screen.Offers.route) {
                OffersScreen(category = selectedCategory)
            }

            composable(Screen.Profile.route) {
                val busy by authViewModel.isLoading.collectAsState()
                Column(Modifier.fillMaxSize().padding(20.dp)) {
                    Text("Профиль", style = MaterialTheme.typography.headlineMedium)
                    Text(authViewModel.email ?: "Текущая учётная запись")
                    Button(onClick = authViewModel::logout, enabled = !busy) { Text("Выйти из аккаунта") }
                    BudgetForm()
                }
            }

            composable(Screen.Goals.route) {
                GoalsScreen(onBudget = {
                    navController.navigate(Screen.Profile.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                })
            }
        }
    }
}
