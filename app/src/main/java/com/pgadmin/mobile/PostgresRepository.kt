package com.pgadmin.mobile

import com.pgadmin.mobile.data.model.ColumnInfo
import com.pgadmin.mobile.data.model.TableInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.util.LinkedHashMap

/**
 * Repositorio de Postgres.
 * Maneja la conexión directa mediante JDBC y provee operaciones de alto nivel
 * para browsing de esquemas, tablas, y CRUD de registros.
 */
class PostgresRepository {
    private var connection: Connection? = null

    val isConnected: Boolean
        get() = connection?.isClosed == false

    /**
     * Abre la conexión en un hilo IO para evitar bloquear la UI (Main Thread).
     */
    suspend fun connect(
        host: String,
        port: Int,
        dbName: String,
        user: String,
        pass: String,
        sslMode: String = "disable"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Close existing connection if any
            disconnect()
            Class.forName("org.postgresql.Driver")
            val url = "jdbc:postgresql://$host:$port/$dbName?sslmode=$sslMode"
            connection = DriverManager.getConnection(url, user, pass)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene la lista de esquemas de la base de datos.
     */
    suspend fun getSchemas(): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val query = """
                SELECT schema_name 
                FROM information_schema.schemata 
                WHERE schema_name NOT IN ('pg_catalog', 'information_schema', 'pg_toast')
                ORDER BY schema_name
            """.trimIndent()
            val stmt = conn.createStatement()
            val rs = stmt.executeQuery(query)
            val schemas = mutableListOf<String>()
            while (rs.next()) {
                schemas.add(rs.getString("schema_name"))
            }
            rs.close()
            stmt.close()
            Result.success(schemas)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene tablas de un esquema con su tipo y row count estimado.
     */
    suspend fun getTables(schema: String): Result<List<TableInfo>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val query = """
                SELECT 
                    t.table_schema,
                    t.table_name,
                    t.table_type,
                    COALESCE(c.reltuples, 0)::bigint AS estimated_rows
                FROM information_schema.tables t
                LEFT JOIN pg_class c ON c.relname = t.table_name
                LEFT JOIN pg_namespace n ON n.oid = c.relnamespace AND n.nspname = t.table_schema
                WHERE t.table_schema = ?
                ORDER BY t.table_type, t.table_name
            """.trimIndent()
            val stmt = conn.prepareStatement(query)
            stmt.setString(1, schema)
            val rs = stmt.executeQuery()
            val tables = mutableListOf<TableInfo>()
            while (rs.next()) {
                tables.add(
                    TableInfo(
                        schemaName = rs.getString("table_schema"),
                        tableName = rs.getString("table_name"),
                        tableType = rs.getString("table_type"),
                        estimatedRowCount = rs.getLong("estimated_rows").coerceAtLeast(0)
                    )
                )
            }
            rs.close()
            stmt.close()
            Result.success(tables)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene metadatos de columnas de una tabla.
     */
    suspend fun getColumns(schema: String, table: String): Result<List<ColumnInfo>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            // First, get primary key columns
            val pkColumns = getPrimaryKeyColumns(conn, schema, table)
            
            val query = """
                SELECT 
                    column_name,
                    data_type,
                    is_nullable,
                    column_default,
                    ordinal_position
                FROM information_schema.columns
                WHERE table_schema = ? AND table_name = ?
                ORDER BY ordinal_position
            """.trimIndent()
            val stmt = conn.prepareStatement(query)
            stmt.setString(1, schema)
            stmt.setString(2, table)
            val rs = stmt.executeQuery()
            val columns = mutableListOf<ColumnInfo>()
            while (rs.next()) {
                val colName = rs.getString("column_name")
                columns.add(
                    ColumnInfo(
                        columnName = colName,
                        dataType = rs.getString("data_type"),
                        isNullable = rs.getString("is_nullable") == "YES",
                        defaultValue = rs.getString("column_default"),
                        isPrimaryKey = pkColumns.contains(colName),
                        ordinalPosition = rs.getInt("ordinal_position")
                    )
                )
            }
            rs.close()
            stmt.close()
            Result.success(columns)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene los primeros N registros de una tabla.
     */
    suspend fun getFirstRows(
        schema: String,
        table: String,
        limit: Int = 100
    ): Result<List<LinkedHashMap<String, String>>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val query = "SELECT * FROM $quotedTable LIMIT $limit"
            executeSelectQuery(conn, query)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene los últimos N registros de una tabla usando ctid para orden inverso.
     */
    suspend fun getLastRows(
        schema: String,
        table: String,
        limit: Int = 100
    ): Result<List<LinkedHashMap<String, String>>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val query = "SELECT * FROM $quotedTable ORDER BY ctid DESC LIMIT $limit"
            executeSelectQuery(conn, query)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene el conteo exacto de filas de una tabla.
     */
    suspend fun getRowCount(schema: String, table: String): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val stmt = conn.createStatement()
            val rs = stmt.executeQuery("SELECT COUNT(*) FROM $quotedTable")
            rs.next()
            val count = rs.getLong(1)
            rs.close()
            stmt.close()
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Inserta un nuevo registro en una tabla.
     */
    suspend fun insertRow(
        schema: String,
        table: String,
        values: Map<String, String?>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val columns = values.keys.joinToString(", ") { "\"$it\"" }
            val placeholders = values.keys.joinToString(", ") { "?" }
            val query = "INSERT INTO $quotedTable ($columns) VALUES ($placeholders)"
            val stmt = conn.prepareStatement(query)
            values.values.forEachIndexed { index, value ->
                if (value == null || value == "[NULL]") {
                    stmt.setNull(index + 1, java.sql.Types.NULL)
                } else {
                    stmt.setString(index + 1, value)
                }
            }
            val affected = stmt.executeUpdate()
            stmt.close()
            Result.success(affected)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Actualiza un registro existente identificado por sus primary keys.
     */
    suspend fun updateRow(
        schema: String,
        table: String,
        pkColumns: List<String>,
        pkValues: List<String>,
        updates: Map<String, String?>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val setClause = updates.keys.joinToString(", ") { "\"$it\" = ?" }
            val whereClause = pkColumns.joinToString(" AND ") { "\"$it\" = ?" }
            val query = "UPDATE $quotedTable SET $setClause WHERE $whereClause"
            val stmt = conn.prepareStatement(query)
            var paramIndex = 1
            updates.values.forEach { value ->
                if (value == null || value == "[NULL]") {
                    stmt.setNull(paramIndex++, java.sql.Types.NULL)
                } else {
                    stmt.setString(paramIndex++, value)
                }
            }
            pkValues.forEach { value ->
                stmt.setString(paramIndex++, value)
            }
            val affected = stmt.executeUpdate()
            stmt.close()
            Result.success(affected)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Elimina un registro identificado por sus primary keys.
     */
    suspend fun deleteRow(
        schema: String,
        table: String,
        pkColumns: List<String>,
        pkValues: List<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val quotedTable = "\"$schema\".\"$table\""
            val whereClause = pkColumns.joinToString(" AND ") { "\"$it\" = ?" }
            val query = "DELETE FROM $quotedTable WHERE $whereClause"
            val stmt = conn.prepareStatement(query)
            pkValues.forEachIndexed { index, value ->
                stmt.setString(index + 1, value)
            }
            val affected = stmt.executeUpdate()
            stmt.close()
            Result.success(affected)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene los nombres de columnas que forman la primary key.
     */
    suspend fun getPrimaryKeys(schema: String, table: String): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            Result.success(getPrimaryKeyColumns(conn, schema, table))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Ejecuta una consulta SQL general (SELECT, UPDATE, INSERT, DELETE) y parsea el resultado de forma dinámica.
     */
    suspend fun executeQuery(query: String): Result<List<LinkedHashMap<String, String>>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val statement = conn.createStatement()
            val hasResultSet = statement.execute(query)

            if (hasResultSet) {
                val resultSet = statement.resultSet
                val metaData = resultSet.metaData
                val columnCount = metaData.columnCount
                val results = mutableListOf<LinkedHashMap<String, String>>()

                while (resultSet.next()) {
                    val row = LinkedHashMap<String, String>()
                    for (i in 1..columnCount) {
                        val colName = metaData.getColumnName(i)
                        val value = resultSet.getString(i) ?: "[NULL]"
                        row[colName] = value
                    }
                    results.add(row)
                }
                resultSet.close()
                statement.close()
                Result.success(results)
            } else {
                val updateCount = statement.updateCount
                val resultRow = LinkedHashMap<String, String>()
                resultRow["Resultado"] = "$updateCount fila(s) afectada(s)"
                statement.close()
                Result.success(listOf(resultRow))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Obtiene información del servidor conectado.
     */
    suspend fun getServerInfo(): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        try {
            val conn = requireConnection()
            val info = mutableMapOf<String, String>()
            val stmt = conn.createStatement()
            val rs = stmt.executeQuery("SELECT version()")
            if (rs.next()) {
                info["version"] = rs.getString(1)
            }
            rs.close()
            
            val rs2 = stmt.executeQuery("SELECT current_database(), current_user, inet_server_addr()::text, inet_server_port()")
            if (rs2.next()) {
                info["database"] = rs2.getString(1) ?: ""
                info["user"] = rs2.getString(2) ?: ""
                info["server_addr"] = rs2.getString(3) ?: "localhost"
                info["server_port"] = rs2.getString(4) ?: "5432"
            }
            rs2.close()
            stmt.close()
            Result.success(info)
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

    // ---- Private helpers ----

    private fun requireConnection(): Connection {
        return connection?.takeIf { !it.isClosed }
            ?: throw IllegalStateException("No hay conexión activa a la Base de Datos")
    }

    private fun getPrimaryKeyColumns(conn: Connection, schema: String, table: String): List<String> {
        val query = """
            SELECT kcu.column_name
            FROM information_schema.table_constraints tc
            JOIN information_schema.key_column_usage kcu
                ON tc.constraint_name = kcu.constraint_name
                AND tc.table_schema = kcu.table_schema
            WHERE tc.constraint_type = 'PRIMARY KEY'
                AND tc.table_schema = ?
                AND tc.table_name = ?
            ORDER BY kcu.ordinal_position
        """.trimIndent()
        val stmt = conn.prepareStatement(query)
        stmt.setString(1, schema)
        stmt.setString(2, table)
        val rs = stmt.executeQuery()
        val pks = mutableListOf<String>()
        while (rs.next()) {
            pks.add(rs.getString("column_name"))
        }
        rs.close()
        stmt.close()
        return pks
    }

    private fun executeSelectQuery(conn: Connection, query: String): Result<List<LinkedHashMap<String, String>>> {
        val stmt = conn.createStatement()
        val rs = stmt.executeQuery(query)
        val metaData = rs.metaData
        val columnCount = metaData.columnCount
        val results = mutableListOf<LinkedHashMap<String, String>>()
        while (rs.next()) {
            val row = LinkedHashMap<String, String>()
            for (i in 1..columnCount) {
                row[metaData.getColumnName(i)] = rs.getString(i) ?: "[NULL]"
            }
            results.add(row)
        }
        rs.close()
        stmt.close()
        return Result.success(results)
    }
}
