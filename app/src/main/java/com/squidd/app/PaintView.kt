package com.squidd.app

import android.content.Context
import android.graphics.Matrix
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.*

class PaintView(context: Context) : GLSurfaceView(context) {
  val engine = Engine(context)
  var size = 30f
  var opacity = 0.9f
  var rgb = floatArrayOf(0.1f, 0.1f, 0.15f)
  var bristle = true
  var eraser = false
  var onHover: (Float, Float, Float) -> Unit = { _, _, _ -> }
  var onPen: (Boolean) -> Unit = {}

  private val camera = Matrix()
  private var rotationRad = 0f
  private var pen = -1
  private val pts = mutableListOf<FloatArray>() // x, y, pressure, tilt, orientation
  private var carry = 0f
  private var travelled = 0f
  private var fingers = 0
  private var moved = 0f
  private var downTime = 0L
  private var last: FloatArray? = null

  init {
    setEGLContextClientVersion(3)
    preserveEGLContextOnPause = true
    setRenderer(engine)
    renderMode = RENDERMODE_WHEN_DIRTY
  }

  fun gl(block: Engine.() -> Unit) { queueEvent { engine.block() }; requestRender() }

  override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
    super.onSizeChanged(w, h, ow, oh)
    val s = min(w / W.toFloat(), h / H.toFloat())
    camera.setScale(s, s)
    camera.postTranslate((w - W * s) / 2, (h - H * s) / 2)
    rotationRad = 0f
    pushView()
  }

  private fun pushView() {
    val m = FloatArray(9)
    camera.getValues(m)
    val columns = floatArrayOf(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8])
    gl { view = columns }
  }

  override fun onHoverEvent(e: MotionEvent): Boolean {
    val radius = if (e.actionMasked == MotionEvent.ACTION_HOVER_EXIT) 0f else size * camera.mapRadius(1f) / 2
    onHover(e.x, e.y, radius)
    return true
  }

  override fun onTouchEvent(e: MotionEvent): Boolean {
    val i = e.actionIndex
    val isPen = e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS
    val action = e.actionMasked
    if (action == MotionEvent.ACTION_DOWN) { fingers = 0; moved = 0f; downTime = e.eventTime; last = null }
    if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) && isPen) {
      pen = e.getPointerId(i)
      pts.clear(); carry = 0f; travelled = 0f
      fingers = 9 // a pen gesture never counts as a tap
      gl { beginStroke() }
      onPen(true)
      onHover(0f, 0f, 0f)
      add(e, i, -1)
      return true
    }
    if (pen >= 0) {
      val p = e.findPointerIndex(pen)
      if (p >= 0 && action == MotionEvent.ACTION_MOVE) {
        for (h in 0 until e.historySize) add(e, p, h)
        add(e, p, -1)
      }
      val lifted = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
        (action == MotionEvent.ACTION_POINTER_UP && e.getPointerId(i) == pen)
      if (lifted) {
        if (pts.size > 1) segment(pts.last())
        pen = -1
        onPen(false)
      }
      return true
    }
    gesture(e)
    return true
  }

  private fun add(e: MotionEvent, p: Int, h: Int) {
    fun axis(a: Int) = if (h < 0) e.getAxisValue(a, p) else e.getHistoricalAxisValue(a, p, h)
    val xy = floatArrayOf(axis(MotionEvent.AXIS_X), axis(MotionEvent.AXIS_Y))
    Matrix().also { camera.invert(it) }.mapPoints(xy)
    val prev = pts.lastOrNull()
    if (prev != null) { // StreamLine stabilisation
      xy[0] = prev[0] + (xy[0] - prev[0]) * 0.55f
      xy[1] = prev[1] + (xy[1] - prev[1]) * 0.55f
      if (hypot(xy[0] - prev[0], xy[1] - prev[1]) < 1f) return
    }
    pts.add(floatArrayOf(xy[0], xy[1], axis(MotionEvent.AXIS_PRESSURE).coerceIn(0f, 1f),
      axis(MotionEvent.AXIS_TILT), axis(MotionEvent.AXIS_ORIENTATION)))
    if (pts.size > 2) segment(null)
    if (pts.size > 3) pts.removeAt(0)
  }

  // Catmull-Rom between the two points before the newest one (or the final span when end != null)
  private fun segment(end: FloatArray?) {
    val n = pts.size
    val p3 = end ?: pts[n - 1]
    val p2 = if (end != null) pts[n - 1] else pts[n - 2]
    val p1 = if (end != null) pts[n - 2] else pts[max(0, n - 3)]
    val p0 = pts[max(0, n - if (end != null) 3 else 4)]
    val length = hypot(p2[0] - p1[0], p2[1] - p1[1])
    val spacing = max(1f, size * 0.08f)
    val out = mutableListOf<Stamp>()
    var d = carry
    while (d < length) {
      val t = d / length
      fun c(k: Int) = 0.5f * (2 * p1[k] + (p2[k] - p0[k]) * t +
        (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t +
        (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * t * t * t)
      val pressure = p1[2] + (p2[2] - p1[2]) * t
      val tilt = (p2[3] / 1.2f).coerceIn(0f, 1f)
      val r = size / 2 * (0.25f + 0.75f * pressure)
      val load = (1f - (travelled + d) / 7000f).coerceAtLeast(0.25f)
      val alpha = opacity * (0.25f + 0.75f * pressure) * 0.6f
      out.add(Stamp(c(0), c(1), r * (1 + 1.5f * tilt), r * (1 - 0.6f * tilt),
        p2[4] - (PI / 2).toFloat() - rotationRad,
        floatArrayOf(rgb[0], rgb[1], rgb[2], alpha), bristle && !eraser, load, eraser))
      d += spacing
    }
    carry = d - length
    travelled += length
    if (out.isNotEmpty()) gl { paint(out) }
  }

  // Fingers only move the canvas or tap, so a resting palm can never paint
  private fun gesture(e: MotionEvent) {
    val action = e.actionMasked
    if (action == MotionEvent.ACTION_UP && e.eventTime - downTime < 300 && moved < 40f) {
      if (fingers == 2) gl { undo() } else if (fingers == 3) gl { redo() }
    }
    fingers = max(fingers, e.pointerCount)
    if (action != MotionEvent.ACTION_MOVE || e.pointerCount != 2) { last = null; return }
    val cx = (e.getX(0) + e.getX(1)) / 2
    val cy = (e.getY(0) + e.getY(1)) / 2
    val dist = max(1f, hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)))
    val angle = atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))
    last?.let { (lx, ly, ld, la) ->
      var turn = angle - la
      if (turn > PI) turn -= (2 * PI).toFloat()
      if (turn < -PI) turn += (2 * PI).toFloat()
      moved += hypot(cx - lx, cy - ly) + abs(dist - ld)
      if (moved >= 40f) {
        camera.postTranslate(cx - lx, cy - ly)
        camera.postScale(dist / ld, dist / ld, cx, cy)
        camera.postRotate(Math.toDegrees(turn.toDouble()).toFloat(), cx, cy)
        rotationRad += turn
        pushView()
      }
    }
    last = floatArrayOf(cx, cy, dist, angle)
  }

  private operator fun FloatArray.component4() = this[3]
}
