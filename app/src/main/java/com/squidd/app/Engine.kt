package com.squidd.app

import android.content.Context
import android.opengl.GLSurfaceView
import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

const val W = 2304
const val H = 1440

class Stamp(val x: Float, val y: Float, val rx: Float, val ry: Float, val angle: Float,
            val color: FloatArray, val bristle: Boolean, val load: Float, val erase: Boolean)

class Surf(val tex: Int, val fbo: Int)

class Engine(private val ctx: Context) : GLSurfaceView.Renderer {
  private var brush = 0
  private var comp = 0
  private var vw = 1
  private var vh = 1
  private val layers = mutableListOf<Surf>()
  private val visible = mutableListOf<Boolean>()
  private var active = 0
  private val undos = ArrayDeque<Pair<Int, Surf>>()
  private val redos = ArrayDeque<Pair<Int, Surf>>()
  var view = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    layers.clear(); visible.clear(); undos.clear(); redos.clear(); active = 0
    brush = program("brush_vert.glsl", "brush_frag.glsl")
    comp = program("layer_vert.glsl", "layer_composite_frag.glsl")
    val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
    quad.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
    val b = IntArray(1)
    G.glGenBuffers(1, b, 0)
    G.glBindBuffer(G.GL_ARRAY_BUFFER, b[0])
    G.glBufferData(G.GL_ARRAY_BUFFER, 32, quad, G.GL_STATIC_DRAW)
    G.glEnableVertexAttribArray(0)
    G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 0, 0)
    addLayer()
  }

  private fun program(v: String, f: String): Int {
    val p = G.glCreateProgram()
    for ((type, name) in listOf(G.GL_VERTEX_SHADER to v, G.GL_FRAGMENT_SHADER to f)) {
      val s = G.glCreateShader(type)
      G.glShaderSource(s, ctx.assets.open(name).bufferedReader().use { it.readText() })
      G.glCompileShader(s)
      val ok = IntArray(1)
      G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
      check(ok[0] != 0) { G.glGetShaderInfoLog(s) }
      G.glAttachShader(p, s)
    }
    G.glLinkProgram(p)
    return p
  }

  private fun newSurf(): Surf {
    val t = IntArray(1); val f = IntArray(1)
    G.glGenTextures(1, t, 0)
    G.glBindTexture(G.GL_TEXTURE_2D, t[0])
    G.glTexStorage2D(G.GL_TEXTURE_2D, 1, G.GL_RGBA8, W, H)
    G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR)
    G.glGenFramebuffers(1, f, 0)
    G.glBindFramebuffer(G.GL_FRAMEBUFFER, f[0])
    G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_TEXTURE_2D, t[0], 0)
    G.glClearColor(0f, 0f, 0f, 0f)
    G.glClear(G.GL_COLOR_BUFFER_BIT)
    return Surf(t[0], f[0])
  }

  private fun free(s: Surf) {
    G.glDeleteTextures(1, intArrayOf(s.tex), 0)
    G.glDeleteFramebuffers(1, intArrayOf(s.fbo), 0)
  }

  fun addLayer() { layers.add(newSurf()); visible.add(true); active = layers.lastIndex }
  fun select(i: Int) { active = i }
  fun toggle(i: Int) { visible[i] = !visible[i] }

  fun beginStroke() {
    if (!visible[active]) return
    val copy = newSurf()
    G.glBindFramebuffer(G.GL_FRAMEBUFFER, layers[active].fbo)
    G.glBindTexture(G.GL_TEXTURE_2D, copy.tex)
    G.glCopyTexSubImage2D(G.GL_TEXTURE_2D, 0, 0, 0, 0, 0, W, H)
    undos.addLast(active to copy)
    if (undos.size > 12) free(undos.removeFirst().second)
    redos.forEach { free(it.second) }
    redos.clear()
  }

  fun undo() = swap(undos, redos)
  fun redo() = swap(redos, undos)
  private fun swap(from: ArrayDeque<Pair<Int, Surf>>, to: ArrayDeque<Pair<Int, Surf>>) {
    val (i, s) = from.removeLastOrNull() ?: return
    to.addLast(i to layers[i])
    layers[i] = s
  }

  private fun loc(p: Int, n: String) = G.glGetUniformLocation(p, n)

  fun paint(stamps: List<Stamp>) {
    if (!visible[active]) return
    G.glBindFramebuffer(G.GL_FRAMEBUFFER, layers[active].fbo)
    G.glViewport(0, 0, W, H)
    G.glUseProgram(brush)
    G.glEnable(G.GL_BLEND)
    G.glUniform2f(loc(brush, "uSize"), W.toFloat(), H.toFloat())
    for (s in stamps) {
      G.glBlendFunc(if (s.erase) G.GL_ZERO else G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
      G.glUniform2f(loc(brush, "uCenter"), s.x, s.y)
      G.glUniform2f(loc(brush, "uRadius"), s.rx, s.ry)
      G.glUniform1f(loc(brush, "uAngle"), s.angle)
      G.glUniform4fv(loc(brush, "uColor"), 1, s.color, 0)
      G.glUniform1f(loc(brush, "uBristle"), if (s.bristle) 1f else 0f)
      G.glUniform1f(loc(brush, "uLoad"), s.load)
      G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
    }
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { vw = width; vh = height }

  override fun onDrawFrame(gl: GL10?) {
    G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
    G.glViewport(0, 0, vw, vh)
    G.glClearColor(0.16f, 0.15f, 0.2f, 1f)
    G.glClear(G.GL_COLOR_BUFFER_BIT)
    G.glUseProgram(comp)
    G.glEnable(G.GL_BLEND)
    G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
    G.glUniformMatrix3fv(loc(comp, "uView"), 1, false, view, 0)
    G.glUniform2f(loc(comp, "uSize"), W.toFloat(), H.toFloat())
    G.glUniform2f(loc(comp, "uScreen"), vw.toFloat(), vh.toFloat())
    G.glUniform1f(loc(comp, "uPaper"), 1f)
    G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
    G.glUniform1f(loc(comp, "uPaper"), 0f)
    layers.forEachIndexed { i, s ->
      if (visible[i]) {
        G.glBindTexture(G.GL_TEXTURE_2D, s.tex)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
      }
    }
  }
}
