package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.engine.HmodPackager
import com.example.ui.BuildsScreen
import com.example.ui.CodeStudioScreen
import com.example.ui.ConverterScreen
import com.example.ui.MainViewModel
import com.example.ui.StarlingDocsScreen
import com.example.ui.theme.StarlingForgeTheme

private enum class ForgeDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CONVERTER("converter", R.string.nav_converter, Icons.Rounded.Transform, Icons.Outlined.Transform),
    STUDIO("code_studio", R.string.nav_templates, Icons.Rounded.Code, Icons.Outlined.Code),
    BUILDS("builds", R.string.nav_builds, Icons.Rounded.Inventory2, Icons.Outlined.Inventory2),
    DOCS("starling_docs", R.string.nav_docs, Icons.Rounded.Description, Icons.Outlined.Description)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StarlingForgeTheme {
                StarlingForgeApp()
            }
        }
    }
}

@Composable
fun StarlingForgeApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedBuilds by viewModel.savedBuilds.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingExportSourcePath by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importModFromUri(uri)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val src = pendingExportSourcePath
        if (destUri != null && src != null) {
            viewModel.exportBuildToUri(src, destUri)
        }
        pendingExportSourcePath = null
    }

    val shareHmod: (String) -> Unit = { path ->
        val shareUri = HmodPackager.getShareableUri(context, path)
        if (shareUri != null) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Compartir paquete .hmod"))
        }
    }

    val triggerExport: (String, String) -> Unit = { sourcePath, suggestedName ->
        pendingExportSourcePath = sourcePath
        exportLauncher.launch(suggestedName)
    }

    val feedbackMessage = uiState.errorMessage ?: uiState.statusMessage
    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            viewModel.clearStatusMessages()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ForgeDestination.CONVERTER.route

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        ForgeDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ForgeDestination.CONVERTER.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                                icon = {
                                    if (dest == ForgeDestination.BUILDS && savedBuilds.isNotEmpty()) {
                                        BadgedBox(badge = { Badge { Text(savedBuilds.size.toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        ForgeDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ForgeDestination.CONVERTER.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ForgeDestination.CONVERTER.route,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    ) {
                        composable(ForgeDestination.CONVERTER.route) {
                            ConverterScreen(
                                uiState = uiState,
                                onImportModClick = {
                                    importLauncher.launch(
                                        arrayOf(
                                            "application/java-archive",
                                            "application/zip",
                                            "application/octet-stream",
                                            "text/*",
                                            "*/*"
                                        )
                                    )
                                },
                                onSelectTemplate = viewModel::loadTemplate,
                                onSelectTargetMode = viewModel::selectTargetMode,
                                onSelectVersionProfile = viewModel::selectVersionProfile,
                                onCompileClick = viewModel::compileToHmod,
                                onExportHmodClick = triggerExport,
                                onShareHmodClick = shareHmod,
                                onSelectOutputFile = viewModel::selectOutputFile,
                                onOpenCodeStudio = {
                                    navController.navigate(ForgeDestination.STUDIO.route) {
                                        popUpTo(ForgeDestination.CONVERTER.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }

                        composable(ForgeDestination.STUDIO.route) {
                            CodeStudioScreen(
                                uiState = uiState,
                                onSelectTemplate = viewModel::loadTemplate,
                                onUpdateSourceCode = viewModel::updateEditableSourceCode,
                                onUpdateGeneratedFile = viewModel::updateEditableGeneratedFile,
                                onCompileClick = {
                                    viewModel.compileToHmod()
                                    navController.navigate(ForgeDestination.CONVERTER.route) {
                                        popUpTo(ForgeDestination.CONVERTER.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }

                        composable(ForgeDestination.BUILDS.route) {
                            BuildsScreen(
                                builds = savedBuilds,
                                onExportBuild = triggerExport,
                                onShareBuild = shareHmod,
                                onDeleteBuild = viewModel::deleteSavedBuild,
                                onGoToConverter = {
                                    navController.navigate(ForgeDestination.CONVERTER.route) {
                                        popUpTo(ForgeDestination.CONVERTER.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }

                        composable(ForgeDestination.DOCS.route) {
                            StarlingDocsScreen()
                        }
                    }
                }
            }
        }
    }
}
