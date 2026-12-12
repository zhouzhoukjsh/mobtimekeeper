package com.zhousys.mobtimekeeper.wall

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.engine.Engine as TaskEngine
import com.zhousys.mobtimekeeper.engine.Mode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class KeeperWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = KeeperEngine()

    inner class KeeperEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        private val dateFmt = SimpleDateFormat("M 月 d 日 EEEE", Locale.CHINA)

        private var visible = false
        private var w = 1080
        private var h = 2340

        private var bg: Bitmap? = null
        private var bgUri = ""

        private var bgLum = 0.5f

        private var colTime = "#14213D"
        private var colSub = "#5E7568"
        private var colTitle = "#0C7F43"
        private var colValue = "#14213D"
        private var colHint = "#6E8377"
        private var colMotto = "#4E6459"
        private var colBarBg = "#DCEBE2"

        private val ticker = object : Runnable {
            override fun run() {
                drawFrame()
                handler.postDelayed(this, 1000)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(ticker)
            if (visible) {
                drawFrame()
                handler.postDelayed(ticker, 1000)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width.coerceAtLeast(1)
            h = height.coerceAtLeast(1)
            drawFrame()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            handler.removeCallbacks(ticker)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacksAndMessages(null)
            super.onDestroy()
        }

        private fun drawFrame() {
            if (!visible) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas() ?: return
                render(canvas)
            } catch (e: Exception) {

            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                    }
                }
            }
        }

        private fun render(c: Canvas) {
            val fw = w.toFloat()
            val fh = h.toFloat()
            val s = fw / 1080f
            val st = Store.settings

            paint.reset()
            paint.isAntiAlias = true
            paint.shader = null

            val custom = ensureBg()
            val onImg = custom != null
            var shadowColor = Color.argb(150, 255, 255, 255)

            if (custom != null) {
                drawCover(c, custom, fw, fh)

                if (bgLum < 0.5f) {
                    paint.color = Color.argb(50, 0, 0, 0)
                    c.drawRect(0f, 0f, fw, fh, paint)
                    colTime = "#FDFEFD"
                    colSub = "#D2E2D8"
                    colTitle = "#A8E0C0"
                    colValue = "#FFFFFF"
                    colHint = "#C6DACD"
                    colMotto = "#E6F0EA"
                    colBarBg = "#33FFFFFF"
                    shadowColor = Color.argb(160, 0, 0, 0)
                } else {
                    colTime = "#16241C"
                    colSub = "#3C4F45"
                    colTitle = "#0A6B3A"
                    colValue = "#16241C"
                    colHint = "#42574B"
                    colMotto = "#2F4238"
                    colBarBg = "#59FFFFFF"
                    shadowColor = Color.argb(200, 255, 255, 255)
                }
            } else {

                paint.shader = LinearGradient(
                    0f, 0f, 0f, fh,
                    Color.parseColor("#F9FCFA"),
                    Color.parseColor("#E2F0E8"),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, fw, fh, paint)
                paint.shader = null
                colTime = "#14213D"
                colSub = "#5E7568"
                colTitle = "#0C7F43"
                colValue = "#14213D"
                colHint = "#6E8377"
                colMotto = "#4E6459"
                colBarBg = "#DCEBE2"
            }

            if (onImg) {
                paint.setShadowLayer(7f * s, 0f, 2f * s, shadowColor)
            } else {
                paint.clearShadowLayer()
            }

            var y = fh * 0.30f
            if (st.wallTime) {
                paint.color = Color.parseColor(colTime)
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                paint.textSize = 140f * s
                paint.letterSpacing = 0.04f
                c.drawText(timeFmt.format(Date()), fw / 2f, y, paint)
                paint.letterSpacing = 0f
                y += 58f * s
            }
            if (st.wallDate) {
                paint.color = Color.parseColor(colSub)
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 34f * s
                c.drawText(dateFmt.format(Date()), fw / 2f, y, paint)
            }

            if (st.wallTask) {
                drawTask(c, fw, fh, s)
            } else if (st.wallStats) {
                drawToday(c, fw, fh, s)
            }

            val motto = st.motto
            if (st.wallMotto && motto.isNotEmpty()) {
                paint.color = Color.parseColor(colMotto)
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 32f * s
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                c.drawText("“$motto”", fw / 2f, fh * 0.76f, paint)
            }
        }

        private fun drawCover(c: Canvas, bmp: Bitmap, fw: Float, fh: Float) {
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            if (bw <= 0f || bh <= 0f) return
            val scale = max(fw / bw, fh / bh)
            val dw = bw * scale
            val dh = bh * scale
            val left = (fw - dw) / 2f
            val top = (fh - dh) / 2f
            c.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
        }

        private fun ensureBg(): Bitmap? {
            val uriStr = Store.settings.wallBg
            if (uriStr == bgUri) return bg
            bgUri = uriStr
            try {
                bg?.recycle()
            } catch (e: Exception) {
            }
            bg = null
            if (uriStr.isEmpty()) return null
            bg = try {
                val uri = Uri.parse(uriStr)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1

                while (bounds.outWidth / (sample * 2) >= w * 2 && sample < 8) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } catch (e: Exception) {
                null
            }
            bg?.let { bgLum = luminance(it) }
            return bg
        }

        private fun luminance(bmp: Bitmap): Float {
            return try {
                val w = 32
                val h = 32
                val small = Bitmap.createScaledBitmap(bmp, w, h, true)
                var sum = 0.0
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        val c = small.getPixel(x, y)
                        sum += (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
                    }
                }
                if (small !== bmp) small.recycle()
                (sum / (w * h)).toFloat()
            } catch (e: Exception) {
                0.5f
            }
        }

        private fun drawTask(c: Canvas, fw: Float, fh: Float, s: Float) {
            val lock = TaskEngine.lock
            val pending = TaskEngine.pendingPrompt

            var title = ""
            var value = ""
            var hint = ""
            var progress = -1f

            when {
                lock != null -> {
                    title = lock.name
                    if (lock.reason == TaskEngine.REASON_FOCUS) {
                        val left = TaskEngine.focusRemaining()
                        value = fmtClock(left)
                        hint = if (TaskEngine.bypass) "白名单中，计时照走" else "专注中"
                        progress = focusProgress()
                    } else {
                        val left = TaskEngine.lockRemaining()
                        value = if (left > 0) fmtClock(left) else "锁机中"
                        hint = if (TaskEngine.bypass) "白名单中，计时照走" else "长专注"
                    }
                }
                TaskEngine.mode == Mode.FOCUS -> {
                    title = "专注中"
                    value = fmtClock(TaskEngine.focusRemaining())
                    hint = "专注结束才会解锁"
                    progress = focusProgress()
                }
                TaskEngine.mode == Mode.REST -> {
                    title = "休息中"
                    value = fmtClock(TaskEngine.restRemaining())
                    hint = "到点自动进入下一段"
                }
                pending != null -> {
                    title = "定时番茄 · ${pending.name}"
                    value = "待开始"
                    hint = "在手机上点「现在执行」"
                }
                else -> {

                    if (Store.settings.wallStats) drawToday(c, fw, fh, s)
                    return
                }
            }

            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            paint.color = Color.parseColor(colTitle)
            paint.textSize = 34f * s
            c.drawText(title.take(12), fw / 2f, fh * 0.50f, paint)

            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            paint.color = Color.parseColor(colValue)
            paint.textSize = 96f * s
            c.drawText(value, fw / 2f, fh * 0.548f, paint)

            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            paint.color = Color.parseColor(colHint)
            paint.textSize = 30f * s
            c.drawText(hint, fw / 2f, fh * 0.575f, paint)

            if (progress >= 0f) {
                val barW = fw * 0.42f
                val barH = 5f * s
                val left = (fw - barW) / 2f
                val top = fh * 0.592f
                paint.color = Color.parseColor(colBarBg)
                c.drawRoundRect(RectF(left, top, left + barW, top + barH), barH, barH, paint)
                paint.color = Color.parseColor("#16A05A")
                c.drawRoundRect(
                    RectF(left, top, left + barW * progress.coerceIn(0f, 1f), top + barH),
                    barH, barH, paint
                )
            }
        }

        private fun drawToday(c: Canvas, fw: Float, fh: Float, s: Float) {
            val d = Store.day()
            val items = listOf(
                Triple("${d.active / 60}", "分钟用机", colValue),
                Triple("${d.pomos}", "个番茄", colValue),
                Triple("${d.locks}", "次锁机", colValue),
            )
            paint.textAlign = Paint.Align.CENTER
            val y = fh * 0.48f
            val step = fw / 3f
            items.forEachIndexed { i, (v, label, color) ->
                val cx = step * (i + 0.5f)
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.color = Color.parseColor(color)
                paint.textSize = 64f * s
                c.drawText(v, cx, y, paint)

                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                paint.color = Color.parseColor(colSub)
                paint.textSize = 26f * s
                c.drawText(label, cx, y + 34f * s, paint)
            }
        }

        private fun focusProgress(): Float {
            return try {
                val total = TaskEngine.focusTotalLen()
                if (total <= 0) return -1f
                1f - TaskEngine.focusRemaining().toFloat() / total
            } catch (e: Exception) {
                -1f
            }
        }
    }
}
