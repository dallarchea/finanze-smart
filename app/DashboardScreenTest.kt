package com.appgestionesoldi

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.ui.theme.AppGestioneSoldiTheme
import io.mockk.mockk
import io.mockk.verify
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class DashboardScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val mockViewModel: FinanceViewModel = mockk(relaxed = true, relaxUnitFun = true)

    @Test
    fun dashboardScreen_whenNoTransactions_showsEmptyState() {
        // Arrange
        composeTestRule.setContent {
            AppGestioneSoldiTheme {
                DashboardScreen(
                    viewModel = mockViewModel,
                    cycle = FinanceCycle(salaryDay = 27),
                    periodOffset = 0,
                    currentPeriodTransactions = emptyList(),
                    categories = emptyList()
                )
            }
        }

        // Assert
        composeTestRule.onNodeWithText("Budget Residuo").assertIsDisplayed()
        composeTestRule.onNodeWithText("€ 0,00").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nessuna spesa registrata in questo periodo.").assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_withTransactions_displaysCorrectData() {
        // Arrange
        val transactions = listOf(
            Transaction(id = 1, date = "d", amount = -50.0, description = "Lunch", category = "Ristoranti", parsedDate = LocalDate.now()),
            Transaction(id = 2, date = "d", amount = -120.0, description = "Groceries", category = "Casa", parsedDate = LocalDate.now()),
            Transaction(id = 3, date = "d", amount = 2000.0, description = "Salary", category = "Entrate", parsedDate = LocalDate.now())
        )
        val categories = listOf(
            "Ristoranti" to -50.0,
            "Casa" to -120.0,
            "Entrate" to 2000.0
        )

        composeTestRule.setContent {
            AppGestioneSoldiTheme {
                DashboardScreen(
                    viewModel = mockViewModel,
                    cycle = FinanceCycle(salaryDay = 27),
                    periodOffset = 0,
                    currentPeriodTransactions = transactions,
                    categories = categories
                )
            }
        }

        // Assert
        // Check period summary
        composeTestRule.onNodeWithText("Entrate totali: € 2000,00 | Residuo: € 1830,00", substring = true).assertIsDisplayed()

        // Check budget card
        composeTestRule.onNodeWithText("Budget Residuo").assertIsDisplayed()
        composeTestRule.onNodeWithText("€ 1830,00").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hai speso il 9% delle tue entrate").assertIsDisplayed()

        // Check transaction count card
        composeTestRule.onNodeWithText("3 Transazioni").assertIsDisplayed()

        // Check category cards
        composeTestRule.onNodeWithText("Ristoranti").assertIsDisplayed()
        composeTestRule.onNodeWithText("- € 50,00").assertIsDisplayed()
        composeTestRule.onNodeWithText("Casa").assertIsDisplayed()
        composeTestRule.onNodeWithText("- € 120,00").assertIsDisplayed()
        composeTestRule.onNodeWithText("Entrate").assertIsDisplayed()
        composeTestRule.onNodeWithText("+ € 2000,00").assertIsDisplayed()

        // Check that Pie Chart is displayed because there are expenses
        composeTestRule.onNodeWithText("Distribuzione categorie").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nessuna spesa registrata in questo periodo.").assertDoesNotExist()
    }

    @Test
    fun dashboardScreen_periodChangeButtons_callViewModel() {
        // Arrange
        val cycle = FinanceCycle(salaryDay = 27)
        composeTestRule.setContent {
            AppGestioneSoldiTheme {
                DashboardScreen(
                    viewModel = mockViewModel,
                    cycle = cycle,
                    periodOffset = 0,
                    currentPeriodTransactions = emptyList(),
                    categories = emptyList()
                )
            }
        }

        val initialLabel = cycle.currentPeriodLabel(0)
        composeTestRule.onNodeWithText(initialLabel).assertIsDisplayed()

        // Act - Click "Next"
        composeTestRule.onNodeWithContentDescription("Successivo").performClick()

        // Assert - Verify ViewModel was called
        verify { mockViewModel.changePeriod(1) }

        // Act - Click "Previous"
        composeTestRule.onNodeWithContentDescription("Precedente").performClick()

        // Assert - Verify ViewModel was called
        verify { mockViewModel.changePeriod(-1) }
    }
}