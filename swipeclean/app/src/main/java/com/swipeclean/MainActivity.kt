package com.swipeclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.swipeclean.data.MediaStoreGallery
import com.swipeclean.data.SharedPrefs
import com.swipeclean.ui.App
import com.swipeclean.ui.SwipeTheme
import com.swipeclean.ui.SwipeViewModel
import com.swipeclean.util.Access
import com.swipeclean.util.mediaAccess

class MainActivity : ComponentActivity() {

    private val vm: SwipeViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as SwipeCleanApp
                SwipeViewModel(MediaStoreGallery(contentResolver), app.db.dao(), SharedPrefs(app))
            }
        }
    }

    // Se vuelve a leer al volver de Ajustes, por si el usuario cambió el permiso allí.
    private var access by mutableStateOf(Access.NONE)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        access = mediaAccess()
        setContent {
            SwipeTheme { App(vm, access, refreshAccess = { access = mediaAccess() }) }
        }
    }

    override fun onResume() {
        super.onResume()
        access = mediaAccess()
    }
}
