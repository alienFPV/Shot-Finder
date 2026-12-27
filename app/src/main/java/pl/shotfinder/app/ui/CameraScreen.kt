package pl.shotfinder.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.RectF
import android.view.Surface
import java.util.concurrent.Executors
import pl.shotfinder.app.analysis.DetectedBox
import pl.shotfinder.app.analysis.ObjectAnalyzer
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ZoomState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.shotfinder.app.camera.savePhoto
import java.util.Locale

private fun ComponentActivity.cameraGranted() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
fun CameraApp(activity: ComponentActivity) {
    var granted by remember { mutableStateOf(activity.cameraGranted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = activity.cameraGranted()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    if (granted) CameraScreen(activity) else Column(
        Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("ShotFinder potrzebuje aparatu, aby pokazać podgląd.", color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Zezwól na aparat") }
        TextButton(onClick = {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
            )
        }) { Text("Otwórz ustawienia") }
    }
}

@Composable
private fun CameraScreen(activity: ComponentActivity) {
    val camera = remember {
        LifecycleCameraController(activity).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS) }
    }
    var front by remember { mutableStateOf(false) }
    var flash by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    var lastPhoto by remember { mutableStateOf<Uri?>(null) }
    val shutterFlash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shutterScale by animateFloatAsState(if (busy) 0.82f else 1f, label = "shutter")
    var boxes by remember { mutableStateOf(emptyList<DetectedBox>()) }
    var labels by remember { mutableStateOf(true) }

    DisposableEffect(camera) {
        val observer = Observer<ZoomState> { zoom = it.zoomRatio }
        camera.bindToLifecycle(activity)
        camera.zoomState.observe(activity, observer)
        onDispose {
            camera.zoomState.removeObserver(observer)
            camera.unbind()
        }
    }
    LaunchedEffect(front) {
        boxes = emptyList()
        camera.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }
    LaunchedEffect(flash) { camera.imageCaptureFlashMode = flash }

    DisposableEffect(camera) {
        val executor = Executors.newSingleThreadExecutor()
        val analyzer = ObjectAnalyzer(activity.applicationContext) { found, rotation, hasLabels ->
            activity.runOnUiThread {
                // z układu "góra = góra świata" na pionowy podgląd
                val portrait = camera.cameraInfo?.getSensorRotationDegrees(Surface.ROTATION_0) ?: 90
                val matrix = Matrix().apply {
                    postRotate(((portrait - rotation + 360) % 360).toFloat(), 0.5f, 0.5f)
                    if (front) postScale(-1f, 1f, 0.5f, 0.5f)
                }
                boxes = found.map { box -> box.copy(rect = RectF(box.rect).also { matrix.mapRect(it) }) }
                labels = hasLabels
            }
        }
        camera.setImageAnalysisAnalyzer(executor, analyzer)
        onDispose {
            camera.clearImageAnalysisAnalyzer()
            executor.execute { analyzer.close() }
            executor.shutdown()
        }
    }

    val thumbnail by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, lastPhoto) {
        value = lastPhoto?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching { activity.contentResolver.loadThumbnail(uri, Size(200, 200), null).asImageBitmap() }.getOrNull()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SHOTFINDER", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            TextButton(enabled = !front, onClick = { flash = (flash + 1) % 3 }) {
                Text(when (flash) {
                    ImageCapture.FLASH_MODE_ON -> "⚡ Wł."
                    ImageCapture.FLASH_MODE_AUTO -> "⚡ Auto"
                    else -> "⚡ Wył."
                })
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            AndroidView(
                factory = { PreviewView(it).apply { controller = camera } },
                modifier = Modifier.fillMaxSize()
            )
            DetectionOverlay(boxes, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shutterFlash.value)))
            Text(
                String.format(Locale.US, "%.1f×", zoom), color = Accent, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    .clickable { camera.setZoomRatio(if (zoom < 1.5f) 2f else 1f) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        Text(
            "Obiekty: ${boxes.size}" + if (labels) " · dotknij, aby wyostrzyć" else " · brak modelu nazw", color = Color.Gray, fontSize = 12.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp)
        )
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Color.DarkGray, CircleShape)
                    .clickable(enabled = lastPhoto != null) {
                        runCatching {
                            activity.startActivity(
                                Intent(Intent.ACTION_VIEW).setDataAndType(lastPhoto, "image/jpeg")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            )
                        }
                    }
            ) {
                thumbnail?.let { Image(it, "Ostatnie zdjęcie", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Box(
                Modifier.size(78.dp).scale(shutterScale).border(3.dp, Accent, CircleShape).padding(8.dp)
                    .clip(CircleShape).background(Color.White)
                    .clickable(enabled = !busy, onClickLabel = "Zrób zdjęcie") {
                        busy = true
                        scope.launch {
                            shutterFlash.snapTo(0.8f)
                            shutterFlash.animateTo(0f, tween(250))
                        }
                        camera.savePhoto(activity,
                            done = { lastPhoto = it; busy = false },
                            failed = {
                                busy = false
                                Toast.makeText(activity, "Nie zapisano: $it", Toast.LENGTH_LONG).show()
                            })
                    }
            )
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Color.DarkGray, CircleShape)
                    .clickable(onClickLabel = "Przełącz aparat") { front = !front },
                contentAlignment = Alignment.Center
            ) { Text("⟲", color = Color.White, fontSize = 26.sp) }
        }
    }
}
