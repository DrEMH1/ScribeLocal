package com.scribelocal.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.scribelocal.presentation.home.HomeScreen
import com.scribelocal.presentation.notedetail.NoteDetailScreen
import com.scribelocal.presentation.recording.RecordingScreen
import com.scribelocal.presentation.settings.SettingsScreen

object Routes {
    const val ARG_ID = "id"
    const val HOME = "home"
    const val RECORDING = "recording"
    const val NOTE = "note/{$ARG_ID}"
    const val SETTINGS = "settings"
    fun note(id: Long) = "note/$id"
}

@Composable
fun ScribeNavGraph() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onStartRecording = { nav.navigate(Routes.RECORDING) },
                onOpenNote = { nav.navigate(Routes.note(it)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.RECORDING) {
            RecordingScreen(
                onBack = { nav.popBackStack() },
                onSaved = { id ->
                    nav.navigate(Routes.note(id)) {
                        popUpTo(Routes.HOME) { inclusive = false }
                    }
                }
            )
        }
        composable(
            Routes.NOTE,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })
        ) {
            NoteDetailScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}
