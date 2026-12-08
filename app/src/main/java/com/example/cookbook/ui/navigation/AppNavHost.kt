package com.example.cookbook.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.cookbook.di.SessionEntryPoint
import com.example.cookbook.domain.usecase.ObserveSessionExpiredUseCase
import com.example.cookbook.ui.auth.LoginScreen
import com.example.cookbook.ui.auth.LoginViewModel
import com.example.cookbook.ui.auth.RegisterScreen
import com.example.cookbook.ui.auth.RegisterViewModel
import com.example.cookbook.ui.contact.ContactScreen
import com.example.cookbook.ui.contact.ContactViewModel
import com.example.cookbook.ui.recipes.CameraScreen
import com.example.cookbook.ui.recipes.CameraViewModel
import com.example.cookbook.ui.recipes.CookingModeScreen
import com.example.cookbook.ui.recipes.CookingModeViewModel
import com.example.cookbook.ui.recipes.RecipeDetailScreen
import com.example.cookbook.ui.recipes.RecipeDetailViewModel
import com.example.cookbook.ui.recipes.RecipeFormScreen
import com.example.cookbook.ui.recipes.RecipeFormViewModel
import com.example.cookbook.ui.recipes.RecipeListScreen
import com.example.cookbook.ui.recipes.RecipeListViewModel
import dagger.hilt.android.EntryPointAccessors

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    startDestination: String = Screen.Login.route,
    navController: NavHostController = rememberNavController(),
    observeSessionExpiredUseCase: ObserveSessionExpiredUseCase? = null
) {
    val context = LocalContext.current
    val sessionUseCase = observeSessionExpiredUseCase ?: remember(context) {
        try {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                SessionEntryPoint::class.java
            ).observeSessionExpiredUseCase()
        } catch (_: Exception) {
            null
        }
    }

    if (sessionUseCase != null) {
        LaunchedEffect(sessionUseCase) {
            sessionUseCase().collect {
                val currentRoute = navController.currentBackStackEntry?.destination?.route
                if (currentRoute != Screen.Login.route) {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Login.route) {
            val loginViewModel: LoginViewModel = hiltViewModel()
            LoginScreen(
                viewModel = loginViewModel,
                onNavigateToRegister = {
                    navController.navigate(Screen.Register.route)
                },
                onLoginSuccess = {
                    navController.navigate(Screen.RecipeList.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Register.route) {
            val registerViewModel: RegisterViewModel = hiltViewModel()
            RegisterScreen(
                viewModel = registerViewModel,
                onNavigateBackToLogin = {
                    navController.popBackStack()
                },
                onRegisterSuccess = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.RecipeList.route) {
            val recipeListViewModel: RecipeListViewModel = hiltViewModel()
            RecipeListScreen(
                viewModel = recipeListViewModel,
                onRecipeClick = { recipeId ->
                    navController.navigate(Screen.RecipeDetail.createRoute(recipeId))
                },
                onCreateRecipeClick = {
                    navController.navigate(Screen.RecipeCreate.route)
                },
                onContactClick = {
                    navController.navigate(Screen.Contact.route)
                },
                onLogout = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = Screen.RecipeDetail.route,
            arguments = listOf(
                navArgument("recipeId") { type = NavType.IntType }
            )
        ) {
            val detailViewModel: RecipeDetailViewModel = hiltViewModel()
            RecipeDetailScreen(
                viewModel = detailViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onEditRecipe = { id ->
                    if (detailViewModel.uiState.value.permissions.canEditRecipe) {
                        navController.navigate(Screen.RecipeEdit.createRoute(id))
                    } else {
                        detailViewModel.onUnauthorizedEditAttempt()
                    }
                },
                onRecipeDeleted = {
                    navController.popBackStack()
                },
                onNavigateToCookingMode = { id ->
                    navController.navigate(Screen.CookingMode.createRoute(id))
                }
            )
        }

        composable(
            route = Screen.CookingMode.route,
            arguments = listOf(
                navArgument("recipeId") { type = NavType.IntType }
            )
        ) {
            val cookingModeViewModel: CookingModeViewModel = hiltViewModel()
            CookingModeScreen(
                viewModel = cookingModeViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.RecipeCreate.route) { backStackEntry ->
            val formViewModel: RecipeFormViewModel = hiltViewModel()
            val capturedPath by backStackEntry.savedStateHandle
                .getStateFlow<String?>("captured_photo_path", null)
                .collectAsStateWithLifecycle()

            LaunchedEffect(capturedPath) {
                capturedPath?.let { path ->
                    formViewModel.onImagenUrlChange(path)
                    backStackEntry.savedStateHandle.remove<String>("captured_photo_path")
                }
            }

            RecipeFormScreen(
                viewModel = formViewModel,
                isEditMode = false,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onSaveSuccess = {
                    navController.popBackStack()
                },
                onNavigateToCamera = {
                    navController.navigate(Screen.Camera.route)
                }
            )
        }

        composable(
            route = Screen.RecipeEdit.route,
            arguments = listOf(
                navArgument("recipeId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val formViewModel: RecipeFormViewModel = hiltViewModel()
            val capturedPath by backStackEntry.savedStateHandle
                .getStateFlow<String?>("captured_photo_path", null)
                .collectAsStateWithLifecycle()

            LaunchedEffect(capturedPath) {
                capturedPath?.let { path ->
                    formViewModel.onImagenUrlChange(path)
                    backStackEntry.savedStateHandle.remove<String>("captured_photo_path")
                }
            }

            RecipeFormScreen(
                viewModel = formViewModel,
                isEditMode = true,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onSaveSuccess = {
                    navController.popBackStack()
                },
                onNavigateToCamera = {
                    navController.navigate(Screen.Camera.route)
                }
            )
        }

        composable(Screen.Camera.route) {
            val cameraViewModel: CameraViewModel = hiltViewModel()
            CameraScreen(
                viewModel = cameraViewModel,
                onPhotoCaptured = { photoPath ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("captured_photo_path", photoPath)
                    navController.popBackStack()
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Contact.route) {
            val contactViewModel: ContactViewModel = hiltViewModel()
            ContactScreen(
                viewModel = contactViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
