package it.triplette.polygenwatch.widget.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.data.BatteryState
import it.triplette.polygenwatch.data.WeatherSnapshot
import it.triplette.polygenwatch.design.Palette
import it.triplette.polygenwatch.design.Palettes
import it.triplette.polygenwatch.standby.NightPalette
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.LiveData
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Paints every canvas face off-device at the reference time (Mon 27 Oct, 14:37:20) and writes a
 * contact sheet per theme to app/build/face-previews/ for eyeballing. The analog hands, which
 * AnalogClock draws on the device, are composited here from the same drawables.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FacePreviewRenderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Europe/Rome")
    private val now = ZonedDateTime.of(2026, 10, 26, 14, 37, 20, 0, zone)

    private val data = LiveData(
        now = now.toInstant().toEpochMilli(),
        calendarAccess = false,
        event = null,
        battery = BatteryState(78, charging = false),
        nextAlarm = now.plusHours(17).toInstant().toEpochMilli(),
        weather = WeatherSnapshot(tempC = 16.0, code = 3, isDay = true, at = now.toInstant().toEpochMilli()),
    )

    @Test
    fun renderContactSheets() {
        val out = File("build/face-previews").apply { mkdirs() }
        listOf("dark" to Palettes.Dark, "light" to Palettes.Light).forEach { (name, palette) ->
            val sheet = sheet(palette, SIZE_DP)
            File(out, "faces-$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(File(out, "faces-dark.png").length() > 0)
    }

    /** 4x4 faces at a roomy launcher's size and at HyperOS's smaller one, both themes. */
    @Test
    fun renderLargeFaces() {
        val out = File("build/face-previews").apply { mkdirs() }
        ClockFace.entries.filter { it.large }.forEach { face ->
            listOf(340f, 250f).forEach { size ->
                listOf("dark" to Palettes.Dark, "light" to Palettes.Light).forEach { (name, palette) ->
                    val bitmap = face(face, palette, size)
                    File(out, "${face.name.lowercase()}-${size.toInt()}-$name.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
            }
        }
    }

    /** Analog faces with painted hands as HyperOS 4 gets them. */
    @Test
    fun renderPaintedHands() {
        val out = File("build/face-previews").apply { mkdirs() }
        val faces = listOf(ClockFace.ANALOG_MINIMAL, ClockFace.CIRCULAR_PROGRESS, ClockFace.ABSTRACT)
        val tile = (SIZE_DP * SCALE).toInt()
        val sheet = Bitmap.createBitmap(tile * faces.size, tile, Bitmap.Config.ARGB_8888)
        faces.forEachIndexed { i, face ->
            val fc = FaceCanvas(context, SIZE_DP, SIZE_DP, SCALE)
            val hands = face.painter!!.paint(fc, FaceInput(now, is24 = true, data = null))!!
            val before = fc.bitmaps[Role.TEXT]!!.copy(Bitmap.Config.ALPHA_8, false)
            fc.hands(hands, now.hour, now.minute)
            assertFalse(before.sameAs(fc.bitmaps[Role.TEXT]))
            val canvas = Canvas(sheet)
            Role.entries.forEach { role ->
                val layer = fc.bitmaps[role] ?: return@forEach
                canvas.drawBitmap(layer, (i * tile).toFloat(), 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = role.color(Palettes.Dark) })
            }
        }
        File(out, "painted-hands.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** HyperOS gives 2x2 widgets about 120dp; everything has to survive that too. */
    @Test
    fun renderSmallSheet() {
        val out = File("build/face-previews").apply { mkdirs() }
        val sheet = sheet(Palettes.Dark, SMALL_DP)
        File(out, "faces-small.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(out, "faces-small.png").length() > 0)
    }

    /** Stand-by's full-screen Dot Matrix, by day and in the night palette. */
    @Test
    fun renderStandby() {
        val out = File("build/face-previews").apply { mkdirs() }
        listOf("day" to Palettes.Dark, "night" to NightPalette).forEach { (name, palette) ->
            val fc = FaceCanvas(context, 400f, 200f, SCALE)
            Painters.dotMatrix.paint(fc, FaceInput(now, is24 = true, data = data))
            val bitmap = Bitmap.createBitmap((400 * SCALE).toInt(), (200 * SCALE).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(palette.bg)
            Role.entries.forEach { role ->
                val layer = fc.bitmaps[role] ?: return@forEach
                canvas.drawBitmap(layer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = role.color(palette) })
            }
            File(out, "standby-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(File(out, "standby-night.png").length() > 0)
    }

    private fun sheet(palette: Palette, sizeDp: Float): Bitmap {
        val faces = ClockFace.entries.filter { it.painter != null && !it.large }
        val tile = (sizeDp * SCALE).toInt()
        val gap = 24
        val cols = 4
        val rows = (faces.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(cols * (tile + gap) + gap, rows * (tile + gap) + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(if (palette == Palettes.Dark) 0xFF101418.toInt() else 0xFFD8D8D8.toInt())
        faces.forEachIndexed { i, face ->
            val x = gap + (i % cols) * (tile + gap)
            val y = gap + (i / cols) * (tile + gap)
            canvas.drawBitmap(face(face, palette, sizeDp), x.toFloat(), y.toFloat(), null)
        }
        return sheet
    }

    private fun face(face: ClockFace, palette: Palette, size: Float): Bitmap {
        val fc = FaceCanvas(context, size, size, SCALE)
        val input = FaceInput(now, is24 = true, data = if (face.live) data else null, secondZone = ZoneId.of("Asia/Tokyo"))
        val hands = face.painter!!.paint(fc, input)

        val out = Bitmap.createBitmap((size * SCALE).toInt(), (size * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = 20 * SCALE
        canvas.drawRoundRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.line })
        canvas.drawRoundRect(SCALE, SCALE, out.width - SCALE, out.height - SCALE, radius - SCALE, radius - SCALE, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.bg })
        Role.entries.forEach { role ->
            val layer = fc.bitmaps[role] ?: return@forEach
            canvas.drawBitmap(layer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = role.color(palette) })
        }
        hands?.let { drawHands(canvas, it, palette) }
        return out
    }

    private fun drawHands(canvas: Canvas, hands: Hands, palette: Palette) {
        val minuteDeg = (now.minute + now.second / 60f) * 6f
        val hourDeg = (now.hour % 12 + now.minute / 60f) * 30f
        val secondDeg = now.second * 6f
        val list = buildList {
            add((if (hands.thin) R.drawable.hand_thin_hour else R.drawable.hand_hour) to (hourDeg to palette.text))
            add((if (hands.thin) R.drawable.hand_thin_minute else R.drawable.hand_minute) to (minuteDeg to palette.text))
            if (hands.seconds) add(R.drawable.hand_second to (secondDeg to palette.accent))
        }
        val half = hands.diameter / 2 * SCALE
        val cx = hands.cx * SCALE
        val cy = hands.cy * SCALE
        list.forEach { (res, spec) ->
            val (deg, color) = spec
            val d = context.getDrawable(res)!!.mutate()
            d.setTint(color)
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            canvas.save()
            canvas.rotate(deg, cx, cy)
            d.draw(canvas)
            canvas.restore()
        }
    }

    private companion object {
        const val SIZE_DP = 170f
        const val SMALL_DP = 120f
        const val SCALE = 2.5f
    }
}
