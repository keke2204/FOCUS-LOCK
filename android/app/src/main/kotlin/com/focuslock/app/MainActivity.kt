package com.focuslock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.focuslock.app.ui.FocusLockAppRoot
import com.focuslock.app.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val openSecurity = intent.getBooleanExtra(EXTRA_OPEN_SECURITY, false)
        setContent {
            FocusLockAppRoot(
                viewModel = viewModel,
                openSecurityInitially = openSecurity
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    companion object {
        const val EXTRA_OPEN_SECURITY = "extra_open_security"
    }
}
