package com.finsmart.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finsmart.app.ui.viewmodel.AuthViewModel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val busy by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    var registration by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    fun switchMode() {
        registration = !registration
        password = ""
        repeat = ""
        localError = null
        viewModel.clearError()
    }
    fun submit() {
        localError = when {
            email.isBlank() || password.isBlank() -> "Введите email и пароль"
            registration && password != repeat -> "Пароли не совпадают"
            else -> null
        }
        if (localError == null) viewModel.authenticate(email, password, register = registration)
    }
    BackHandler(enabled = registration && !busy) { switchMode() }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (registration) "Регистрация" else "FinSmart", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Пароль") }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (registration) ImeAction.Next else ImeAction.Done),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { submit() }))
        if (registration) OutlinedTextField(repeat, { repeat = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Повторите пароль") }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }))
        (localError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { submit() }, enabled = !busy) { Text(if (registration) "Создать аккаунт" else "Войти") }
        TextButton(onClick = { switchMode() }, enabled = !busy) { Text(if (registration) "Вернуться ко входу" else "Зарегистрироваться") }
        if (!registration) TextButton(onClick = {
            localError = null
            viewModel.authenticate("demo@finsmart.local", "demo12345", demo = true)
        }, enabled = !busy) { Text("Войти в демо-режиме") }
    }
}
