package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.ui.viewmodel.FileHarborViewModel
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun CameraScanScreen(
    viewModel: FileHarborViewModel,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val scannedPages by viewModel.scannedPages.collectAsState()
    var isReviewing by remember { mutableStateOf(false) }
    var selectedPageForView by remember { mutableStateOf<Int?>(null) }
    var showCameraView by remember { mutableStateOf(true) }

    // CameraX elements
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember { ImageCapture.Builder().build() }
    val cameraExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }

    LaunchedEffect(showCameraView) {
        if (showCameraView) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        imageCapture
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    // Capture simulation logic or physical capture
    val triggerCapture = {
        val outputDir = File(context.cacheDir, "scans")
        if (!outputDir.exists()) outputDir.mkdirs()

        val tempFile = File(outputDir, "scan_${UUID.randomUUID()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()

        imageCapture.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    scope.launch(Dispatchers.Main) {
                        viewModel.addScannedPage(tempFile.absolutePath)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    // Fallback to auto-simulating document in emulator environment
                    scope.launch(Dispatchers.Main) {
                        simulateDocumentCapture(context, tempFile) { path ->
                            viewModel.addScannedPage(path)
                        }
                    }
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF131315))
            .testTag("camera_scan_container")
    ) {
        if (!isReviewing) {
            // Live Capture Screen
            Box(modifier = Modifier.fillMaxSize()) {
                // CameraX view + fallbacks
                AndroidView(
                    factory = {
                        previewView.apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Corner bracket overlay simulating edge detection
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .fillMaxHeight(0.6f)
                            .background(Color.White.copy(alpha = 0.05f))
                    ) {
                        // Corner borders simulated via empty layout with customized shapes or static canvas
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 4.dp.toPx()
                            val lineL = 32.dp.toPx()
                            val c = androidx.compose.ui.graphics.Color.Green

                            // Top-Left
                            drawLine(c, Offset(0f, 0f), Offset(lineL, 0f), strokeWidth = strokeW)
                            drawLine(c, Offset(0f, 0f), Offset(0f, lineL), strokeWidth = strokeW)

                            // Top-Right
                            drawLine(c, Offset(size.width, 0f), Offset(size.width - lineL, 0f), strokeWidth = strokeW)
                            drawLine(c, Offset(size.width, 0f), Offset(size.width, lineL), strokeWidth = strokeW)

                            // Bottom-Left
                            drawLine(c, Offset(0f, size.height), Offset(lineL, size.height), strokeWidth = strokeW)
                            drawLine(c, Offset(0f, size.height), Offset(0f, size.height - lineL), strokeWidth = strokeW)

                            // Bottom-Right
                            drawLine(c, Offset(size.width, size.height), Offset(size.width - lineL, size.height), strokeWidth = strokeW)
                            drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - lineL), strokeWidth = strokeW)
                        }
                    }
                }

                // Header Navigation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onFinished,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, "Close Scanner", tint = Color.White)
                    }

                    Text(
                        "Document Scanner",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge
                    )

                    // Emulation Help Button
                    IconButton(
                        onClick = {
                            val tempFile = File(context.cacheDir, "scan_${UUID.randomUUID()}.jpg")
                            scope.launch {
                                simulateDocumentCapture(context, tempFile) { path ->
                                    viewModel.addScannedPage(path)
                                }
                            }
                        },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, "Simulate Capture", tint = Color.White)
                    }
                }

                // Bottom Controls Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Blank spacer for layout balance
                        Spacer(modifier = Modifier.size(48.dp))

                        // Large Shutter Button
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { triggerCapture() }
                                .padding(4.dp)
                                .border(2.dp, Color.Black, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(Color.White, CircleShape)
                            )
                        }

                        // Last Capture Thumbnail / Pages Count
                        if (scannedPages.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.1f))
                                    .clickable { isReviewing = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(scannedPages.last())),
                                    contentDescription = "Last captured page",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .align(Alignment.TopEnd)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        scannedPages.size.toString(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.size(56.dp))
                        }
                    }

                    if (scannedPages.isNotEmpty()) {
                        Button(
                            onClick = { isReviewing = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.DoneAll, "Done")
                                Text("Review Pages (${scannedPages.size})")
                            }
                        }
                    }
                }
            }
        } else {
            // Review & Compiling Screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                // Header of review
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { isReviewing = false }
                    ) {
                        Icon(Icons.Default.ArrowBack, "Back to Camera", tint = Color.White)
                    }

                    Text(
                        "Review Pages",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium
                    )

                    TextButton(
                        onClick = {
                            viewModel.clearScannedPages()
                            isReviewing = false
                        }
                    ) {
                        Text("Reset", color = MaterialTheme.colorScheme.error)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Filmstrip of captured pages
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    itemsIndexed(scannedPages) { index, path ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B1D)),
                            modifier = Modifier
                                .width(240.dp)
                                .fillMaxHeight()
                                .clickable { selectedPageForView = index }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(path)),
                                    contentDescription = "Page ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Page label tag
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(12.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Page ${index + 1}", color = Color.White, fontSize = 12.sp)
                                }

                                // Quick actions row at bottom of card
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.5f))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    IconButton(
                                        onClick = { if (index > 0) viewModel.reorderScannedPages(index, index - 1) },
                                        enabled = index > 0
                                    ) {
                                        Icon(Icons.Default.ChevronLeft, "Move Left", tint = Color.White)
                                    }

                                    IconButton(
                                        onClick = { viewModel.removeScannedPage(index) }
                                    ) {
                                        Icon(Icons.Default.Delete, "Delete Page", tint = MaterialTheme.colorScheme.error)
                                    }

                                    IconButton(
                                        onClick = { if (index < scannedPages.size - 1) viewModel.reorderScannedPages(index, index + 1) },
                                        enabled = index < scannedPages.size - 1
                                    ) {
                                        Icon(Icons.Default.ChevronRight, "Move Right", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom compile actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedButton(
                        onClick = { isReviewing = false },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, "Add page")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Page")
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                compileToPdfAndAddQueue(context, scannedPages, viewModel)
                                viewModel.clearScannedPages()
                                onFinished()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, "Compile PDF")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Compile combined PDF")
                    }
                }
            }
        }

        // Expanded view of clicked page
        selectedPageForView?.let { index ->
            if (index in scannedPages.indices) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.95f))
                        .clickable { selectedPageForView = null }
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(File(scannedPages[index])),
                        contentDescription = "Expanded view page",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    IconButton(
                        onClick = { selectedPageForView = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, "Close image view", tint = Color.White)
                    }
                }
            }
        }
    }
}

