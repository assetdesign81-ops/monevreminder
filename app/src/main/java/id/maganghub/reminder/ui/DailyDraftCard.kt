package id.maganghub.reminder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.maganghub.reminder.data.DailyDraft

private val DraftReadyGreen = Color(0xFF22C55E)
private val DraftPendingAmber = Color(0xFFF59E0B)

@Composable
fun DailyDraftCard(
    draft: DailyDraft,
    onDraftChange: (DailyDraft) -> Unit,
    onClearDraft: () -> Unit,
    onAutoFillToMagangHub: () -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val readyCount = listOf(draft.isActivityReady, draft.isLearningReady, draft.isObstaclesReady).count { it }
    val statusColor = when {
        readyCount == 3 -> DraftReadyGreen
        draft.hasAnyContent -> DraftPendingAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (readyCount == 3) Icons.Rounded.CheckCircle else Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = if (readyCount == 3) DraftReadyGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Draft Laporan Harian",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            readyCount == 3 -> "3/3 kolom siap (≥100 kar) · Siap Auto-Fill!"
                            draft.hasAnyContent -> "$readyCount/3 kolom memenuhi min. 100 karakter"
                            else -> "Tulis catatan sepanjang hari · Counter min. 100 kar"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isExpanded) "Tutup" else "Tulis",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DraftFieldBlock(
                        label = "Uraian aktivitas",
                        placeholder = "Apa saja yang kamu kerjakan hari ini? (min. 100 karakter)",
                        value = draft.activity,
                        onValueChange = { onDraftChange(draft.copy(activity = it)) },
                        onCopy = {
                            clipboard.setText(AnnotatedString(draft.activity))
                            onCopiedMessage("Uraian aktivitas disalin.")
                        }
                    )

                    DraftFieldBlock(
                        label = "Pembelajaran yang diperoleh",
                        placeholder = "Ilmu atau pengalaman baru apa yang kamu dapat? (min. 100 karakter)",
                        value = draft.learning,
                        onValueChange = { onDraftChange(draft.copy(learning = it)) },
                        onCopy = {
                            clipboard.setText(AnnotatedString(draft.learning))
                            onCopiedMessage("Pembelajaran disalin.")
                        }
                    )

                    DraftFieldBlock(
                        label = "Kendala yang dialami",
                        placeholder = "Hambatan/kendala yang dihadapi & cara mengatasinya (min. 100 karakter)",
                        value = draft.obstacles,
                        onValueChange = { onDraftChange(draft.copy(obstacles = it)) },
                        onCopy = {
                            clipboard.setText(AnnotatedString(draft.obstacles))
                            onCopiedMessage("Kendala disalin.")
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onAutoFillToMagangHub,
                            enabled = draft.hasAnyContent,
                            modifier = Modifier.weight(1.45f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Auto-Fill ke MagangHub",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onClearDraft,
                            enabled = draft.hasAnyContent,
                            modifier = Modifier.weight(0.75f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus draft",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "Hapus", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Text(
                        text = "Auto-Fill akan membuka form laporan hari ini di WebView dan mengisi 3 kolom otomatis. Kamu tinggal cek lokasi GPS, centang konfirmasi, lalu klik Simpan dan Kirim.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftFieldBlock(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    onCopy: () -> Unit
) {
    val length = value.trim().length
    val isReady = length >= 100
    val counterColor = when {
        isReady -> DraftReadyGreen
        length > 0 -> DraftPendingAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = counterColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (isReady) "$length/100 ✓" else "$length/100",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = counterColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (value.isNotBlank()) {
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Salin $label",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= 5000) onValueChange(it) },
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            minLines = 3,
            maxLines = 6,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
