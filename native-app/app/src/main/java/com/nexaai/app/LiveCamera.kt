package com.nexaai.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

/**
 * Live Camera. The person points the phone at something, asks a question, and Nexa looks at a still frame with the
 * model they chose. Frames are sent only when the person taps Look, or every few seconds while Auto is on and Nexa is idle.
 * Nothing is recorded or saved by this screen. The camera stops the moment the screen closes or the app leaves the front.
 */
@Composable
fun LiveCamera(st: AppState) {
  val p = LocalPal.current; val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current
  var has by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { has = it }
  var text by remember { mutableStateOf("") }
  var auto by remember { mutableStateOf(false) }
  var shots by remember { mutableStateOf(0) }
  val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
  val view = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
  BackHandler { st.cameraOn = false }
  DisposableEffect(has) {
    if (has) {
      val f = ProcessCameraProvider.getInstance(ctx)
      f.addListener({
        try {
          val prov = f.get()
          val pv = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
          prov.unbindAll(); prov.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, pv, capture)
        } catch (e: Exception) { st.notice = "Camera could not start" }
      }, ContextCompat.getMainExecutor(ctx))
    }
    onDispose { try { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } catch (e: Exception) {} }
  }
  fun look(prompt: String) {
    if (st.busy) return
    capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
      override fun onCaptureSuccess(img: ImageProxy) {
        val url = try {
          var b = img.toBitmap(); val rot = img.imageInfo.rotationDegrees
          if (rot != 0) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
          val m = maxOf(b.width, b.height); if (m > 896) b = Bitmap.createScaledBitmap(b, b.width * 896 / m, b.height * 896 / m, true)
          val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 78, out)
          "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) { null } finally { img.close() }
        if (url == null) { st.notice = "Could not read the camera frame"; return }
        st.pending.clear(); st.pending.add(Att("camera.jpg", null, url)); shots++
        st.send(prompt.ifBlank { "Look at this frame. Tell me what matters and what to do." })
      }
      override fun onError(e: ImageCaptureException) { st.notice = "Camera frame failed" }
    })
  }
  LaunchedEffect(auto) { while (auto) { delay(9000); if (!st.busy && has) look(text.ifBlank { "Look again. Say only what changed or what is worth my attention." }) } }
  Box(Modifier.fillMaxSize().background(Color(0xFF121212))) {
    if (has) AndroidView({ view }, Modifier.fillMaxSize())
    else Column(Modifier.align(Alignment.Center).padding(34.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) {
      BasicText("Live Camera needs the camera. Frames go to the model you chose when you tap Look. Nothing is saved by this screen.", style = TextStyle(color = Color(0xFFE0E0E0), fontSize = 15.sp, lineHeight = 22.sp))
      Box(Modifier.clip(rs(40)).background(Tone.sky).pressable { ask.launch(Manifest.permission.CAMERA) }.padding(horizontal = 21.dp, vertical = 11.dp)) { BasicText("Allow camera", style = TextStyle(color = Color(0xFF121212), fontSize = 15.sp)) }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(rs(40)).background(Color(0xAA1E1E1E)).pressable { st.cameraOn = false }, contentAlignment = Alignment.Center) { Lucide("x", Color(0xFFE0E0E0), 22.dp) }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(rs(40)).background(Color(0xAA1E1E1E)).padding(horizontal = 13.dp, vertical = 8.dp)) { BasicText(if (st.busy) "Looking" else if (auto) "Auto on" else "Live Camera", style = TextStyle(color = Color(0xFFE0E0E0), fontSize = 14.sp)) }
      }
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val reply = st.current.msgs.lastOrNull { it.role == "assistant" }?.text?.replace(Regex("\\[\\[[a-z]+:.+?]]"), "")?.trim().orEmpty()
        if (shots > 0 && reply.isNotEmpty()) Box(Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(rs(26)).background(Color(0xDD1E1E1E)).verticalScroll(rememberScrollState()).padding(13.dp)) {
          BasicText(reply, style = TextStyle(color = Color(0xFFE0E0E0), fontSize = 15.sp, lineHeight = 22.sp))
        }
        Row(Modifier.fillMaxWidth().clip(rs(40)).background(Color(0xDD252525)).padding(horizontal = 16.dp, vertical = 12.dp)) {
          Box(Modifier.weight(1f)) {
            if (text.isEmpty()) BasicText("Tell Nexa what you want from this view", style = TextStyle(color = Color(0xFFA0A0A0), fontSize = 16.sp, lineHeight = 24.sp))
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = Color(0xFFE0E0E0), fontSize = 16.sp, lineHeight = 24.sp), cursorBrush = SolidColor(Tone.sky), maxLines = 3)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(Modifier.weight(1f).clip(rs(40)).background(if (has && !st.busy) Tone.sky else Color(0xFF2D2D2D)).pressable { if (has) look(text) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { BasicText(if (st.busy) "Working" else "Look", style = TextStyle(color = if (has && !st.busy) Color(0xFF121212) else Color(0xFFA0A0A0), fontSize = 16.sp)) }
          Box(Modifier.clip(rs(40)).background(if (auto) Color(0xFFE0E0E0) else Color(0xFF2D2D2D)).pressable { auto = !auto }.padding(horizontal = 21.dp, vertical = 13.dp), contentAlignment = Alignment.Center) { BasicText("Auto", style = TextStyle(color = if (auto) Color(0xFF121212) else Color(0xFFE0E0E0), fontSize = 16.sp)) }
        }
      }
    }
  }
}
