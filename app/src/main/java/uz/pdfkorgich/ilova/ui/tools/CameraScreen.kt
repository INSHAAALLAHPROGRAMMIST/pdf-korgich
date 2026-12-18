package uz.pdfkorgich.ilova.ui.tools

import android.content.res.Configuration
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File

/** Kamera ustidagi boshqaruvlar har doim qora/oq: kamera tasviri kunduz-tun rejimiga bog'liq emas. */
private val CameraScrim = Color.Black.copy(alpha = 0.55f)

/**
 * Ilova ichidagi kamera: tizim kamerasi oçilmaydi, shuning uçun telefon ilovani fonda yopib yubormaydi.
 * [newFile] — surat yoziladigan yangi fayl; surat tayyor bölsa [onShot] çaqiriladi.
 */
@Composable
fun CameraScreen(newFile: () -> File, onShot: (File) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val capture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    // FIT_CENTER: ko'rinish suratning özi bilan bir xil (FILL kesib körsatadi, surat esa kengroq tüşadi).
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    var busy by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var fatal by remember { mutableStateOf<String?>(null) }
    var shotError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                started = true
            } catch (e: Exception) {
                fatal = "Kamerani oçib bölmadi"
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { provider?.unbindAll() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (fatal == null) {
                // Hujjat ramkasi: faqat yo'l-yo'riq, tasvirga tegmaydi.
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            start = if (landscape) 88.dp else 28.dp,
                            end = if (landscape) 160.dp else 28.dp,
                            top = if (landscape) 64.dp else 88.dp,
                            bottom = if (landscape) 20.dp else 160.dp,
                        ),
                ) {
                    val arm = 28.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    val c = Color.White.copy(alpha = 0.9f)
                    drawLine(c, Offset(0f, 0f), Offset(arm, 0f), stroke.width, stroke.cap)
                    drawLine(c, Offset(0f, 0f), Offset(0f, arm), stroke.width, stroke.cap)
                    drawLine(c, Offset(w, 0f), Offset(w - arm, 0f), stroke.width, stroke.cap)
                    drawLine(c, Offset(w, 0f), Offset(w, arm), stroke.width, stroke.cap)
                    drawLine(c, Offset(0f, h), Offset(arm, h), stroke.width, stroke.cap)
                    drawLine(c, Offset(0f, h), Offset(0f, h - arm), stroke.width, stroke.cap)
                    drawLine(c, Offset(w, h), Offset(w - arm, h), stroke.width, stroke.cap)
                    drawLine(c, Offset(w, h), Offset(w, h - arm), stroke.width, stroke.cap)
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.TopStart)
                    .size(48.dp)
                    .background(CameraScrim, CircleShape),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga", tint = Color.White)
            }

            if (fatal == null) {
                Text(
                    "Qog'ozni ramkaga sig'diring",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp, start = 64.dp, end = 64.dp)
                        .background(CameraScrim, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }

            if (fatal == null && !started) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .semantics { contentDescription = "Kamera ishga tushmoqda" },
                )
            }

            fatal?.let { message ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        message,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Kamera boşqa ilovada bant bölishi yoki ruxsat öçirilgan bölishi mumkin. Sozlamalarni tekşirib, qayta urining.",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Yopish") }
                }
            }

            if (fatal == null) {
                shotError?.let { message ->
                    Text(
                        message,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(if (landscape) Alignment.CenterStart else Alignment.BottomCenter)
                            .padding(
                                bottom = if (landscape) 0.dp else 128.dp,
                                start = if (landscape) 88.dp else 24.dp,
                                end = 24.dp,
                            )
                            .background(Color(0xFFB3261E), RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                Box(
                    Modifier
                        .align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter)
                        .padding(if (landscape) 24.dp else 0.dp)
                        .padding(bottom = if (landscape) 0.dp else 24.dp)
                        .size(80.dp)
                        .clip(CircleShape)
                        .clickable(enabled = started && !busy, role = Role.Button) {
                            busy = true
                            shotError = null
                            val f = newFile()
                            capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                            capture.takePicture(
                                ImageCapture.OutputFileOptions.Builder(f).build(),
                                ContextCompat.getMainExecutor(ctx),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        busy = false
                                        onShot(f)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        busy = false
                                        f.delete()
                                        shotError = "Surat olinmadi. Qayta urining"
                                    }
                                },
                            )
                        }
                        .border(4.dp, Color.White, CircleShape)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(if (busy || !started) Color(0xFF9E9E9E) else Color.White)
                        .semantics {
                            contentDescription = "Suratga olish"
                            if (busy) stateDescription = "Saqlanmoqda"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}
