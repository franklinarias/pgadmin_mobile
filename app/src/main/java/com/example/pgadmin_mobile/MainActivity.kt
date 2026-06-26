package com.example.pgadmin_mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

    var host by remember { mutableStateOf("192.168.1.100") }
    var port by remember { mutableStateOf("5432") }
    var dbName by remember { mutableStateOf("postgres") }
    var user by remember { mutableStateOf("postgres") }
    var pass by remember { mutableStateOf("password") }
    
    var sqlQuery by remember { mutableStateOf("SELECT * FROM information_schema.tables LIMIT 10;") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "PgAdmin Mobile", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        // Formulario de conexión
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host") }, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, modifier = Modifier.weight(0.5f))
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = dbName, onValueChange = { dbName = it }, label = { Text("DB Name") }, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("User") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth())

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { viewModel.connect(host, port.toIntOrNull() ?: 5432, dbName, user, pass) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Conectar")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Estado de conexión
        when (connectionState) {
            is DbConnectionState.Connecting -> Text("Conectando...")
            is DbConnectionState.Connected -> Text("Conectado exitosamente", color = MaterialTheme.colorScheme.primary)
            is DbConnectionState.Error -> Text("Error: ${(connectionState as DbConnectionState.Error).message}", color = MaterialTheme.colorScheme.error)
            is DbConnectionState.Disconnected -> Text("Desconectado")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Consola SQL
        if (connectionState is DbConnectionState.Connected) {
            OutlinedTextField(
                value = sqlQuery, 
                onValueChange = { sqlQuery = it }, 
                label = { Text("Consulta SQL") },
                modifier = Modifier.fillMaxWidth().height(100.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { viewModel.executeSql(sqlQuery) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Ejecutar Query")
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            // Resultados
            when (queryState) {
                is QueryState.Loading -> CircularProgressIndicator()
                is QueryState.Success -> {
                    val data = (queryState as QueryState.Success).data
                    if (data.isEmpty()) {
                        Text("0 resultados.")
                    } else {
                        Text("Resultados: ${data.size} filas.")
                        // Aqui deberia ir un LazyColumn/LazyRow avanzado. Por ahora lo mostramos crudo.
                        Text(data.take(5).toString()) 
                    }
                }
                is QueryState.Error -> Text("Error SQL: ${(queryState as QueryState.Error).message}", color = MaterialTheme.colorScheme.error)
                else -> {}
            }
        }
    }
}