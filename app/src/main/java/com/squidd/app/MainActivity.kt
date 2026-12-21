package com.squidd.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {
  private lateinit var paint: PaintView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    paint = PaintView(this)
    setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB9A4FF))) { Studio(paint) } }
  }
  override fun onPause() { super.onPause(); paint.onPause() }
  override fun onResume() { super.onResume(); paint.onResume() }
}

@Composable
fun Studio(view: PaintView) {
  var size by remember { mutableFloatStateOf(30f) }
  var opacity by remember { mutableFloatStateOf(0.9f) }
  var bristle by remember { mutableStateOf(true) }
  var eraser by remember { mutableStateOf(false) }
  var drawing by remember { mutableStateOf(false) }
  var hover by remember { mutableStateOf(Offset.Zero to 0f) }
  var layers by remember { mutableIntStateOf(1) }
  var active by remember { mutableIntStateOf(0) }
  val panel = Color(0xE6262330)

  LaunchedEffect(Unit) {
    view.onPen = { drawing = it }
    view.onHover = { x, y, r -> hover = Offset(x, y) to r }
  }

  Box(Modifier.fillMaxSize()) {
    AndroidView({ view }, Modifier.fillMaxSize())
    Canvas(Modifier.fillMaxSize()) {
      if (hover.second > 0f) drawCircle(Color.Gray, hover.second, hover.first, style = Stroke(2f))
    }
    if (!drawing) {
      Row(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp).background(panel)) {
        TextButton({ bristle = true; eraser = false; view.bristle = true; view.eraser = false }) { Text(if (bristle && !eraser) "● Paint" else "Paint") }
        TextButton({ bristle = false; eraser = false; view.bristle = false; view.eraser = false }) { Text(if (!bristle && !eraser) "● Ink" else "Ink") }
        TextButton({ eraser = true; view.eraser = true }) { Text(if (eraser) "● Eraser" else "Eraser") }
        TextButton({ view.gl { undo() } }) { Text("Undo") }
        TextButton({ view.gl { redo() } }) { Text("Redo") }
      }
      Row(Modifier.align(Alignment.CenterStart).padding(8.dp).background(panel)) {
        SideSlider("Size", size, 2f..200f) { size = it; view.size = it }
        SideSlider("Opacity", opacity, 0.05f..1f) { opacity = it; view.opacity = it }
      }
      Row(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(8.dp), Arrangement.spacedBy(10.dp)) {
        listOf(0xFF1A1A26, 0xFFFFFFFF, 0xFFD7263D, 0xFFF46036, 0xFFF4C430, 0xFF2E9E5B, 0xFF1B76C9, 0xFF6A3FB5, 0xFF8B5E3C, 0xFFF2B8A0).forEach { argb ->
          val c = Color(argb)
          Box(Modifier.size(36.dp).clip(CircleShape).background(c).clickable { view.rgb = floatArrayOf(c.red, c.green, c.blue) })
        }
      }
      Column(Modifier.align(Alignment.CenterEnd).padding(8.dp).background(panel), horizontalAlignment = Alignment.CenterHorizontally) {
        for (i in layers - 1 downTo 0) Row {
          TextButton({ active = i; view.gl { select(i) } }) { Text((if (i == active) "● " else "") + "Layer ${i + 1}") }
          TextButton({ view.gl { toggle(i) } }) { Text("Show/hide") }
        }
        if (layers < 6) TextButton({ active = layers; layers++; view.gl { addLayer() } }) { Text("Add layer") }
      }
    }
  }
}

@Composable
fun SideSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(56.dp, 240.dp), Alignment.Center) {
      Slider(value, change, Modifier.requiredWidth(240.dp).graphicsLayer { rotationZ = -90f }, valueRange = range)
    }
    Text(label, color = Color.White)
  }
}
