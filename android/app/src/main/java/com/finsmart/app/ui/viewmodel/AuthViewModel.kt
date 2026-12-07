package com.finsmart.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finsmart.app.data.AppRepository
import com.finsmart.app.data.local.AppDatabase
import com.finsmart.app.data.RetrofitClient
import com.finsmart.app.utils.TokenManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val api = RetrofitClient.createApi(context)
    private val db = AppDatabase.getInstance(context)
    private val tokenManager = TokenManager(context)
    private val repository = AppRepository(context, api, db, tokenManager)

    private val _isLoggedIn = MutableStateFlow<Boolean?>(null)
    val isLoggedIn: StateFlow<Boolean?> = _isLoggedIn

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        checkAuth()
    }

    private fun checkAuth() {
        _isLoggedIn.value = tokenManager.getToken() != null
    }

    val offerSetup = MutableStateFlow(false)

    val email: String? get() = tokenManager.email()

    fun clearError() { _error.value = null }

    fun authenticate(email: String, pass: String, demo: Boolean = false, register: Boolean = false) {
        if (_isLoading.value) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                _error.value = repository.authenticate(email, pass, demo, register)
                offerSetup.value = register && _error.value == null
                _isLoggedIn.value = _error.value == null
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun logout() {
        if (_isLoading.value) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                repository.logout()
                _error.value = null
                _isLoggedIn.value = false
            } finally {
                _isLoading.value = false
            }
        }
    }
}
