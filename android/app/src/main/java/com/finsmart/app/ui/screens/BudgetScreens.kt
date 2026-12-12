package com.finsmart.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finsmart.app.data.ApiService
import com.finsmart.app.data.RetrofitClient
import com.finsmart.app.data.errorMessage
import com.finsmart.app.data.model.*
import com.finsmart.app.utils.DateUtils
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun BudgetForm() {
    val api = RetrofitClient.createApi(LocalContext.current.applicationContext)
    var data by remember { mutableStateOf<BudgetResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        error = null
        try {
            val result = api.budget()
            if (result.isSuccessful) data = result.body() else error = result.errorMessage()
        } catch (_: IOException) { error = "Нет связи с сервером" }
    }
    error?.let { Text(it); TextButton({ retry++ }) { Text("Повторить") } }
    data?.let {
        BudgetEditor(api, it)
    }
}

@Composable
private fun BudgetEditor(api: ApiService, data: BudgetResponse) {
    var profile by remember(data.profile) { mutableStateOf(data.profile) }
    var feedback by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun update(value: BudgetProfile) { profile = value; feedback = "" }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Профиль", fontWeight = FontWeight.Bold, fontSize = 28.sp)
        Text("Бюджет для накоплений", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Все поля необязательны. Чтобы удалить сведения, очистите поля и сохраните.")
        Choice("Доход", profile.incomeType, listOf("regular" to "Регулярный", "variable" to "Переменный")) {
            update(profile.copy(incomeType = it))
        }
        Choice("Возрастная группа",profile.ageGroup,listOf("under18" to "До 18 лет","adult" to "18 лет и старше")) {
            update(profile.copy(ageGroup = it))
        }
        if (data.months.isNotEmpty()) {
            Text("По выписке за последние завершённые месяцы")
            Text("Проверьте полноту месяца, исключите разовые возвраты и переводы, добавьте расходы вне выписки.")
            data.months.forEach { month ->
                TextButton(onClick = { update(profile.copy(income = month.inflow, expenses = month.outflow)) }) {
                    Text("${monthLabel(month.month)}: +${month.inflow} / −${month.outflow} ₽ · Подставить")
                }
            }
        }
        MoneyField(if (profile.incomeType == "variable") "Доход в слабый месяц, ₽" else "Обычный месячный доход, ₽",profile.income) {
            update(profile.copy(income = it))
        }
        MoneyField("Все ожидаемые расходы за месяц, ₽",profile.expenses) { update(profile.copy(expenses = it)) }
        MoneyField("Оставлять про запас ежемесячно, ₽",profile.reserve) { update(profile.copy(reserve = it)) }
        if (feedback.isNotBlank()) Text(feedback)
        Button(enabled = !busy, onClick = {
            val snapshot = profile
            busy = true
            scope.launch {
                try {
                    val result = api.saveBudget(snapshot)
                    feedback = if (!result.isSuccessful) result.errorMessage()
                    else if (snapshot == profile) "Сохранено" else "Сохранена предыдущая версия. Сохраните изменения."
                } catch (_: IOException) { feedback = "Нет связи с сервером" }
                finally { busy = false }
            }
        }) { Text("Сохранить бюджет") }
    }
}

@Composable
private fun Choice(label: String, current: String?, options: List<Pair<String,String>>, choose: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) { Text("$label: ${options.find { it.first == current }?.second ?: "Не указано"} ▾") }
        DropdownMenu(expanded,{ expanded = false }) {
            DropdownMenuItem({ Text("Не указано") }, { choose(null); expanded = false })
            options.forEach { (code,name) -> DropdownMenuItem({ Text(name) }, { choose(code); expanded = false }) }
        }
    }
}

@Composable
private fun MoneyField(label: String, value: String?, change: (String?) -> Unit) {
    OutlinedTextField(value.orEmpty(), { change(it.trim().replace(',', '.').ifEmpty { null }) },
        Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
fun SavingPlanDialog(goal: Goal, onBudget: () -> Unit, close: () -> Unit) {
    val api = RetrofitClient.createApi(LocalContext.current.applicationContext)
    var plan by remember(goal) { mutableStateOf<SavingPlan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(goal) {
        try {
            val result = api.savingPlan(goal.id)
            if (result.isSuccessful) plan = result.body() else error = result.errorMessage()
        } catch (_: IOException) { error = "Нет связи с сервером" }
    }
    AlertDialog(close, title = { Text("План · ${goal.title}") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val p = plan
            if (p == null) Text(error ?: "Загрузка…") else {
                Text("Осталось накопить: ${p.remaining} ₽")
                p.needed?.let { Text("Чтобы успеть к сроку: $it ₽ в месяц") }
                p.available?.let { Text("По бюджету после расходов и резерва: $it ₽ в месяц") }
                Text(when (p.status) {
                    "complete" -> "Цель достигнута."
                    "expired" -> "Выбранный срок прошёл. Измените дату цели."
                    "no_deadline" -> "Укажите срок цели, чтобы рассчитать ежемесячный взнос."
                    "no_budget" -> "Для сравнения заполните доходы и расходы в профиле."
                    "no_surplus" -> "По этому бюджету свободных средств пока нет. Можно пересмотреть срок."
                    "shortfall" -> "Плановый взнос выше свободной суммы. Можно перенести срок цели."
                    else -> "Плановый взнос укладывается в указанный бюджет."
                })
                if (p.monthsAtAvailable != null && p.status != "complete")
                    Text("Если направлять весь свободный остаток на эту цель: ${DateUtils.formatMonths(p.monthsAtAvailable)}")
                if (p.incomeType == "variable") Text("Сверяйте план с фактическим доходом после каждого поступления.")
                if (p.incomeType == "regular") Text("Можно запланировать пополнение после обычной даты дохода.")
                if (p.ageGroup == "under18") Text("Разовые подарки можно учитывать отдельным пополнением цели.")
                if (p.status != "complete") TextButton(onBudget) { Text("Настроить бюджет") }
            }
        }
    }, confirmButton = { TextButton(close) { Text("Закрыть") } })
}