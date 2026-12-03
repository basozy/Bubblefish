package com.example.underwatershooter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private data class Fish(
    val id: Long,
    val fromLeft: Boolean,
    val x: Float,
    val baseY: Float,
    val y: Float,
    val speedX: Float,
    val waveAmp: Float,
    val waveFreq: Float,
    val radius: Float,
    val color: Color
)

private data class ShotEffect(
    val screenPos: Offset,
    val hit: Boolean,
    val ageSec: Float = 0f
)

class MainActivity : ComponentActivity() {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UnderwaterGameScreen()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun UnderwaterGameScreen() {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF061E29)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Потрібен доступ до задньої камери для підводного фону",
                    color = Color.White,
                    modifier = Modifier.padding(16.dp)
                )
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Надати дозвіл")
                }
            }
        }
        return
    }

    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var shots by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }

    val aimState by rememberGyroCompassAim()
    val worldOffsetX = aimState.dx.coerceIn(-900f, 900f)
    val worldOffsetY = aimState.dy.coerceIn(-600f, 600f)

    val fishes = remember { mutableStateListOf<Fish>() }
    val shotEffects = remember { mutableStateListOf<ShotEffect>() }
    var nextFishId by remember { mutableLongStateOf(1L) }
    var spawnTimer by remember { mutableFloatStateOf(0f) }

    val fishPalette = remember {
        listOf(
            Color(0xFFFF7043),
            Color(0xFFFFCA28),
            Color(0xFF26C6DA),
            Color(0xFFEC407A),
            Color(0xFF66BB6A)
        )
    }

    LaunchedEffect(screenSize) {
        if (screenSize.width == 0 || screenSize.height == 0) return@LaunchedEffect

        val dt = 1f / 60f
        while (true) {
            delay(16L)
            elapsedSec += dt
            spawnTimer += dt

            if (spawnTimer >= 1.15f && fishes.size < 10) {
                spawnTimer = 0f
                val fromLeft = Random.nextBoolean()
                val levelFraction = Random.nextFloat().coerceIn(0.15f, 0.85f)
                val baseY = screenSize.height * levelFraction
                val startX = if (fromLeft) -80f else screenSize.width + 80f
                val speedMag = Random.nextFloat() * 110f + 95f
                val speedX = if (fromLeft) speedMag else -speedMag

                fishes.add(
                    Fish(
                        id = nextFishId++,
                        fromLeft = fromLeft,
                        x = startX,
                        baseY = baseY,
                        y = baseY,
                        speedX = speedX,
                        waveAmp = Random.nextFloat() * 18f + 8f,
                        waveFreq = Random.nextFloat() * 2.5f + 1.5f,
                        radius = 46f,
                        color = fishPalette.random()
                    )
                )
            }

            val updatedFishes = fishes.mapNotNull { fish ->
                val newX = fish.x + fish.speedX * dt
                val newY = fish.baseY + sin(elapsedSec * fish.waveFreq + fish.id) * fish.waveAmp

                val outOfBounds = if (fish.fromLeft) {
                    newX > screenSize.width + 160f
                } else {
                    newX < -160f
                }

                if (outOfBounds) null else fish.copy(x = newX, y = newY)
            }
            fishes.clear()
            fishes.addAll(updatedFishes)

            val updatedEffects = shotEffects.mapNotNull { effect ->
                val nextAge = effect.ageSec + dt
                if (nextAge >= 0.35f) null else effect.copy(ageSec = nextAge)
            }
            shotEffects.clear()
            shotEffects.addAll(updatedEffects)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { screenSize = it }
            .pointerInput(screenSize, worldOffsetX, worldOffsetY) {
                detectTapGestures { tapOffset ->
                    shots += 1

                    val crosshairCenter = Offset(
                        x = screenSize.width / 2f,
                        y = screenSize.height / 2f
                    )

                    val hitFish = fishes.firstOrNull { fish ->
                        val fishScreenX = fish.x + worldOffsetX
                        val fishScreenY = fish.y + worldOffsetY
                        val dist = hypot(
                            (fishScreenX - crosshairCenter.x).toDouble(),
                            (fishScreenY - crosshairCenter.y).toDouble()
                        )
                        dist <= fish.radius * 1.15
                    }

                    if (hitFish != null) {
                        fishes.removeAll { it.id == hitFish.id }
                        hits += 1
                        score += 100
                        shotEffects.add(ShotEffect(screenPos = tapOffset, hit = true))
                    } else {
                        shotEffects.add(ShotEffect(screenPos = tapOffset, hit = false))
                    }
                }
            }
    ) {
        CameraPreviewBackground(
            modifier = Modifier
                .fillMaxSize()
                .underwaterWaveBlur(
                    widthPx = screenSize.width.toFloat(),
                    heightPx = screenSize.height.toFloat(),
                    timeSec = elapsedSec
                )
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)

            fishes.forEach { fish ->
                val fx = fish.x + worldOffsetX
                val fy = fish.y + worldOffsetY
                val dir = if (fish.speedX >= 0f) 1f else -1f

                drawOval(
                    color = fish.color,
                    topLeft = Offset(fx - fish.radius * 0.85f, fy - fish.radius * 0.5f),
                    size = Size(fish.radius * 1.7f, fish.radius)
                )

                val tailBaseX = fx - dir * fish.radius * 0.8f
                val tailTipX = fx - dir * fish.radius * 1.35f
                val tailPath = Path().apply {
                    moveTo(tailBaseX, fy)
                    lineTo(tailTipX, fy - fish.radius * 0.45f)
                    lineTo(tailTipX, fy + fish.radius * 0.45f)
                    close()
                }
                drawPath(tailPath, color = fish.color.copy(alpha = 0.9f))

                drawCircle(
                    color = Color.White,
                    radius = fish.radius * 0.14f,
                    center = Offset(fx + dir * fish.radius * 0.42f, fy - fish.radius * 0.12f)
                )
                drawCircle(
                    color = Color.Black,
                    radius = fish.radius * 0.07f,
                    center = Offset(fx + dir * fish.radius * 0.45f, fy - fish.radius * 0.12f)
                )
            }

            shotEffects.forEach { effect ->
                val progress = (effect.ageSec / 0.35f).coerceIn(0f, 1f)
                val alpha = 1f - progress
                val ringRadius = 14f + progress * 55f
                val ringColor = if (effect.hit) Color(0xFF00E676) else Color(0xFFFF5252)

                drawCircle(
                    color = ringColor.copy(alpha = alpha),
                    radius = ringRadius,
                    center = effect.screenPos,
                    style = Stroke(width = 4f)
                )
            }

            val crossArm = 28f
            val gap = 8f
            val isAimingAtFish = fishes.any { fish ->
                val fx = fish.x + worldOffsetX
                val fy = fish.y + worldOffsetY
                hypot((fx - center.x).toDouble(), (fy - center.y).toDouble()) <= fish.radius * 1.15
            }
            val crosshairColor = if (isAimingAtFish) Color(0xFF00E676) else Color(0xFFFFEB3B)

            drawLine(
                color = crosshairColor,
                start = Offset(center.x - crossArm, center.y),
                end = Offset(center.x - gap, center.y),
                strokeWidth = 3.5f
            )
            drawLine(
                color = crosshairColor,
                start = Offset(center.x + gap, center.y),
                end = Offset(center.x + crossArm, center.y),
                strokeWidth = 3.5f
            )
            drawLine(
                color = crosshairColor,
                start = Offset(center.x, center.y - crossArm),
                end = Offset(center.x, center.y - gap),
                strokeWidth = 3.5f
            )
            drawLine(
                color = crosshairColor,
                start = Offset(center.x, center.y + gap),
                end = Offset(center.x, center.y + crossArm),
                strokeWidth = 3.5f
            )
            drawCircle(
                color = Color.Red,
                radius = 4f,
                center = center
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Очки: $score",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = "Влучань: $hits/$shots",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF80DEEA)
            )
            Text(
                text = "Компас: ${aimState.azimuthDeg.toInt()}°",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray
            )
        }
    }
}

@Composable
private fun CameraPreviewBackground(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val selector = CameraSelector.DEFAULT_BACK_CAMERA
                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        }
    )
}
