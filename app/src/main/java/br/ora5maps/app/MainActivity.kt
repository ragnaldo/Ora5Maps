package br.ora5maps.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import br.ora5maps.app.ui.Ora5NavHost
import br.ora5maps.app.ui.theme.Ora5Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Ora5Theme { Ora5NavHost() } }
    }
}
