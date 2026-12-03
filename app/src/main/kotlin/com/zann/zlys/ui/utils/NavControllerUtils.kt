// NavControllerUtils.kt

package com.zann.zlys.ui.utils

import androidx.navigation.NavController
import com.zann.zlys.ui.screens.Screens

fun NavController.backToMain() {
    val mainRoutes = Screens.MainScreens.map { it.route }

    while (previousBackStackEntry != null &&
        currentBackStackEntry?.destination?.route !in mainRoutes
    ) {
        popBackStack()
    }
}
