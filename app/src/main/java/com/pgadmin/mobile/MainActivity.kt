package com.pgadmin.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pgadmin.mobile.ui.navigation.PgAdminNavGraph
import com.pgadmin.mobile.ui.theme.DarkBackground
import com.pgadmin.mobile.ui.theme.PgAdminTheme
import com.pgadmin.mobile.viewmodel.ConnectionViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PgAdminTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DarkBackground
                ) {
                    val connectionViewModel: ConnectionViewModel = viewModel()
                    PgAdminNavGraph(connectionViewModel = connectionViewModel)
                }
            }
        }
    }
}
