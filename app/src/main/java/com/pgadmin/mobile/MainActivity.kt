package com.pgadmin.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PgAdminScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PgAdminScreen(viewModel: PostgresViewModel = viewModel()) {
    val connectionState by viewModel.connectionState.collectAsState()
    val queryState by viewModel.queryState.collectAsState()

    var host by remember { mutableStateOf("10.0.2.2") }
    var port by remember { mutableStateOf("5432") }
    var dbName by remember { mutableStateOf("postgres") }
    var user by remember { mutableStateOf("postgres") }
    var pass by remember { mutableStateOf("") }
    
    var queryText by remember { mutableStateOf("SELECT * FROM information_schema.tables LIMIT 10;") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("PgAdmin Mobile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        // Formulario de conexión
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, modifier = Modifier.weight(0.5f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = dbName, onValueChange = { dbName = it }, label = { Text("DB") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("User") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
            value = pass, 
            onValueChange = { pass = it }, 
            label = { Text("Password") }, 
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Button(
            onClick = { viewModel.connect(host, port.toIntOrNull() ?: 5432, dbName, user, pass) },
            modifier = Modifier.fillMaxWidth(),
            enabled = connectionState !is DbConnectionState.Connecting
        ) {
            Text(
                when (connectionState) {
                    is DbConnectionState.Connecting -> "Conectando..."
                    is DbConnectionState.Connected -> "Conectado"
                    else -> "Conectar a PostgreSQL"
                }
            )
        }

        if (connectionState is DbConnectionState.Error) {
            Text(text = (connectionState as DbConnectionState.Error).message, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Divider()
        Spacer(modifier = Modifier.height(16.dp))

        // Consola SQL
        OutlinedTextField(
            value = queryText,
            onValueChange = { queryText = it },
            label = { Text("Consulta SQL") },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            enabled = connectionState is DbConnectionState.Connected
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Button(
            onClick = { viewModel.executeSql(queryText) },
            modifier = Modifier.fillMaxWidth(),
            enabled = connectionState is DbConnectionState.Connected && queryState !is QueryState.Loading
        ) {
            Text(if (queryState is QueryState.Loading) "Ejecutando..." else "Ejecutar Query")
        }
        
        if (queryState is QueryState.Error) {
            Text(text = (queryState as QueryState.Error).message, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Grid de Resultados
        if (queryState is QueryState.Success) {
            val data = (queryState as QueryState.Success).data
            if (data.isNotEmpty()) {
                Text("Resultados: ${data.size} fila(s)", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                
                val columns = data.first().keys.toList()
                val scrollState = rememberScrollState()

                LazyColumn(modifier = Modifier.fillMaxSize().horizontalScroll(scrollState)) {
                    // Header Row
                    item {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            columns.forEach { col ->
                                Text(
                                    text = col, 
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(8.dp).widthIn(min = 100.dp)
                                )
                            }
                        }
                        Divider()
                    }
                    // Data Rows
                    items(data) { row ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            columns.forEach { col ->
                                Text(
                                    text = row[col] ?: "",
                                    modifier = Modifier.padding(8.dp).widthIn(min = 100.dp)
                                )
                            }
                        }
                        Divider()
                    }
                }
            } else {
                Text("Consulta exitosa. 0 resultados.")
            }
        }
    }
}
