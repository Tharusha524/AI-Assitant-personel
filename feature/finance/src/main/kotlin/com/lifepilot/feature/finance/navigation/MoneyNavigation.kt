package com.lifepilot.feature.finance.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.finance.CategoriesScreen
import com.lifepilot.feature.finance.EntryEditorScreen
import com.lifepilot.feature.finance.MoneyScreen
import com.lifepilot.feature.finance.SavingsScreen
import kotlinx.serialization.Serializable

@Serializable
data object MoneyRoute

/** [entryId] 0 adds a new entry: an income one when [income], else an expense, dated [epochDay] if given. */
@Serializable
data class MoneyEntryRoute(val entryId: Long = 0L, val income: Boolean = false, val epochDay: Long? = null)

@Serializable
data object MoneyCategoriesRoute

@Serializable
data object SavingsRoute

fun NavController.navigateToMoney() = navigate(MoneyRoute) { launchSingleTop = true }

/** The Money screens own their links to each other; the app only gives "back". */
fun NavGraphBuilder.moneyScreens(navController: NavController) {
    val back: () -> Unit = { navController.popBackStack() }
    composable<MoneyRoute> {
        MoneyScreen(
            onBack = back,
            onOpenEntry = { navController.navigate(MoneyEntryRoute(it)) },
            onAddEntry = { income, day -> navController.navigate(MoneyEntryRoute(income = income, epochDay = day)) },
            onOpenCategories = { navController.navigate(MoneyCategoriesRoute) { launchSingleTop = true } },
            onOpenSavings = { navController.navigate(SavingsRoute) { launchSingleTop = true } },
        )
    }
    composable<MoneyEntryRoute> { EntryEditorScreen(onClose = back) }
    composable<MoneyCategoriesRoute> { CategoriesScreen(onBack = back) }
    composable<SavingsRoute> { SavingsScreen(onBack = back) }
}
