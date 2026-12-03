package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.SoundFxPlayer
import com.example.data.CloudMetroRepository
import com.example.data.PlayerProfileEntity
import com.example.ui.MetroViewModel
import com.example.ui.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MissionsScreen
import com.example.ui.screens.PlayScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.IndigoNight
import com.example.ui.theme.IndigoSurface
import com.example.ui.theme.MetroDashTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_HOME = "home"
private const val ROUTE_SHOP = "shop"
private const val ROUTE_MISSIONS = "missions"
private const val ROUTE_PLAY = "play"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MetroDashTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Pelari Metro"
        key(uid) {
            AuthenticatedMetroDash(
                currentUserId = uid,
                currentUserDisplayName = displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedMetroDash(
    currentUserId: String,
    currentUserDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MetroViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MetroViewModel(
                    repository = CloudMetroRepository(db = db),
                    currentUserId = currentUserId,
                    currentUserDisplayName = currentUserDisplayName,
                    soundFx = SoundFxPlayer()
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val missionsState by viewModel.missionsState.collectAsStateWithLifecycle()
    val personalRunsState by viewModel.personalRunsState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val initError by viewModel.initError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val profile = (profileState as? UiState.Success)?.data ?: PlayerProfileEntity()
    val missions = (missionsState as? UiState.Success)?.data.orEmpty()
    val readyMissionsCount = missions.count { !it.isClaimed && it.currentProgress >= it.targetValue }
    val showBottomBar = currentRoute != ROUTE_PLAY

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = IndigoNight,
        contentWindowInsets = if (showBottomBar) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = IndigoSurface) {
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_HOME,
                        onClick = {
                            navController.navigate(ROUTE_HOME) {
                                popUpTo(ROUTE_HOME) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_HOME) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.nav_home)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_home)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IndigoNight,
                            selectedTextColor = ElectricCyan,
                            indicatorColor = ElectricCyan,
                            unselectedIconColor = Color(0xFFB4C0E0),
                            unselectedTextColor = Color(0xFFB4C0E0)
                        ),
                        modifier = Modifier.testTag("nav_home_tab")
                    )
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_SHOP,
                        onClick = {
                            navController.navigate(ROUTE_SHOP) {
                                popUpTo(ROUTE_HOME)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_SHOP) Icons.Filled.Storefront else Icons.Outlined.Storefront,
                                contentDescription = stringResource(R.string.nav_shop)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_shop)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IndigoNight,
                            selectedTextColor = ElectricCyan,
                            indicatorColor = ElectricCyan,
                            unselectedIconColor = Color(0xFFB4C0E0),
                            unselectedTextColor = Color(0xFFB4C0E0)
                        ),
                        modifier = Modifier.testTag("nav_shop_tab")
                    )
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_MISSIONS,
                        onClick = {
                            navController.navigate(ROUTE_MISSIONS) {
                                popUpTo(ROUTE_HOME)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_MISSIONS) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                                contentDescription = stringResource(R.string.nav_missions)
                            )
                        },
                        label = {
                            val label = stringResource(R.string.nav_missions)
                            Text(if (readyMissionsCount > 0) "$label ($readyMissionsCount)" else label)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IndigoNight,
                            selectedTextColor = ElectricCyan,
                            indicatorColor = ElectricCyan,
                            unselectedIconColor = Color(0xFFB4C0E0),
                            unselectedTextColor = Color(0xFFB4C0E0)
                        ),
                        modifier = Modifier.testTag("nav_missions_tab")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                initError != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(initError ?: "", color = DangerRed)
                        Button(onClick = viewModel::retryInitialization) {
                            Text("Coba Lagi")
                        }
                    }
                }
                profileState is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                }
                profileState is UiState.Error -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text((profileState as UiState.Error).message, color = DangerRed)
                        Button(onClick = viewModel::retryInitialization) {
                            Text("Coba Lagi")
                        }
                    }
                }
                else -> {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                profile = profile,
                                playerName = currentUserDisplayName,
                                readyMissionsCount = readyMissionsCount,
                                onPlayClick = { navController.navigate(ROUTE_PLAY) },
                                onToggleSound = viewModel::toggleSound,
                                onToggleHaptics = viewModel::toggleHaptics,
                                onSignOutClick = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                        composable(ROUTE_SHOP) {
                            ShopScreen(
                                profile = profile,
                                onSelectOrBuyCharacter = viewModel::selectOrBuyCharacter,
                                onSelectOrBuyBoard = viewModel::selectOrBuyBoard,
                                onBuyHoverboardCharge = viewModel::buyHoverboardCharge,
                                onUpgradePowerUp = viewModel::upgradePowerUp
                            )
                        }
                        composable(ROUTE_MISSIONS) {
                            MissionsScreen(
                                profile = profile,
                                currentUserId = currentUserId,
                                missionsState = missionsState,
                                personalRunsState = personalRunsState,
                                leaderboardState = leaderboardState,
                                onClaimMission = viewModel::claimMission
                            )
                        }
                        composable(ROUTE_PLAY) {
                            PlayScreen(
                                profile = profile,
                                viewModel = viewModel,
                                onExitHome = {
                                    navController.popBackStack(ROUTE_HOME, inclusive = false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
