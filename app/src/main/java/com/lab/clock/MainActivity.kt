package com.lab.clock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.lab.clock.data.WidgetSync
import com.lab.clock.ui.LabClockScreen
import com.lab.clock.ui.MainViewModel
import com.lab.clock.ui.theme.LabClockTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        setContent {
            LabClockTheme {
                LabClockScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDate()
        WidgetSync.requestUpdate(this)
    }
}
