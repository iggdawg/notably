package com.vibes.notably

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.vibes.notably.ui.main.MainScreen

@Composable
fun MainNavigation(
  initialDiscoveryId: String? = null,
  sharedImageUri: Uri? = null,
) {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(
            onItemClick = { navKey -> backStack.add(navKey) },
            initialDiscoveryId = initialDiscoveryId,
            sharedImageUri = sharedImageUri,
          )
        }
      },
  )
}
