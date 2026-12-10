package com.looper.music

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.ui.LooperApp
import com.looper.music.ui.MainViewModel
import kotlin.system.exitProcess

sealed interface AppInitState {
    data object Loading : AppInitState
    data object Ready : AppInitState
    data class Error(val error: String, val stackTrace: String? = null) : AppInitState
}

/**
 * Root application composable matching Flutter's `MyApp` (`lib/main.dart`):
 * handles pre-app loading, crash recovery fallback, and the main [LooperApp] host.
 */
@Composable
fun MyApp(
    viewModel: MainViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    initState: AppInitState = AppInitState.Ready,
) {
    when (initState) {
        AppInitState.Loading -> {
            MaterialTheme(
                colorScheme = darkColorScheme(primary = Color(0xFF673AB7)), // Colors.deepPurple fallback
            ) {
                PreAppLoadingScreenContent()
            }
        }

        is AppInitState.Error -> {
            LoggerHelper.write(
                "Error during app initialization: ${initState.error}",
                stackTrace = initState.stackTrace,
            )
            CrashRecoveryScreen(
                error = initState.error,
                stackTrace = initState.stackTrace,
            )
        }

        AppInitState.Ready -> {
            LooperApp(
                viewModel = viewModel,
                hasAudioPermission = hasAudioPermission,
                onRequestAudioPermission = onRequestAudioPermission,
            )
        }
    }
}

@Composable
fun PreAppLoadingScreenContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.Warm0F),
    )
}

@Composable
fun LooperStyledSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        snackbarData = snackbarData,
        modifier = modifier.border(
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            shape = RoundedCornerShape(AppRadius.lg),
        ),
        shape = RoundedCornerShape(AppRadius.lg),
        containerColor = Color.Black.copy(alpha = 0.9f),
        contentColor = Color.White,
        actionColor = MaterialTheme.colorScheme.primary,
        dismissActionContentColor = Color.White.copy(alpha = 0.70f),
    )
}

@Composable
fun CrashRecoveryScreen(
    error: String,
    stackTrace: String? = null,
    onRestart: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var savedPath by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(true) }

    LaunchedEffect(error, stackTrace) {
        isSaving = true
        savedPath = LoggerHelper.saveCrashLog(context, error, stackTrace)
        isSaving = false
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F0F1A)),
            contentAlignment = Alignment.Center,
        ) {
            val cardShape = RoundedCornerShape(AppRadius.xxxl)
            Column(
                modifier = Modifier
                    .widthIn(max = 450.dp)
                    .padding(AppSpacing.s24)
                    .shadow(
                        elevation = 16.dp,
                        shape = cardShape,
                        ambientColor = Color.Black.copy(alpha = 0.4f),
                        spotColor = Color.Black.copy(alpha = 0.4f),
                    )
                    .clip(cardShape)
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), cardShape)
                    .padding(AppSpacing.s24),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = AppColors.Red,
                    modifier = Modifier.size(64.dp),
                )
                Spacer(modifier = Modifier.height(AppSpacing.s16))
                Text(
                    text = stringResource(R.string.appCrashedTitle),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(AppSpacing.s8))
                Text(
                    text = stringResource(R.string.appCrashedDesc),
                    textAlign = TextAlign.Center,
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(AppSpacing.s16))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                        .clip(RoundedCornerShape(AppRadius.lg))
                        .background(Color.Black.copy(alpha = 0.38f))
                        .padding(AppSpacing.s12)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = stringResource(R.string.appCrashedDetails),
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.70f),
                    )
                }
                Spacer(modifier = Modifier.height(AppSpacing.s16))
                if (isSaving) {
                    CircularProgressIndicator()
                } else {
                    if (savedPath.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.crashReportSaved),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            color = Color(0xFFB4BEFE),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = AppSpacing.s12),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (savedPath.isNotEmpty()) {
                            Button(
                                onClick = { LoggerHelper.shareCrashLog(context, savedPath) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF6C7086),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.s8))
                                Text(text = stringResource(R.string.shareLog))
                            }
                        }
                        Button(
                            onClick = {
                                if (onRestart != null) {
                                    onRestart()
                                } else {
                                    val launch = context.packageManager
                                        .getLaunchIntentForPackage(context.packageName)
                                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                    if (launch != null) {
                                        context.startActivity(launch)
                                    }
                                    (context as? Activity)?.finishAffinity()
                                    exitProcess(0)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Red,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.s8))
                            Text(text = stringResource(R.string.restartApp))
                        }
                    }
                }
            }
        }
    }
}
