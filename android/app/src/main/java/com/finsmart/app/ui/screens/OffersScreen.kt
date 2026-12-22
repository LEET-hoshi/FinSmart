package com.finsmart.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finsmart.app.ui.viewmodel.OffersViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersScreen(
    category: String? = null,
    viewModel: OffersViewModel = viewModel()
) {
    val context = LocalContext.current
    val names by viewModel.categoryNames.collectAsState()
    fun name(code: String) = names[code] ?: defaultCategoryName(code)
    val offers by viewModel.offers.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val error by viewModel.error.collectAsState()

    LaunchedEffect(category) {
        viewModel.syncData(category)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        var deposits by rememberSaveable { mutableStateOf(false) }
        if (category == null) {
            TabRow(selectedTabIndex = if (deposits) 1 else 0) {
                Tab(!deposits, { deposits = false }, text = { Text("Скидки") })
                Tab(deposits, { deposits = true }, text = { Text("Вклады") })
            }
            if (deposits) {
                DepositsScreen()
                return@Column
            }
        }
        if (isOffline) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = "Нет сети. Показаны последние загруженные данные.",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (error != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { viewModel.syncData(category) }) {
                        Text("Повторить")
                    }
                }
            }
            return@Column
        }

        if (offers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (category != null) "Скидок в категории ${name(category)} нет" else "Скидок пока нет")
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = if (category != null) "Скидки: ${name(category)}" else "Скидки Магнита",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            items(offers) { offer ->
                var expanded by rememberSaveable(offer.id) { mutableStateOf(false) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = offer.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = "Магнит · ${name(offer.category)}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(listOfNotNull(offer.validFrom?.let { "с $it" }, offer.validTo?.let { "до $it" })
                            .joinToString(" ").ifBlank { "Срок не указан" }, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (offer.regularPrice != null) {
                                Text(
                                    text = "${offer.regularPrice} ₽",
                                    fontSize = 16.sp,
                                    textDecoration = TextDecoration.LineThrough,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            if (offer.salePrice != null) {
                                Text(
                                    text = "${offer.salePrice} ₽",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text("Цена по акции неизвестна", fontSize = 16.sp)
                            }
                        }
                        Text(
                            text = if (expanded) "Скрыть подробности" else "Нажмите, чтобы прочитать условия",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        if (expanded && offer.conditions != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = offer.conditions, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (expanded) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(offer.url))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Перейти к акции")
                            }
                        }
                    }
                }
            }
        }
    }
}
