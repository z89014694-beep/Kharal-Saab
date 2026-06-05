package com.example.ui.screens

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.ConversionStatus
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ProcessingMode

// Sophisticated Dark design theme colors
val DarkSlate = Color(0xFF121212)
val CardBackground = Color(0xFF1C1B1F)
val PrimaryAccent = Color(0xFFD0BCFF) // Purple Accent
val SecondaryAccent = Color(0xFFCAC4D0) // Secondary Lavender Accent
val HighlightPurple = Color(0xFFD0BCFF)
val ErrorRed = Color(0xFFF2B8B5) // M3 error red
val TextWhite = Color(0xFFE6E1E5)
val TextGray = Color(0xFF938F99)
val OutlineColor = Color(0xFF49454F) // Border color from Sophisticated Dark
val ButtonOnPrimary = Color(0xFF381E72) // Purple contrast button text color


@Composable
fun MainScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    onNavigateToHistory: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    
    val uiState by viewModel.uiState.collectAsState()
    val urlState by viewModel.inputUrl.collectAsState()
    val speedVal by viewModel.speedFactor.collectAsState()
    val mirrorVal by viewModel.mirrorVideo.collectAsState()
    val filterVal by viewModel.selectedFilter.collectAsState()
    val modeVal by viewModel.processingMode.collectAsState()
    val serverUrlVal by viewModel.serverUrl.collectAsState()
    val targetAspectRatioVal by viewModel.targetAspectRatio.collectAsState()

    var showServerSettings by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkSlate)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ShortsGen AI",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                    )
                    Text(
                        text = "PRO VIDEO ENGINE",
                        fontSize = 11.sp,
                        color = PrimaryAccent,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }

                // Quick buttons
                Row {
                    IconButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier
                            .testTag("history_nav_button")
                            .border(1.dp, OutlineColor, RoundedCornerShape(12.dp))
                            .background(CardBackground, RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = "Saved Library",
                            tint = PrimaryAccent
                        )
                    }
                    
                    Spacer(modifier = Modifier.width(10.dp))
                    
                    IconButton(
                        onClick = { showServerSettings = !showServerSettings },
                        modifier = Modifier
                            .testTag("settings_toggle_button")
                            .border(1.dp, OutlineColor, RoundedCornerShape(12.dp))
                            .background(CardBackground, RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Server endpoints",
                            tint = if (modeVal == ProcessingMode.SERVER_MODE) PrimaryAccent else Color.White
                        )
                    }
                }
            }

            // Mode Selector Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, OutlineColor, RoundedCornerShape(14.dp))
                    .background(CardBackground)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val demoWeight by animateFloatAsState(if (modeVal == ProcessingMode.DEMO_MODE) 1.05f else 0.95f)
                val serverWeight by animateFloatAsState(if (modeVal == ProcessingMode.SERVER_MODE) 1.05f else 0.95f)

                Box(
                    modifier = Modifier
                        .weight(demoWeight)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (modeVal == ProcessingMode.DEMO_MODE) PrimaryAccent else Color.Transparent)
                        .clickable { viewModel.setProcessingMode(ProcessingMode.DEMO_MODE) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Demo Play (Sandbox)",
                        color = if (modeVal == ProcessingMode.DEMO_MODE) ButtonOnPrimary else TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(serverWeight)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (modeVal == ProcessingMode.SERVER_MODE) PrimaryAccent else Color.Transparent)
                        .clickable { viewModel.setProcessingMode(ProcessingMode.SERVER_MODE) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "API Node (Production)",
                        color = if (modeVal == ProcessingMode.SERVER_MODE) ButtonOnPrimary else TextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Expandable Server config sheet
            AnimatedVisibility(
                visible = showServerSettings,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .background(CardBackground, RoundedCornerShape(16.dp))
                        .border(1.dp, OutlineColor, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "FastAPI Node Configuration",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    
                    OutlinedTextField(
                        value = serverUrlVal,
                        onValueChange = { viewModel.serverUrl.value = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_url_input"),
                        label = { Text("Server Instance URL", color = TextGray) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = DarkSlate,
                            unfocusedContainerColor = DarkSlate,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedIndicatorColor = PrimaryAccent,
                            unfocusedIndicatorColor = OutlineColor,
                            focusedLabelColor = PrimaryAccent,
                            unfocusedLabelColor = TextGray
                        ),
                        singleLine = true,
                        placeholder = { Text("https://your-app.onrender.com") }
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "Deployment script 'main.py' is generated in this workspace folder. Run on Render or Hugging Face for 100% free server-side FFmpeg compression.",
                        fontSize = 11.sp,
                        color = TextGray,
                        lineHeight = 15.sp
                    )
                }
            }

            // Main Input Field Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OutlineColor, RoundedCornerShape(18.dp))
                    .background(CardBackground, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Video Source URL",
                    fontSize = 14.sp,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = urlState,
                    onValueChange = { viewModel.inputUrl.value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_url_textfield"),
                    placeholder = { Text("Paste YouTube, Facebook, or Instagram link...", color = TextGray, fontSize = 13.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = DarkSlate,
                        unfocusedContainerColor = DarkSlate,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedIndicatorColor = PrimaryAccent,
                        unfocusedIndicatorColor = OutlineColor,
                        focusedLabelColor = PrimaryAccent,
                        unfocusedLabelColor = TextGray
                    ),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onAny = {
                            keyboardController?.hide()
                            viewModel.startConversion()
                        }
                    ),
                    trailingIcon = {
                        if (urlState.isNotEmpty()) {
                            IconButton(onClick = { viewModel.clearInput() }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextGray)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Quick paste action button
                    Button(
                        onClick = {
                            try {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                if (clipboard.hasPrimaryClip() && clipboard.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true) {
                                    val item = clipboard.primaryClip?.getItemAt(0)
                                    val text = item?.text?.toString() ?: ""
                                    viewModel.inputUrl.value = text
                                }
                            } catch (e: Exception) {
                                Log.e("MainScreen", "Clipboard access error: ${e.message}")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DarkSlate),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("paste_clipboard_button")
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = PrimaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste URL", color = TextWhite, fontSize = 12.sp)
                    }

                    // Alert indicating mode selected
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, PrimaryAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .background(PrimaryAccent.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (modeVal == ProcessingMode.DEMO_MODE) "Active: Client Simulation" else "Active: Live Render API",
                            color = PrimaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Processor AI Engine Tuning parameters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, OutlineColor, RoundedCornerShape(18.dp))
                    .background(CardBackground, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = PrimaryAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AI Anti-Copyright Tuning Engine",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }

                Divider(
                    color = DarkSlate,
                    thickness = 1.dp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                // Aspect Ratio Selector
                Text(
                    text = "Social Platform Framing: $targetAspectRatioVal",
                    color = TextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("9:16", "1:1").forEach { aspect ->
                        val isSelected = targetAspectRatioVal == aspect
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (isSelected) PrimaryAccent else OutlineColor,
                                    RoundedCornerShape(10.dp)
                                )
                                .background(if (isSelected) PrimaryAccent.copy(alpha = 0.15f) else DarkSlate)
                                .clickable { viewModel.targetAspectRatio.value = aspect }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (aspect == "9:16") Icons.Filled.StayCurrentPortrait else Icons.Filled.CropSquare,
                                    contentDescription = null,
                                    tint = if (isSelected) PrimaryAccent else TextGray,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (aspect == "9:16") "Portrait (Shorts/Reels)" else "Square (Post)",
                                    color = if (isSelected) Color.White else TextGray,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Mirror toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkSlate)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mirror Video Horizontal Flip", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Bypasses video pixel indexing limits", color = TextGray, fontSize = 11.sp)
                    }
                    Switch(
                        checked = mirrorVal,
                        onCheckedChange = { viewModel.mirrorVideo.value = it },
                        modifier = Modifier.testTag("mirror_toggle"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PrimaryAccent,
                            checkedTrackColor = PrimaryAccent.copy(alpha = 0.4f),
                            uncheckedThumbColor = TextGray,
                            uncheckedTrackColor = DarkSlate
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Algorithmic Speed Shifter Slider (1.00x - 1.10x)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkSlate)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Acoustic Speed-Shift Factor", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${"%.2f".format(speedVal)}x", color = PrimaryAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text(
                        "Alters video pace & audio Pitch safely to scramble content id fingerprints",
                        color = TextGray,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Slider(
                        value = speedVal,
                        onValueChange = { viewModel.speedFactor.value = it },
                        valueRange = 1.00f..1.10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryAccent,
                            activeTrackColor = PrimaryAccent,
                            inactiveTrackColor = CardBackground
                        ),
                        modifier = Modifier.testTag("speed_factor_slider")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Video LUT Filters Selection Row
                Text(
                    text = "Cinematic Anti-Detection Grading Lookup table",
                    color = TextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filterOptions = listOf("None", "Vibrant Pop", "Cinematic Warm", "Cosmic Contrast")
                    filterOptions.forEach { filter ->
                        val isSelected = filterVal == filter
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    1.dp,
                                    if (isSelected) PrimaryAccent else OutlineColor,
                                    RoundedCornerShape(8.dp)
                                )
                                .background(if (isSelected) PrimaryAccent.copy(alpha = 0.2f) else DarkSlate)
                                .clickable { viewModel.selectedFilter.value = filter }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter,
                                color = if (isSelected) PrimaryAccent else TextGray,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Heavy Action Button CTA to Kickoff Conversion
            Button(
                onClick = {
                    keyboardController?.hide()
                    viewModel.startConversion()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("convert_action_button")
                    .border(1.dp, OutlineColor, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryAccent,
                    contentColor = ButtonOnPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Celebration,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (modeVal == ProcessingMode.DEMO_MODE) "Generate Copyright-Free Reel" else "Convert to copyright-free Reel",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Floating Overlaid Realtime Progress card
        AnimatedVisibility(
            visible = uiState.status != ConversionStatus.IDLE,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable(enabled = uiState.status == ConversionStatus.FAILED || uiState.status == ConversionStatus.COMPLETED) {
                        viewModel.resetState() // Click overlay to dismiss once completed or failed
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .background(CardBackground, RoundedCornerShape(24.dp))
                        .border(1.dp, PrimaryAccent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (uiState.status) {
                        ConversionStatus.RUNNING -> {
                            CircularProgressIndicator(
                                color = PrimaryAccent,
                                strokeWidth = 5.dp,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("conversion_circular_indicator")
                            )

                            Spacer(modifier = Modifier.height(20.dp))
                            
                            Text(
                                text = "PROCESSING SHORTS",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            )
                            
                            Spacer(modifier = Modifier.height(4.dp))
                            
                            Text(
                                text = uiState.activeTitle,
                                color = TextGray,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // High-Fidelity Percentage representation
                            Text(
                                text = "${uiState.progress}% Completed",
                                color = PrimaryAccent,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Dynamic phase subtitles
                            Text(
                                text = uiState.message,
                                color = TextWhite,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.height(40.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            LinearProgressIndicator(
                                progress = uiState.progress / 100f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .testTag("conversion_linear_indicator"),
                                color = PrimaryAccent,
                                trackColor = DarkSlate
                            )
                        }

                        ConversionStatus.COMPLETED -> {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(40.dp))
                                    .background(PrimaryAccent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Success",
                                    tint = PrimaryAccent,
                                    modifier = Modifier.size(54.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "SAVED TO GALLERY!",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "The converted video has been successfully outputted and saved in your native Android Gallery roll ('Movies/AI_Shorts').",
                                color = TextGray,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            Button(
                                onClick = { viewModel.resetState() },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryAccent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("success_dismiss_button")
                            ) {
                                Text("Convert Another Video", color = DarkSlate, fontWeight = FontWeight.Bold)
                            }
                        }

                        ConversionStatus.FAILED -> {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(40.dp))
                                    .background(ErrorRed.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Error,
                                    contentDescription = "Failure",
                                    tint = ErrorRed,
                                    modifier = Modifier.size(54.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "CONVERSION FAILED",
                                color = ErrorRed,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = uiState.message,
                                color = TextWhite,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(bottom = 16.dp)
                            )

                            Button(
                                onClick = { viewModel.resetState() },
                                colors = ButtonDefaults.buttonColors(containerColor = CardBackground),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ErrorRed, RoundedCornerShape(12.dp))
                                    .testTag("error_dismiss_button")
                            ) {
                                Text("Try Again", color = ErrorRed, fontWeight = FontWeight.Bold)
                            }
                        }
                        else -> {}
                    }
                }
            }
        }
    }
}
