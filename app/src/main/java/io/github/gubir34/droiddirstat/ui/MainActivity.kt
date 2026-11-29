package io.github.gubir34.droiddirstat.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val start = intent?.data?.path
        setContent {
            DroidDirStatTheme { App(vm) }
        }
        vm.refreshAccess()
        if (savedInstanceState == null && start != null && vm.hasAccess) vm.startScan(start)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAccess()
    }
}

@Composable
fun App(vm: AppViewModel) {
    when {
        vm.progress != null -> {
            BackHandler { vm.cancelScan() }
            ScanningScreen(vm)
        }

        vm.root == null -> HomeScreen(vm)
        vm.tool != Tool.NONE -> {
            BackHandler { vm.closeTool() }
            ToolScreen(vm)
        }

        else -> {
            BackHandler { if (!vm.up()) vm.closeScan() }
            ResultScreen(vm)
        }
    }
}
