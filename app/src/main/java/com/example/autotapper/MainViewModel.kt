package com.example.autotapper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    val config = store.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Config())
    fun update(f: (Config) -> Config) { viewModelScope.launch { store.update(f) } }
}
