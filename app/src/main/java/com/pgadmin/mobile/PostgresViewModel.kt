package com.pgadmin.mobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class DbConnectionState {
    object Disconnected : DbConnectionState()
    object Connecting : DbConnectionState()
    object Connected : DbConnectionState()
    data class Error(val message: String) : DbConnectionState()
}

sealed class QueryState {
    object Idle : QueryState()
    object Loading : QueryState()
    data class Success(val data: List<Map<String, String>>) : QueryState()
    data class Error(val message: String) : QueryState()
}

/**
 * ViewModel que expone el estado de forma reactiva a Compose.
 */
class PostgresViewModel : ViewModel() {
    private val repository = PostgresRepository()

    private val _connectionState = MutableStateFlow<DbConnectionState>(DbConnectionState.Disconnected)
    val connectionState: StateFlow<DbConnectionState> = _connectionState.asStateFlow()

    private val _queryState = MutableStateFlow<QueryState>(QueryState.Idle)
    val queryState: StateFlow<QueryState> = _queryState.asStateFlow()

    fun connect(host: String, port: Int, dbName: String, user: String, pass: String) {
        _connectionState.value = DbConnectionState.Connecting
        viewModelScope.launch {
            repository.connect(host, port, dbName, user, pass)
                .onSuccess { 
                    _connectionState.value = DbConnectionState.Connected 
                }
                .onFailure { error -> 
                    _connectionState.value = DbConnectionState.Error(error.message ?: "Error de conexión") 
                }
        }
    }

    fun executeSql(query: String) {
        if (_connectionState.value != DbConnectionState.Connected) {
            _queryState.value = QueryState.Error("Debes conectarte primero")
            return
        }
        
        _queryState.value = QueryState.Loading
        viewModelScope.launch {
            repository.executeQuery(query)
                .onSuccess { data -> 
                    _queryState.value = QueryState.Success(data) 
                }
                .onFailure { error -> 
                    _queryState.value = QueryState.Error(error.message ?: "Error de sintaxis SQL") 
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.disconnect()
    }
}