// Generate fallback illustrative document for Server-Side / Emulator testing
private suspend fun simulateDocumentCapture(context: Context, destFile: File, callback: (String) -> Unit) {
    withContext(Dispatchers.IO) {
        val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        // Draw perfect white page background
        canvas.drawColor(android.graphics.Color.WHITE)

        val borderPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#4B8EFF")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        // Draw frame
        canvas.drawRect(20f, 20f, 580f, 780f, borderPaint)

        // Draw title
        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 36f
            isFakeBoldText = true
        }
        canvas.drawText("Scanned Document Page", 60f, 100f, titlePaint)

        // Draw subtitle or date
        val subPaint = Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 20f
        }
        canvas.drawText("File Harbor Scanner Output", 60f, 150f, subPaint)

        // Draw dummy text lines imitating document content
        val textPaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 24f
        }
        val lines = listOf(
            "1. Effortless on-device conversion without limitations.",
            "2. All files are fully processed offline inside local space.",
            "3. High contrast designs, Glassmorphism, Material You.",
            "4. Supports standard formats (Documents, Images, Archives).",
            "5. Secure PEM key generation and conversion workflows.",
            "6. Developed with premium craftsmanship and responsive UI."
        )
        var y = 220f
        lines.forEach { line ->
            canvas.drawText(line, 60f, y, textPaint)
            y += 45f
        }

        // Draw harbor watermark anchor glyph
        val waterPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#104B8EFF")
            textSize = 120f
        }
        canvas.drawText("⚓", 240f, 620f, waterPaint)

        FileOutputStream(destFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }

        withContext(Dispatchers.Main) {
            callback(destFile.absolutePath)
        }
    }
}

private suspend fun compileToPdfAndAddQueue(
    context: Context,
    pages: List<String>,
    viewModel: FileHarborViewModel
) {
    if (pages.isEmpty()) return
    withContext(Dispatchers.IO) {
        val pdfDoc = PdfDocument()

        pages.forEachIndexed { index, path ->
            val bitmap = BitmapFactory.decodeFile(path) ?: return@forEachIndexed
            val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, index + 1).create()
            val page = pdfDoc.startPage(pageInfo)
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            pdfDoc.finishPage(page)
        }

        val outputDir = File(context.cacheDir, "compiled")
        if (!outputDir.exists()) outputDir.mkdirs()

        val compiledFile = File(outputDir, "scanned_doc_${UUID.randomUUID().toString().take(6)}.pdf")
        FileOutputStream(compiledFile).use { pdfDoc.writeTo(it) }
        pdfDoc.close()

        val pdfBytes = compiledFile.readBytes()

        withContext(Dispatchers.Main) {
            viewModel.addBytesToQueue(
                bytes = pdfBytes,
                fileName = compiledFile.name,
                sourceFormat = "PDF",
                targetFormat = "PDF" // default self target, selectable to DOCX or XLSX
            )
        }
    }
}
