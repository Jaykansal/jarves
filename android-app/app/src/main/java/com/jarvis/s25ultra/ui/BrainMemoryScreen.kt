package com.jarvis.s25ultra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.data.OfflineModelState
import com.jarvis.s25ultra.data.OfflineModelStatus
import com.jarvis.s25ultra.model.BrainState
import com.jarvis.s25ultra.model.MemoryCategory
import com.jarvis.s25ultra.model.MemoryEntry
import com.jarvis.s25ultra.model.TimetableSlot
import com.jarvis.s25ultra.ui.theme.JarvisColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrainMemoryScreen(
    brainState: BrainState,
    memories: List<MemoryEntry>,
    timetable: List<TimetableSlot>,
    offlineModel: OfflineModelStatus,
    onDownloadOfflineModel: () -> Unit,
    onAddMemory: (String, String, MemoryCategory) -> Unit,
    onRestoreMemories: () -> Unit,
    onAddTimetableSlot: (Int, Int, String) -> Unit,
    onDeleteTimetableSlot: (String) -> Unit,
    onBack: () -> Unit
) {
    var newKey by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(MemoryCategory.PERSONAL) }
    var showTimetableTab by remember { mutableStateOf(false) }
    var ttTimeText by remember { mutableStateOf("07:00") }
    var ttTitleText by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = JarvisColors.ArcCyan,
        unfocusedBorderColor = JarvisColors.PanelBorder,
        focusedTextColor = JarvisColors.TextPrimary,
        unfocusedTextColor = JarvisColors.TextPrimary,
        focusedLabelColor = JarvisColors.ArcCyan,
        unfocusedLabelColor = JarvisColors.TextSecondary,
        cursorColor = JarvisColors.ArcCyan
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.VoidBlack)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = JarvisColors.ArcCyan)
            }
            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = JarvisColors.NeuralViolet)
            Spacer(modifier = Modifier.padding(4.dp))
            Text(
                text = "E.N.I.D. PERSONAL BRAIN & MEMORY",
                color = JarvisColors.ArcCyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.NeuralViolet.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "JAY COMPANION CORE • BOND LEVEL ${brainState.bondLevel}",
                color = JarvisColors.NeuralViolet,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("Her Mood: ${brainState.currentMood}", color = JarvisColors.TextPrimary, fontSize = 13.sp)
            Text("Jay's Vibe: ${brainState.jayCurrentVibe}", color = JarvisColors.ArcCyan, fontSize = 12.sp)
            Text(
                "Personal Talks: ${brainState.totalInteractions}  •  Memories Stored: ${memories.size}",
                color = JarvisColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "ON-DEVICE NEURAL MODEL: ${offlineModel.detail}",
                color = if (offlineModel.state == OfflineModelState.READY) JarvisColors.EmeraldSpeak else JarvisColors.ArcCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            if (offlineModel.state == OfflineModelState.DOWNLOADING) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { offlineModel.progressPercent / 100f },
                    color = JarvisColors.ArcCyan,
                    trackColor = Color(0xFF1E293B),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (offlineModel.state == OfflineModelState.READY) {
                Text(
                    text = "✓ DEEP NEURAL BRAIN PERMANENTLY INTEGRATED",
                    color = JarvisColors.EmeraldSpeak,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            } else if (offlineModel.state != OfflineModelState.DOWNLOADING) {
                Button(
                    onClick = onDownloadOfflineModel,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeuralViolet, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("INSTALL DEEP OFFLINE BRAIN (1.5 GB)", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(false to "MEMORIES (${memories.size})", true to "TIMETABLE (${timetable.size})").forEach { (isTt, label) ->
                val active = showTimetableTab == isTt
                Text(
                    text = label,
                    color = if (active) JarvisColors.VoidBlack else JarvisColors.ArcCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) JarvisColors.ArcCyan else Color(0xFF0E172A))
                        .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { showTimetableTab = isTt }
                        .padding(vertical = 8.dp, horizontal = 10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        if (showTimetableTab) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = ttTimeText,
                    onValueChange = { ttTimeText = it },
                    label = { Text("HH:MM") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(0.34f)
                )
                OutlinedTextField(
                    value = ttTitleText,
                    onValueChange = { ttTitleText = it },
                    label = { Text("Task (e.g. Gym, Study)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(0.66f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val parts = ttTimeText.trim().split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
                    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    if (ttTitleText.isNotBlank()) {
                        onAddTimetableSlot(h, m, ttTitleText.trim())
                        ttTitleText = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ArcCyan, contentColor = JarvisColors.VoidBlack),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("ADD TIMETABLE REMINDER", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(timetable, key = { it.id }) { slot ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0B1325))
                            .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "%02d:%02d".format(slot.hour, slot.minute),
                                color = JarvisColors.ArcCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(text = slot.title, color = JarvisColors.TextPrimary, fontSize = 13.sp)
                        }
                        IconButton(onClick = { onDeleteTimetableSlot(slot.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = JarvisColors.CrimsonAlert)
                        }
                    }
                }
            }
        } else {
        OutlinedTextField(
            value = newKey,
            onValueChange = { newKey = it },
            label = { Text("Memory Title (e.g. Favorite Coffee, Best Friend)") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = newValue,
            onValueChange = { newValue = it },
            label = { Text("Personal Detail for ENID to Remember") },
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MemoryCategory.entries.forEach { cat ->
                val active = selectedCat == cat
                Text(
                    text = cat.label,
                    color = if (active) JarvisColors.VoidBlack else JarvisColors.ArcCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) JarvisColors.ArcCyan else Color(0xFF0E172A))
                        .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable { selectedCat = cat }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (newKey.isNotBlank() && newValue.isNotBlank()) {
                    onAddMemory(newKey, newValue, selectedCat)
                    newKey = ""
                    newValue = ""
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ArcCyan, contentColor = JarvisColors.VoidBlack),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.padding(3.dp))
            Text("SAVE TO PERSONAL MEMORY", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PERMANENT MEMORIES (${memories.size}) • AUTO-BACKED UP",
                color = JarvisColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "RESTORE VAULT",
                color = JarvisColors.ArcCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0E172A))
                    .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { onRestoreMemories() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(memories, key = { it.id }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0B1325))
                        .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "${item.category.label.uppercase()} • ${item.key}",
                        color = JarvisColors.ArcCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = item.value, color = JarvisColors.TextPrimary, fontSize = 13.sp)
                }
            }
        }
        }
    }
}
