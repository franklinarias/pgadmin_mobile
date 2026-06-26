package com.pgadmin.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/**
 * Repositorio de Postgres.
 * Maneja la conexión directa mediante JDBC.
 * Sigue Clean Architecture, aislando la lógica de datos de la UI.
 */
class PostgresRepository {
    private var connection: Connection? = null

    /**
     * Abre la conexión en un hilo IO para evitar bloquear la UI (Main Thread).
     */
    suspend fun connect(
        host: String, 
        port: Int, 
        dbName: String, 
        user: String, 
        pass: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Class.forName("org.postgresql.Driver")
            val url = "jdbc:postgresql://$host:$port/$dbName"
            connection = DriverManager.getConnection(url, user, pass)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Ejecuta una consulta SQL general (SELECT, UPDATE, INSERT, DELETE) y parsea el resultado de forma dinámica.
     */
    suspend fun executeQuery(query: String): Result<List<Map<String, String>>> = withContext(Dispatchers.IO) {
        try {
            val conn = connection ?: throw IllegalStateException("No hay conexión activa a la Base de Datos")
            val statement = conn.createStatement()
            val hasResultSet = statement.execute(query)
            
            if (hasResultSet) {
                val resultSet = statement.resultSet
                val metaData = resultSet.metaData
                val columnCount = metaData.columnCount
                val results = mutableListOf<Map<String, String>>()
                
                while (resultSet.next()) {
                    val row = mutableMapOf<String, String>()
                    for (i in 1..columnCount) {
                        val colName = metaData.getColumnName(i)
                        val value = resultSet.getString(i) ?: "[NULL]"
                        row[colName] = value
                    }
                    results.add(row)
                }
                resultSet.close()
                Result.success(results)
            } else {
                val updateCount = statement.updateCount
                val resultRow = mapOf("Resultado" to "$updateCount fila(s) afectada(s)")
                Result.success(listOf(resultRow))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun disconnect() {
        try { 
            connection?.close() 
            connection = null
        } catch (e: SQLException) { 
            e.printStackTrace() 
        }
    }
}
