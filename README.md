# PgAdmin Mobile 📱🐘

Un cliente local de administración para PostgreSQL construido 100% de forma nativa en Android utilizando Jetpack Compose, Kotlin y MVVM Architecture.

## Características Técnicas
- **Arquitectura MVVM & Clean:** Separación estricta entre la UI (Compose) y la conexión de base de datos (Repository).
- **Asincronía Total:** Uso intensivo de Coroutines (`Dispatchers.IO`) para evitar que consultas largas congelen el Main Thread.
- **Renderizado Dinámico:** Generación de DataGrids dinámicos mediante `LazyColumn` y `LazyRow` procesando los `ResultSet` en tiempo de ejecución de JDBC.
- **Conexión Directa:** Interacción nativa con el driver org.postgresql:postgresql vía TCP/IP.

## Instrucciones para Android Studio
1. Abre Android Studio.
2. Selecciona *File > Open* y navega hasta esta carpeta.
3. El Gradle Wrapper se generará/detectará automáticamente.
4. Conecta tu emulador o dispositivo físico y ejecuta el proyecto (▶️).
