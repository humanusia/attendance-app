package com.attendance.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.attendance.app.ui.screen.AdminDashboardScreen
import com.attendance.app.ui.screen.EmployeeDashboardScreen
import com.attendance.app.ui.screen.LoginScreen
import com.attendance.app.viewmodel.AdminViewModel
import com.attendance.app.viewmodel.AuthViewModel
import com.attendance.app.viewmodel.EmployeeViewModel

object Routes {
    const val LOGIN = "login"
    const val EMPLOYEE_DASHBOARD = "employee_dashboard"
    const val ADMIN_DASHBOARD = "admin_dashboard"
}

@Composable
fun AppNavGraph(
    navController: NavHostController,
    authViewModel: AuthViewModel = viewModel()
) {
    NavHost(
        navController = navController,
        startDestination = Routes.LOGIN
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                authViewModel = authViewModel,
                onLoginSuccess = { destination ->
                    navController.navigate(destination) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.EMPLOYEE_DASHBOARD) {
            val employeeViewModel: EmployeeViewModel = viewModel()
            EmployeeDashboardScreen(
                viewModel = employeeViewModel,
                onLogout = {
                    authViewModel.logout()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.ADMIN_DASHBOARD) {
            val adminViewModel: AdminViewModel = viewModel()
            AdminDashboardScreen(
                viewModel = adminViewModel,
                onLogout = {
                    authViewModel.logout()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
    }
}
