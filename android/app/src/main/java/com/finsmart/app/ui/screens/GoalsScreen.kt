package com.finsmart.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finsmart.app.data.model.Goal
import com.finsmart.app.ui.viewmodel.GoalsViewModel
import com.finsmart.app.utils.DateUtils

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.finsmart.app.data.model.GoalCreate

private enum class GoalAction { Edit, Deposit, Delete }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(onBudget: () -> Unit, viewModel: GoalsViewModel = viewModel()) {
    val goals by viewModel.goals.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val categories by viewModel.categories.collectAsState()
    var planGoal by remember { mutableStateOf<Goal?>(null) }
    planGoal?.let { SavingPlanDialog(it, onBudget = { planGoal = null; onBudget() }) { planGoal = null } }
    var selected by remember { mutableStateOf<Goal?>(null) }
    var action by remember { mutableStateOf<GoalAction?>(null) }
    fun open(goal: Goal?, choice: GoalAction) {
        selected = goal
        viewModel.error.value = null
        action = choice
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Сделали заголовок жирным и большим
            Text("Мои цели", fontWeight = FontWeight.Bold, fontSize = 28.sp)
            Button({ open(null, GoalAction.Edit) }, enabled = !busy) { Text("Добавить") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (action == null && error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
            TextButton(viewModel::reload) { Text("Повторить") }
        }
        if (goals.isEmpty() && !busy && error == null) Text("У вас пока нет целей")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(goals, key = { it.id }) { goal ->
                val limit = goal.type == "spending_limit"
                val isOverLimit = limit && goal.currentAmount.toBigDecimalOrNull() != null && goal.targetAmount.toBigDecimalOrNull() != null &&
                        goal.currentAmount.toBigDecimal() > goal.targetAmount.toBigDecimal()

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(goal.title, fontWeight = FontWeight.Bold)
                        Text(if (limit) "Лимит · ${defaultCategoryName(goal.category.orEmpty())}" else "Накопление")
                        Text("${if (limit) "Потрачено" else "Накоплено"}: ${goal.currentAmount} из ${goal.targetAmount} ₽")
                        goal.deadline?.let { Text("До ${DateUtils.formatDate(it)}") }
                        LinearProgressIndicator(
                            progress = { (goal.progressPercent.toFloat()/100).coerceIn(0f,1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        if (isOverLimit) {
                            Text("Перерасход! ${goal.progressPercent}%", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        } else {
                            Text("${goal.progressPercent}%")
                        }
                        if (!limit) TextButton({ planGoal = goal }) { Text("План накопления") }
                        if (!limit) TextButton({ open(goal, GoalAction.Deposit) }, enabled = !busy) { Text("Пополнить") }
                        Row {
                            TextButton({ open(goal, GoalAction.Edit) }, enabled = !busy) { Text("Изменить") }
                            TextButton({ open(goal, GoalAction.Delete) }, enabled = !busy) { Text("Удалить") }
                        }
                    }
                }
            }
        }
    }
    val choice = action ?: return
    val goal = selected
    var title by remember { mutableStateOf(goal?.title.orEmpty()) }
    var target by remember { mutableStateOf(goal?.targetAmount.orEmpty()) }
    var amount by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf(goal?.deadline.orEmpty()) }
    var limit by remember { mutableStateOf(goal?.type == "spending_limit") }
    var category by remember { mutableStateOf(goal?.category ?: "groceries") }
    var menu by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }
    val close = { action = null }

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val cal = java.util.Calendar.getInstance()
                        cal.timeInMillis = millis
                        deadline = DateUtils.toIsoDate(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ showDatePicker = false }) { Text("Отмена") } }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(onDismissRequest = { if (!busy) close() }, title = {
        Text(when (choice) {
            GoalAction.Edit -> if (goal == null) "Новая цель" else "Изменить цель"
            GoalAction.Deposit -> "Пополнить накопления"
            GoalAction.Delete -> "Удалить цель?"
        })
    }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (choice == GoalAction.Delete) Text("Удалить «${goal?.title}»?")
            if (choice == GoalAction.Deposit) OutlinedTextField(amount,{ amount = it },singleLine = true,label = { Text("Сумма пополнения, ₽") })
            if (choice == GoalAction.Edit) {
                if (goal == null) Row {
                    FilterChip(!limit,{ limit = false },{ Text("Накопление") })
                    FilterChip(limit,{ limit = true },{ Text("Лимит") })
                }
                OutlinedTextField(title,{ title = it },singleLine = true,label = { Text("Название") })
                OutlinedTextField(target,{ target = it },singleLine = true,label = { Text("Сумма, ₽") })

                OutlinedTextField(
                    value = DateUtils.formatDate(deadline),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Срок") },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Default.DateRange, contentDescription = "Выбрать дату")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (limit) Box {
                    TextButton({ menu = true }) { Text("Категория: ${defaultCategoryName(category)} ▾") }
                    DropdownMenu(menu,{ menu = false }) {
                        categories.forEach { item ->
                            DropdownMenuItem({ Text(item.name) }, { category = item.code; menu = false })
                        }
                    }
                }
            }
            (validation ?: error)?.let { Text(it,color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = {
        TextButton(enabled = !busy, onClick = {
            val number = (if (choice == GoalAction.Deposit) amount else target).trim().replace(',', '.')
            validation = when {
                choice == GoalAction.Edit && title.isBlank() -> "Введите название"
                choice != GoalAction.Delete && number.toBigDecimalOrNull()?.signum() != 1 -> "Введите положительную сумму"
                else -> null
            }
            if (validation == null) when (choice) {
                GoalAction.Delete -> viewModel.delete(goal!!.id, close)
                GoalAction.Deposit -> viewModel.deposit(goal!!.id, number, close)
                GoalAction.Edit -> viewModel.save(goal?.id, GoalCreate(title.trim(),number,
                    deadline = deadline.ifBlank { null },category = if (limit) category else null,
                    type = if (limit) "spending_limit" else "saving"), close)
            }
        }) { Text(if (choice == GoalAction.Delete) "Удалить" else "Сохранить") }
    }, dismissButton = { TextButton(close,enabled = !busy) { Text("Отмена") } })
}