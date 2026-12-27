package com.lifepilot.feature.finance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasTestTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.finance.MoneyEntryError
import com.lifepilot.domain.finance.MonthReport
import com.lifepilot.domain.finance.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class MoneyScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26)
    private val food = MoneyCategory(1, "Food", EntryType.EXPENSE, monthlyBudget = 1_000_000, position = 0)
    private val salary = MoneyCategory(2, "Salary", EntryType.INCOME, monthlyBudget = null, position = 0)

    private fun entry(id: Long, type: EntryType, amount: Long, category: Long?, note: String = "") =
        MoneyEntry(id, type, amount, category, note, today, Instant.EPOCH)

    private fun ready(entries: List<MoneyEntry>): MoneyUiState.Ready {
        val categories = listOf(food, salary)
        return MoneyUiState.Ready("LKR", today, MonthReport.from(YearMonth.from(today), entries, categories, today), entries, categories.associateBy { it.id })
    }

    private fun overview(state: MoneyUiState, onStart: (String) -> Unit = {}, onOpenEntry: (Long) -> Unit = {}) {
        compose.setContent {
            LifePilotTheme {
                MoneyContent(
                    state = state, onBack = {}, onStart = onStart, onChangeCurrency = {}, onShowMonth = {},
                    onOpenEntry = onOpenEntry, onAddEntry = { _, _ -> }, onOpenCategories = {}, onOpenSavings = {},
                )
            }
        }
    }

    @Test
    fun firstRunAsksForTheCurrency() {
        var started: String? = null
        overview(MoneyUiState.NeedsCurrency, onStart = { started = it })
        compose.onNodeWithText("Pick your currency").assertIsDisplayed()
        compose.onNodeWithTag("currency_LKR").performScrollTo().performClick()
        compose.onNodeWithTag("money_start").performClick()
        assertEquals("LKR", started)
    }

    @Test
    fun overviewShowsTotalsOverBudgetAndEntries() {
        var opened = -1L
        overview(
            ready(listOf(entry(5, EntryType.EXPENSE, 1_250_000, 1, "Groceries"), entry(6, EntryType.INCOME, 9_000_000, 2))),
            onOpenEntry = { opened = it },
        )
        compose.onNodeWithTag("money_spent").assertTextContains("12,500", substring = true)
        compose.onNodeWithTag("money_income").assertTextContains("90,000", substring = true)
        compose.onNodeWithTag("money_left").assertTextContains("77,500", substring = true)
        compose.onNodeWithText("Food is over its budget", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("money_list").performScrollToNode(hasTestTag("money_entry_5"))
        compose.onNodeWithText("Groceries").performClick()
        assertEquals(5L, opened)
    }

    @Test
    fun emptyMonthInvitesAnEntry() {
        overview(ready(emptyList()))
        compose.onNodeWithText("Nothing this month").assertIsDisplayed()
        compose.onNodeWithTag("money_next_month").assertExists()
    }

    @Test
    fun editorShowsOnlyCategoriesOfTheTypeAndAmountErrors() {
        val form = EntryForm(income = false, amountText = "", epochDay = today.toEpochDay())
        compose.setContent {
            LifePilotTheme {
                EntryEditorContent(
                    state = EntryEditorUiState(loading = false, currency = "LKR", form = form, original = form, errors = listOf(MoneyEntryError.NO_AMOUNT)),
                    categories = listOf(food, salary), today = today, onEdit = {}, onSave = {}, onDelete = {}, onClose = {},
                )
            }
        }
        compose.onNodeWithText("Enter an amount above zero").assertIsDisplayed()
        compose.onNodeWithTag("money_entry_category_1").assertIsDisplayed()
        compose.onNodeWithTag("money_entry_category_2").assertDoesNotExist()
        compose.onNodeWithText("Today").assertIsDisplayed()
    }

    @Test
    fun takingOutMoreThanSavedIsRefused() {
        var moved: Long? = null
        val goal = SavingsGoal(3, "Laptop", target = 25_000_000, saved = 1_000_000, deadline = null, createdAt = Instant.EPOCH)
        compose.setContent {
            LifePilotTheme {
                SavingsContent(
                    SavingsUiState("LKR", today, listOf(goal)), onBack = {}, onAdd = { _, _, _ -> }, onUpdate = { _, _, _, _ -> },
                    onDelete = {}, onMove = { _, amount, takeOut -> if (takeOut) moved = amount },
                )
            }
        }
        compose.onNodeWithText("4%").assertIsDisplayed()
        compose.onNodeWithTag("savings_take_out_3").performClick()
        compose.onNodeWithTag("savings_amount").performTextInput("20000")
        compose.onNodeWithTag("savings_amount_save").performClick()
        compose.onNodeWithText("You can take out at most", substring = true).assertIsDisplayed()
        assertTrue(moved == null)
    }
}

