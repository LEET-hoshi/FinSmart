package com.finsmart.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.finsmart.app.data.*
import kotlinx.coroutines.CancellationException
import java.text.NumberFormat
import java.util.Locale

private fun DepositBounds.label(format: NumberFormat): String = when (max) {
    null -> "от " + format.format(min)
    min -> format.format(min)
    else -> format.format(min) + "–" + format.format(max)
}

@Composable
fun DepositsScreen() {
    val context = LocalContext.current.applicationContext
    val links = LocalUriHandler.current
    val format = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU")) }
    var rows by remember { mutableStateOf<List<DepositItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        failed = false
        try {
            val response = RetrofitClient.createApi(context).getDeposits()
            rows = response.body()
            failed = !response.isSuccessful || rows == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            failed -> item {
                Text("Не удалось загрузить вклады")
                Button(onClick = { retry++ }) { Text("Повторить") }
            }
            rows == null -> item { CircularProgressIndicator() }
            rows.isNullOrEmpty() -> item { Text("Вкладов пока нет") }
            else -> {
                item {
                    Text("Банки.ру · " + rows.orEmpty().first().checkedAt.take(10))
                    Text("Ставка зависит от суммы, срока и условий банка.")
                }
                items(rows.orEmpty(), key = { it.sourceId }) { row ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(row.bank, style = MaterialTheme.typography.titleMedium)
                            Text(row.title)
                            Text(row.ratePercent.label(format) + " % годовых", style = MaterialTheme.typography.headlineSmall)
                            row.effectiveRatePercent?.let { Text("Эффективная ставка " + format.format(it) + " %") }
                            Text("Сумма · " + row.amount.label(format) + " " + row.currency)
                            Text("Срок · " + row.termDays.label(format) + " дн.")
                            TextButton(onClick = { links.openUri(row.url) }) { Text("Условия на Банки.ру") }
                        }
                    }
                }
            }
        }
    }
}
