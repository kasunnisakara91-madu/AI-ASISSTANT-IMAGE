package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ImageSourcePickerSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.GeneratorScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AIAssistantTheme
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.viewmodel.ImageStudioViewModel
import com.example.ui.viewmodel.StudioDestination
import com.example.ui.viewmodel.StudioEffect

private enum class PickerTarget {
  GENERATOR_REF,
  EDITOR_SOURCE,
}

private data class NavTab(
  val destination: StudioDestination,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val studioTabs =
  listOf(
    NavTab(StudioDestination.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(StudioDestination.GENERATOR, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(StudioDestination.EDITOR, Icons.Rounded.AutoFixHigh, Icons.Outlined.AutoFixHigh),
    NavTab(StudioDestination.HISTORY, Icons.Rounded.Collections, Icons.Outlined.Collections),
    NavTab(StudioDestination.SETTINGS, Icons.Rounded.Settings, Icons.Outlined.Settings),
  )

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      AIAssistantTheme {
        AIAssistantStudioApp()
      }
    }
  }
}

@Composable
fun AIAssistantStudioApp(viewModel: ImageStudioViewModel = viewModel()) {
  val context = LocalContext.current
  val navController = rememberNavController()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: StudioDestination.HOME.route

  var activePickerTarget by remember { mutableStateOf<PickerTarget?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        when (activePickerTarget) {
          PickerTarget.EDITOR_SOURCE -> viewModel.loadEditorImageFromUri(uri)
          else -> viewModel.addReferenceImageFromUri(uri)
        }
      }
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        when (activePickerTarget) {
          PickerTarget.EDITOR_SOURCE -> viewModel.loadEditorImageFromUri(uri)
          else -> viewModel.addReferenceImageFromUri(uri)
        }
      }
    }

  val cameraCaptureLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
      val uri = pendingCameraUri
      if (success && uri != null) {
        when (activePickerTarget) {
          PickerTarget.EDITOR_SOURCE -> viewModel.loadEditorImageFromUri(uri)
          else -> viewModel.addReferenceImageFromUri(uri)
        }
      }
    }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        val uri = viewModel.createCameraUri()
        pendingCameraUri = uri
        cameraCaptureLauncher.launch(uri)
      } else {
        Toast.makeText(context, "Camera permission is required to capture a photo.", Toast.LENGTH_SHORT).show()
      }
    }

  fun launchCameraCapture(target: PickerTarget) {
    activePickerTarget = target
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      val uri = viewModel.createCameraUri()
      pendingCameraUri = uri
      cameraCaptureLauncher.launch(uri)
    } else {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  fun navigateTab(destination: StudioDestination) {
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is StudioEffect.NavigateTo -> {
          if (effect.destination == StudioDestination.RESULTS) {
            navController.navigate(StudioDestination.RESULTS.route) { launchSingleTop = true }
          } else {
            navigateTab(effect.destination)
          }
        }
        is StudioEffect.ShowToast -> {
          Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
        }
        is StudioEffect.LaunchShare -> {
          context.startActivity(android.content.Intent.createChooser(effect.intent, "Share AI Image"))
        }
      }
    }
  }

  var showPickerSheetFor by remember { mutableStateOf<PickerTarget?>(null) }

  if (showPickerSheetFor != null) {
    val target = showPickerSheetFor!!
    ImageSourcePickerSheet(
      onDismiss = { showPickerSheetFor = null },
      onPickGallery = {
        activePickerTarget = target
        photoPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      onPickFile = {
        activePickerTarget = target
        filePickerLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
      },
      onOpenCamera = { launchCameraCapture(target) },
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = ObsidianBg,
      contentWindowInsets = WindowInsets.safeDrawing,
      bottomBar = {
        if (!useNavRail && currentRoute != StudioDestination.RESULTS.route) {
          NavigationBar(containerColor = SurfaceDark, tonalElevation = 0.dp) {
            studioTabs.forEach { tab ->
              val selected = currentRoute == tab.destination.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTab(tab.destination) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.destination.label,
                  )
                },
                label = { Text(tab.destination.label) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = NeonCyan,
                    selectedTextColor = TextPrimary,
                    indicatorColor = VioletContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail) {
          NavigationRail(containerColor = SurfaceDark) {
            studioTabs.forEach { tab ->
              val selected = currentRoute == tab.destination.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTab(tab.destination) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.destination.label,
                  )
                },
                label = { Text(tab.destination.label) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = NeonCyan,
                    selectedTextColor = TextPrimary,
                    indicatorColor = VioletContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          NavHost(
            navController = navController,
            startDestination = StudioDestination.HOME.route,
          ) {
            composable(StudioDestination.HOME.route) {
              HomeScreen(
                uiState = uiState,
                onPromptChange = viewModel::updatePrompt,
                onClearPrompt = viewModel::clearPrompt,
                onOpenImagePicker = { showPickerSheetFor = PickerTarget.GENERATOR_REF },
                onRemoveReference = viewModel::removeReferenceImage,
                onGenerateClick = { viewModel.generateImages(navigateToResultsOnSuccess = true) },
                onOpenGenerator = { navigateTab(StudioDestination.GENERATOR) },
                onOpenEditor = { navigateTab(StudioDestination.EDITOR) },
                onOpenHistory = { navigateTab(StudioDestination.HISTORY) },
                onOpenHistoryItem = viewModel::openHistoryItemInResults,
                onOpenSettings = { navigateTab(StudioDestination.SETTINGS) },
                onDismissError = viewModel::dismissError,
              )
            }

            composable(StudioDestination.GENERATOR.route) {
              GeneratorScreen(
                uiState = uiState,
                onPromptChange = viewModel::updatePrompt,
                onClearPrompt = viewModel::clearPrompt,
                onSelectStyle = viewModel::selectStyle,
                onCustomStyleChange = viewModel::updateCustomStyleText,
                onSelectAspectRatio = viewModel::selectAspectRatio,
                onSelectQuality = viewModel::selectQuality,
                onSelectCount = viewModel::selectImageCount,
                onTogglePreserveDetails = viewModel::setPreserveDetails,
                onOpenImagePicker = { showPickerSheetFor = PickerTarget.GENERATOR_REF },
                onRemoveReference = viewModel::removeReferenceImage,
                onClearReferences = viewModel::clearReferenceImages,
                onGenerateClick = { viewModel.generateImages(navigateToResultsOnSuccess = true) },
                onOpenSettings = { navigateTab(StudioDestination.SETTINGS) },
                onDismissError = viewModel::dismissError,
              )
            }

            composable(StudioDestination.EDITOR.route) {
              EditorScreen(
                uiState = uiState,
                onSelectEditorImage = { showPickerSheetFor = PickerTarget.EDITOR_SOURCE },
                onEditInstructionChange = viewModel::updateEditInstruction,
                onTogglePreserveDetails = viewModel::setPreserveDetails,
                onSelectChainItem = viewModel::openInEditor,
                onApplyEdit = viewModel::applyImageEdit,
                onOpenSettings = { navigateTab(StudioDestination.SETTINGS) },
                onDismissError = viewModel::dismissError,
              )
            }

            composable(StudioDestination.RESULTS.route) {
              ResultsScreen(
                uiState = uiState,
                onSelectIndex = viewModel::selectResultIndex,
                onDownload = viewModel::downloadImage,
                onShare = viewModel::shareImage,
                onEdit = viewModel::openInEditor,
                onRegenerate = viewModel::regenerateItem,
                onCopyPromptToast = {
                  Toast.makeText(context, "Prompt copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                onBack = { navController.popBackStack() },
                onOpenSettings = { navigateTab(StudioDestination.SETTINGS) },
                onDismissError = viewModel::dismissError,
              )
            }

            composable(StudioDestination.HISTORY.route) {
              HistoryScreen(
                uiState = uiState,
                onOpenInResults = viewModel::openHistoryItemInResults,
                onEditItem = viewModel::openInEditor,
                onRegenerateItem = viewModel::regenerateItem,
                onDownloadItem = viewModel::downloadImage,
                onDeleteItem = viewModel::deleteHistoryItem,
              )
            }

            composable(StudioDestination.SETTINGS.route) {
              SettingsScreen(
                uiState = uiState,
                onSaveBackendUrl = viewModel::saveBackendUrl,
                onTestBackendHealth = viewModel::testBackendHealth,
                onSaveImageModel = viewModel::updateImageModel,
                onSaveEditModel = viewModel::updateEditModel,
                onClearHistory = viewModel::clearAllHistory,
              )
            }
          }
        }
      }
    }
  }
}
