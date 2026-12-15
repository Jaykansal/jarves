package com.jarvis.s25ultra

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.system.JarvisAlwaysOnService
import com.jarvis.s25ultra.ui.JarvisViewModel
import com.jarvis.s25ultra.ui.hud.CyberMechaHudCanvas
import com.jarvis.s25ultra.ui.hud.HolographicWaveformBar
import com.jarvis.s25ultra.ui.hud.VibrantSideGridsOverlay
import com.jarvis.s25ultra.ui.theme.JarvisColors
import com.jarvis.s25ultra.ui.theme.JarvisTheme

/**
 * Full-screen OLED Lock-Screen / Standby Holographic Robot HUD.
 * Turns the screen on when Jay Sir calls J.A.R.V.I.S. while locked or in AOD standby mode.
 */
class LockScreenJarvisActivity : ComponentActivity() {
    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val initialCommand = intent.getStringExtra(JarvisAlwaysOnService.EXTRA_INITIAL_COMMAND).orEmpty()
        val silentStandby = intent.getBooleanExtra(JarvisAlwaysOnService.EXTRA_SILENT_STANDBY, false)

        setContent {
            JarvisTheme {
                val state by viewModel.uiState.collectAsState()

                LaunchedEffect(Unit) {
                    viewModel.dismissBootOverlay(speakGreeting = false)
                    if (initialCommand.isNotBlank()) {
                        viewModel.sendMessage(initialCommand)
                    } else if (!silentStandby) {
                        viewModel.greetJaySirAndListen()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    VibrantSideGridsOverlay(
                        enabled = true,
                        audioLevel = state.audioLevel
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "HI JAY // E.N.I.D. STANDBY CORE",
                                color = JarvisColors.ArcCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.6.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${state.telemetry.batteryPercent}% PWR  •  ${state.telemetry.networkType}",
                                color = JarvisColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        CyberMechaHudCanvas(
                            state = state.jarvisState,
                            audioLevel = state.audioLevel,
                            onCoreTap = { viewModel.toggleVoiceInput() },
                            sensorTiltX = state.sensorTiltX,
                            sensorTiltY = state.sensorTiltY,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            HolographicWaveformBar(
                                state = state.jarvisState,
                                audioLevel = state.audioLevel,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            val latestReply = state.messages.lastOrNull()?.text.orEmpty()
                            Text(
                                text = state.liveTranscript.ifBlank { latestReply },
                                color = JarvisColors.TextPrimary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 4
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "EXIT STANDBY HUD",
                                color = JarvisColors.ArcCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF0E172A))
                                    .clickable { finish() }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        JarvisAlwaysOnService.resumeMicAfterForeground(this)
    }
}
