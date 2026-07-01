package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonospaceTextStyle
import com.example.ui.viewmodel.FileHarborViewModel
import com.example.ui.viewmodel.QueueItem
import com.example.ui.viewmodel.QueueStatus
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareReceiverBottomSheet(
    viewModel: FileHarborViewModel,
    sharedUris: List<Uri>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Map each Uri into a local interactive conversion item state for this sheet
    var items by remember {
        mutableStateOf(
            sharedUris.map { uri ->
                val fileName = getFileNameFromUri(context, uri) ?: "shared_file"
                val extension = fileName.substringAfterLast(".").uppercase()
                val size = getFileSizeFromUri(context, uri)
                val targets = viewModel.formatCompatMap[extension] ?: emptyList()

                QueueItem(
                    id = UUID.randomUUID().toString(),
                    fileName = fileName,
                    sourceFormat = extension,
                    targetFormat = if (targets.isNotEmpty()) targets.first() else "NONE",
                    fileSize = size,
                    status = if (targets.isNotEmpty()) QueueStatus.PENDING else QueueStatus.UNSUPPORTED,
                    sourceUriString = uri.toString(),
                    sourceBytes = readUriBytesFromContext(context, uri)
                )
            }
        )
    }

    var selectedItemForFormatSelect by remember { mutableStateOf<QueueItem?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131315),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.3f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚓", fontSize = 24.sp, modifier = Modifier.padding(end = 8.dp))
                    Text(
                        "Convert with File Harbor",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.White.copy(alpha = 0.05f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, "Dismiss Sheet", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Shared file(s) received from device intent. Choose target formats below:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Scrollable list of shared items
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items) { item ->
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E22)),
                        border = BorderStroke(
                            1.dp,
                            if (item.status == QueueStatus.DONE) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.05f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FormatChip(text = item.sourceFormat, isSelected = false)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            item.fileName,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatBytes(item.fileSize),
                                            style = MonospaceTextStyle,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Selection Dropdown triggers
                                if (item.status == QueueStatus.PENDING) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                            .clickable { selectedItemForFormatSelect = item }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "➔ ${item.targetFormat}",
                                                style = MonospaceTextStyle,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(Icons.Default.ArrowDropDown, "Select format", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                } else if (item.status == QueueStatus.DONE) {
                                    Icon(Icons.Default.CheckCircle, "Done", tint = MaterialTheme.colorScheme.tertiary)
                                } else if (item.status == QueueStatus.UNSUPPORTED) {
                                    Text("Unsupported", style = MonospaceTextStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            if (item.status == QueueStatus.CONVERTING) {
                                LinearProgressIndicator(
                                    progress = { item.progress },
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = Color.White.copy(alpha = 0.05f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                            }

                            // Output Actions inline once completed
                            AnimatedVisibility(
                                visible = item.status == QueueStatus.DONE,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { shareFile(context, item.outputPath) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, "Share")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Share", fontSize = 11.sp)
                                    }

                                    Button(
                                        onClick = { openFile(context, item.outputPath) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.OpenInNew, "Open")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Open", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Trigger Cover All
            if (items.any { it.status == QueueStatus.PENDING }) {
                Button(
                    onClick = {
                        isProcessing = true
                        // Process each shared conversion inside this sheet locally and push to real History
                        items.forEachIndexed { idx, it ->
                            if (it.status == QueueStatus.PENDING && it.sourceBytes != null) {
                                items = items.toMutableList().apply {
                                    this[idx] = it.copy(status = QueueStatus.CONVERTING, progress = 0.1f)
                                }

                                // Coroutine process conversion
                                scope.launch {
                                    try {
                                        val output = com.example.data.converter.FileConverter.convertFile(
                                            context = context,
                                            sourceBytes = it.sourceBytes,
                                            sourceName = it.fileName,
                                            sourceFormat = it.sourceFormat,
                                            targetFormat = it.targetFormat,
                                            onProgress = { progress ->
                                                items = items.toMutableList().apply {
                                                    val pos = indexOfFirst { item -> item.id == it.id }
                                                    if (pos != -1) this[pos] = this[pos].copy(progress = progress)
                                                }
                                            }
                                        )

                                        // Update state success
                                        items = items.toMutableList().apply {
                                            val pos = indexOfFirst { item -> item.id == it.id }
                                            if (pos != -1) this[pos] = this[pos].copy(status = QueueStatus.DONE, outputPath = output.absolutePath, progress = 1.0f)
                                        }

                                        // Save to History Db so it's retroactively visible!
                                        viewModel.addBytesToQueue(it.sourceBytes, it.fileName, it.sourceFormat, it.targetFormat)
                                        viewModel.convertItem(viewModel.queue.value.last().id, context)

                                    } catch (e: Exception) {
                                        items = items.toMutableList().apply {
                                            val pos = indexOfFirst { item -> item.id == it.id }
                                            if (pos != -1) this[pos] = this[pos].copy(status = QueueStatus.ERROR, errorMessage = e.localizedMessage)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Convert Shared Files Offline", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Done & Dismiss", fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Secondary selector bottom sheet overlay if chosen
    if (selectedItemForFormatSelect != null) {
        val selectedItem = selectedItemForFormatSelect!!
        val targets = viewModel.formatCompatMap[selectedItem.sourceFormat] ?: emptyList()

        AlertDialog(
            onDismissRequest = { selectedItemForFormatSelect = null },
            title = { Text("Select Target Format") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEach { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    items = items.map {
                                        if (it.id == selectedItem.id) it.copy(targetFormat = target) else it
                                    }
                                    selectedItemForFormatSelect = null
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(target, style = MonospaceTextStyle, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Format layout style", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

// Inline content helper extractors
private fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var name: String? = null
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) name = cursor.getString(index)
            }
        }
    }
    if (name == null) {
        name = uri.path
        val cut = name?.lastIndexOf('/')
        if (cut != null && cut != -1) name = name?.substring(cut + 1)
    }
    return name
}

private fun getFileSizeFromUri(context: Context, uri: Uri): Long {
    var size = 0L
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (index != -1) size = cursor.getLong(index)
            }
        }
    }
    return size
}

private fun readUriBytesFromContext(context: Context, uri: Uri): ByteArray? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: Exception) {
        null
    }
}
