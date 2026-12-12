package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.firebase.configureAppCheck
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ProjectWorkspaceScreen
import com.example.ui.screens.ProjectsHubScreen
import com.example.ui.theme.DocuForgeTheme
import com.example.viewmodel.DocuStudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge and render Auth-gated Compose root
        enableEdgeToEdge()
        setContent {
            DocuForgeTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            DocuStudioRoot(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email ?: "Creator"
            )
        }
    }
}

@Composable
private fun DocuStudioRoot(
    currentUserId: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DocuStudioViewModel = viewModel(
        key = currentUserId,
        factory = DocuStudioViewModel.provideFactory(context, currentUserId)
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()

    if (selectedProjectId == null) {
        ProjectsHubScreen(
            userDisplayName = userDisplayName,
            projectsState = projectsState,
            onOpenProject = { pid -> viewModel.selectProject(pid) },
            onCreateProject = { title, topic, angle, lang, tone ->
                viewModel.createProject(title, topic, angle, lang, tone) { _ -> }
            },
            onDeleteProject = { pid -> viewModel.deleteProject(pid) },
            onSignOut = {
                viewModel.musicEngine.stop()
                signOutUser(credentialManager, scope)
            }
        )
    } else {
        ProjectWorkspaceScreen(
            viewModel = viewModel,
            onBack = { viewModel.selectProject(null) }
        )
    }
}
