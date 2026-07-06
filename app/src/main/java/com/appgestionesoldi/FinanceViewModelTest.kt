package com.appgestionesoldi

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.data.database.CategoryDao
import com.appgestionesoldi.data.database.TransactionDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

@ExperimentalCoroutinesApi
class FinanceViewModelTest {

    // Swaps the background executor used by the Architecture Components with a different one which executes each task synchronously.
    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    // Sets the main coroutines dispatcher for unit testing.
    @get:Rule
    val mainCoroutineRule = MainCoroutineRule()

    // Mocks for dependencies
    private lateinit var db: AppDatabase
    private lateinit var transactionDao: TransactionDao
    private lateinit var categoryDao: CategoryDao

    // The ViewModel under test
    private lateinit var viewModel: FinanceViewModel

    @Before
    fun setup() {
        // Initialize mocks
        transactionDao = mockk(relaxed = true)
        categoryDao = mockk(relaxed = true)
        db = mockk()

        // Define mock behavior
        every { db.transactionDao() } returns transactionDao
        every { db.categoryDao() } returns categoryDao

        // Initialize ViewModel with mocked database
        viewModel = FinanceViewModel(db)
    }

    @Test
    fun `changePeriod updates periodOffset correctly`() = runTest {
        // Initial state
        assertEquals(0, viewModel.periodOffset.value)

        // Action
        viewModel.changePeriod(1)
        // Verification
        assertEquals(1, viewModel.periodOffset.value)

        // Action
        viewModel.changePeriod(-2)
        // Verification
        assertEquals(-1, viewModel.periodOffset.value)
    }

    @Test
    fun `updateCycle updates cycle correctly`() = runTest {
        val initialCycle = viewModel.cycle.value
        val newCycle = FinanceCycle(salaryDay = 15, monthlyBudget = 3000.0)

        // Action
        viewModel.updateCycle(newCycle)

        // Verification
        assertEquals(newCycle, viewModel.cycle.value)
        assertTrue(initialCycle != viewModel.cycle.value)
    }

    @Test
    fun `addTransactions calls DAO to insert all`() = runTest {
        val transactions = listOf(
            Transaction(id = 1, date = "01/01/2023", amount = -10.0, description = "Coffee", category = "Food", parsedDate = LocalDate.now())
        )
        coEvery { transactionDao.insertAll(any()) } just runs

        // Action
        val job = launch {
            viewModel.addTransactions(transactions)
        }

        // Verification
        coVerify { transactionDao.insertAll(transactions) }
    }

    @Test
    fun `updateTransactionCategory calls DAO to update`() = runTest {
        val transaction = Transaction(id = 1, date = "01/01/2023", amount = -10.0, description = "Coffee", category = "Food", parsedDate = LocalDate.now())
        val newCategory = "Ristoranti"
        val updatedTransaction = transaction.copy(category = newCategory)

        val transactionSlot = slot<Transaction>()
        coEvery { transactionDao.update(capture(transactionSlot)) } just runs

        // Action
        val job = launch {
            viewModel.updateTransactionCategory(transaction, newCategory)
        }

        // Verification
        coVerify { transactionDao.update(updatedTransaction) }
        assertEquals(newCategory, transactionSlot.captured.category)
    }

    @Test
    fun `deleteTransaction calls DAO to delete`() = runTest {
        val transaction = Transaction(id = 1, date = "01/01/2023", amount = -10.0, description = "Coffee", category = "Food", parsedDate = LocalDate.now())
        coEvery { transactionDao.delete(any()) } just runs

        // Action
        val job = launch {
            viewModel.deleteTransaction(transaction)
        }

        // Verification
        coVerify { transactionDao.delete(transaction) }
    }

    @Test
    fun `deleteAllTransactions calls DAO to delete all`() = runTest {
        coEvery { transactionDao.deleteAll() } just runs

        // Action
        val job = launch {
            viewModel.deleteAllTransactions()
        }

        // Verification
        coVerify { transactionDao.deleteAll() }
    }

    @Test
    fun `addCategory calls DAO to insert`() = runTest {
        val categoryName = "New Category"
        val categorySlot = slot<Category>()
        coEvery { categoryDao.insert(capture(categorySlot)) } just runs

        // Action
        val job = launch {
            viewModel.addCategory(categoryName)
        }

        // Verification
        coVerify { categoryDao.insert(any()) }
        assertEquals(categoryName, categorySlot.captured.name)
    }

    @Test
    fun `addCategory does not insert blank name`() = runTest {
        // Action
        val job = launch {
            viewModel.addCategory("   ")
        }

        // Verification
        coVerify(exactly = 0) { categoryDao.insert(any()) }
    }

    @Test
    fun `currentPeriodTransactions flow emits correctly`() = runTest {
        val cycle = FinanceCycle(salaryDay = 27) // e.g., 27/Jan to 26/Feb
        val start = cycle.getPeriodStart(0)
        val end = cycle.getPeriodEnd(0)
        val transactions = listOf(
            Transaction(id = 1, date = "test", amount = 100.0, description = "test", category = "test", parsedDate = start.plusDays(1))
        )

        // Mock the DAO to return a flow of transactions for the specific period
        coEvery { transactionDao.getTransactionsForPeriod(start, end) } returns flowOf(transactions)

        // Collect the first emission from the flow
        val result = viewModel.currentPeriodTransactions.first()

        // Verification
        assertEquals(transactions, result)
        coVerify { transactionDao.getTransactionsForPeriod(start, end) }
    }

    @Test
    fun `historicalExpenses calculates monthly totals correctly`() = runTest {
        val cycle = FinanceCycle(salaryDay = 27)
        val sixMonthsAgo = cycle.getPeriodStart(-5)
        val transactions = listOf(
            // Period -1 (e.g., Dec)
            Transaction(id = 1, amount = -50.0, description = "a", category = "c", date = "d", parsedDate = cycle.getPeriodStart(-1)),
            // Period 0 (e.g., Jan)
            Transaction(id = 2, amount = -100.0, description = "b", category = "c", date = "d", parsedDate = cycle.getPeriodStart(0)),
            Transaction(id = 3, amount = -20.0, description = "c", category = "c", date = "d", parsedDate = cycle.getPeriodStart(0)),
            Transaction(id = 4, amount = 2000.0, description = "d", category = "c", date = "d", parsedDate = cycle.getPeriodStart(0)) // Income, should be ignored
        )

        coEvery { transactionDao.getTransactionsFrom(sixMonthsAgo) } returns flowOf(transactions)

        val result = viewModel.historicalExpenses.first()

        assertEquals(120.0, result[cycle.getPeriodStart(0).format(java.time.format.DateTimeFormatter.ofPattern("MMM"))])
        assertEquals(50.0, result[cycle.getPeriodStart(-1).format(java.time.format.DateTimeFormatter.ofPattern("MMM"))])
        assertEquals(0.0, result[cycle.getPeriodStart(-2).format(java.time.format.DateTimeFormatter.ofPattern("MMM"))])
    }
}