package com.rainsoundsleep.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.rainsoundsleep.app.data.DiaryEntry
import com.rainsoundsleep.app.data.DiaryInsights
import com.rainsoundsleep.app.data.DiarySummary
import com.rainsoundsleep.app.data.DiaryTag
import com.rainsoundsleep.app.data.clockRel
import com.rainsoundsleep.app.data.durationText
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The sleep diary as a printable A4 PDF – meant to be taken to the doctor or a sleep therapist:
 * summary, a sleep chart (one bar per night, as on paper sleep diaries), the full table and notes.
 */
object DiaryPdf {
    private const val W = 595f
    private const val H = 842f
    private const val M = 40f

    private val ink = Color.rgb(28, 36, 52)
    private val dim = Color.rgb(105, 115, 135)
    private val line = Color.rgb(215, 221, 232)
    private val blue = Color.rgb(58, 110, 200)
    private val blueSoft = Color.rgb(198, 216, 245)
    private val zebra = Color.rgb(244, 247, 252)

    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private fun paint(size: Float, color: Int = ink, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; textAlign = align
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    /** Writes the PDF for [entries] (any order) to [out]. */
    fun write(entries: List<DiaryEntry>, out: OutputStream) {
        val nights = entries.sortedBy { it.night }
        val doc = PdfDocument()
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var c: Canvas
        var y = 0f

        fun footer() {
            val p = paint(7.5f, dim)
            c.drawLine(M, H - 34f, W - M, H - 34f, Paint().apply { color = line; strokeWidth = 0.6f })
            c.drawText(
                "Selbstauskunft, keine Diagnose · Fragen nach dem Consensus Sleep Diary (Carney et al., SLEEP 2012) · RainSoundSleep",
                M, H - 22f, p,
            )
            c.drawText("Seite $pageNo", W - M, H - 22f, paint(7.5f, dim, align = Paint.Align.RIGHT))
        }

        fun newPage() {
            if (pageNo > 0) {
                footer(); doc.finishPage(page)
            }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
            c = page.canvas
            y = M
        }

        fun ensure(space: Float) {
            if (y + space > H - 48f) newPage()
        }

        newPage()

        // ---------------------------------------------------------------- header
        c.drawRect(0f, 0f, W, 86f, Paint().apply { color = Color.rgb(16, 28, 52) })
        c.drawText("Schlaftagebuch", M, 44f, paint(24f, Color.WHITE, bold = true))
        val from = nights.firstOrNull()?.let { LocalDate.ofEpochDay(it.night).format(dateFmt) } ?: "–"
        val to = nights.lastOrNull()?.let { LocalDate.ofEpochDay(it.night + 1).format(dateFmt) } ?: "–"
        c.drawText(
            "Zeitraum $from – $to · ${nights.size} Nächte · erstellt am ${LocalDate.now().format(dateFmt)}",
            M, 66f, paint(10f, Color.rgb(190, 205, 230)),
        )
        y = 112f

        if (nights.isEmpty()) {
            c.drawText("Keine Einträge im gewählten Zeitraum.", M, y, paint(11f))
            footer(); doc.finishPage(page)
            doc.writeTo(out); doc.close(); return
        }

        // ---------------------------------------------------------------- summary
        val s = DiarySummary.of(nights)!!
        c.drawText("Zusammenfassung (Durchschnitt pro Nacht)", M, y, paint(12f, bold = true)); y += 10f
        val cells = listOf(
            "Schlafdauer" to durationText(s.tst),
            "Zeit im Bett" to durationText(s.tib),
            "Schlafeffizienz" to "${(s.efficiency * 100).roundToInt()} %",
            "Einschlafdauer" to "${s.sol} min",
            "Wach in der Nacht" to "${s.waso} min",
            "Aufwachen" to "%.1f×".format(s.wakeCount),
            "Schlafqualität" to (s.quality?.let { "%.1f / 5".format(it) } ?: "–"),
            "Erholt am Morgen" to (s.rested?.let { "%.1f / 5".format(it) } ?: "–"),
            "Aufstehzeit schwankt" to "± ${s.wakeSd} min",
            "Einschlafzeit schwankt" to "± ${s.bedSd} min",
        )
        val cw = (W - 2 * M) / 5f
        cells.forEachIndexed { i, (k, v) ->
            val cx = M + (i % 5) * cw
            val cy = y + (i / 5) * 44f
            c.drawRoundRect(RectF(cx + 2, cy + 4, cx + cw - 2, cy + 40), 6f, 6f, Paint().apply { color = zebra })
            c.drawText(k, cx + 9, cy + 18, paint(8f, dim))
            c.drawText(v, cx + 9, cy + 34, paint(13f, ink, bold = true))
        }
        y += 100f
        c.drawText(
            "Schlafeffizienz = Schlafdauer ÷ Zeit im Bett. Werte ab etwa 85 % gelten als gut.",
            M, y, paint(8f, dim),
        )
        y += 22f

        // ---------------------------------------------------------------- chart
        val chart = nights.takeLast(31)
        c.drawText(
            "Schlafbalken" + if (chart.size < nights.size) " (letzte ${chart.size} Nächte)" else "",
            M, y, paint(12f, bold = true),
        )
        y += 8f
        val startRel = 19 * 60 // 19:00
        val endRel = 24 * 60 + 13 * 60 // 13:00 next day
        val labelW = 74f
        val gx = M + labelW
        val gw = W - M - gx
        fun xOf(rel: Int) = gx + gw * ((rel - startRel).toFloat() / (endRel - startRel)).coerceIn(0f, 1f)
        val rowH = (300f / chart.size).coerceIn(9f, 16f)
        val chartH = rowH * chart.size
        ensure(chartH + 50f)
        y += 14f
        val hourP = paint(7.5f, dim, align = Paint.Align.CENTER)
        for (h in 0..18) {
            val rel = startRel + h * 60
            val x = xOf(rel)
            c.drawLine(x, y, x, y + chartH, Paint().apply { color = line; strokeWidth = if (h % 3 == 2) 0.8f else 0.3f })
            if (h % 2 == 1) c.drawText(clockRel(rel).substring(0, 2), x, y - 3f, hourP)
        }
        chart.forEachIndexed { i, e ->
            val ry = y + i * rowH
            if (i % 2 == 0) c.drawRect(M, ry, W - M, ry + rowH, Paint().apply { color = zebra; alpha = 140 })
            c.drawText(DiaryInsights.nightLabel(e.night).substringBefore(" →"), M, ry + rowH * 0.72f, paint((rowH * 0.6f).coerceAtMost(8.5f), ink))
            val pad = rowH * 0.18f
            c.drawRect(xOf(e.bedMin), ry + pad, xOf(e.outOfBedMin), ry + rowH - pad, Paint().apply { color = blueSoft })
            c.drawRect(xOf(e.lightsOutMin + e.solMin), ry + pad, xOf(e.finalWakeMin), ry + rowH - pad, Paint().apply { color = blue })
            if (e.napMin > 0) c.drawText("+${e.napMin}′ Nickerchen", W - M - 2, ry + rowH * 0.72f, paint(6.5f, dim, align = Paint.Align.RIGHT))
        }
        y += chartH + 14f
        c.drawRect(M, y - 7, M + 14, y + 1, Paint().apply { color = blueSoft })
        c.drawText("im Bett", M + 18, y, paint(8f, dim))
        c.drawRect(M + 70, y - 7, M + 84, y + 1, Paint().apply { color = blue })
        c.drawText("geschlafen (Einschlafen bis Aufwachen; nächtliche Wachzeit siehe Tabelle)", M + 88, y, paint(8f, dim))
        y += 26f

        // ---------------------------------------------------------------- table
        val cols = listOf(
            "Nacht" to 70f, "Bett" to 32f, "Licht aus" to 38f, "Einschl." to 36f, "Wach" to 44f,
            "Aufgew." to 36f, "Aufgest." to 38f, "Schlaf" to 44f, "Eff." to 30f, "Qual." to 28f, "Erholt" to 30f,
        )
        val tagW = W - 2 * M - cols.sumOf { it.second.toDouble() }.toFloat()
        val rowT = 15f
        fun tableHeader() {
            c.drawText("Einträge", M, y, paint(12f, bold = true))
            y += 8f
            var x = M
            c.drawRect(M, y, W - M, y + rowT, Paint().apply { color = Color.rgb(16, 28, 52) })
            (cols + ("Einflüsse" to tagW)).forEach { (name, w) ->
                c.drawText(name, x + 3, y + 10.5f, paint(7.5f, Color.WHITE, bold = true))
                x += w
            }
            y += rowT
        }
        ensure(rowT * 3 + 20f)
        y += 4f
        tableHeader()
        val cellP = paint(7.5f)
        nights.forEachIndexed { i, e ->
            if (y + rowT > H - 48f) {
                newPage(); tableHeader()
            }
            if (i % 2 == 1) c.drawRect(M, y, W - M, y + rowT, Paint().apply { color = zebra })
            val values = listOf(
                DiaryInsights.nightLabel(e.night).substringBefore(" →"),
                clockRel(e.bedMin), clockRel(e.lightsOutMin), "${e.solMin} min",
                "${e.wakeCount}× ${e.wasoMin}′", clockRel(e.finalWakeMin), clockRel(e.outOfBedMin),
                durationText(e.tstMin), "${(e.efficiency * 100).roundToInt()} %",
                if (e.quality > 0) "${e.quality}/5" else "–", if (e.rested > 0) "${e.rested}/5" else "–",
            )
            var x = M
            values.forEachIndexed { j, v ->
                c.drawText(v, x + 3, y + 10.5f, cellP)
                x += cols[j].second
            }
            val tags = DiaryTag.entries.filter { e.has(it) }.map { it.short } +
                listOfNotNull(e.napMin.takeIf { it > 0 }?.let { "Nickerchen ${it}′" }, e.mix.takeIf { it.isNotBlank() }?.let { "Regen" })
            val tagText = tags.joinToString(", ")
            val n = cellP.breakText(tagText, true, tagW - 6, null)
            c.drawText(if (n < tagText.length) tagText.take((n - 1).coerceAtLeast(0)) + "…" else tagText, x + 3, y + 10.5f, cellP)
            y += rowT
        }
        c.drawLine(M, y, W - M, y, Paint().apply { color = line; strokeWidth = 0.6f })
        y += 24f

        // ---------------------------------------------------------------- notes
        val noted = nights.filter { it.note.isNotBlank() || it.gratitude.isNotBlank() || it.tension > 0 }
        if (noted.isNotEmpty()) {
            ensure(60f)
            c.drawText("Notizen", M, y, paint(12f, bold = true))
            y += 16f
            val textP = paint(8.5f)
            noted.forEach { e ->
                val lines = buildList {
                    if (e.tension > 0) add("Anspannung beim Zubettgehen: ${e.tension}/5")
                    if (e.gratitude.isNotBlank()) add("Gute Dinge: " + e.gratitude.replace('\n', ' '))
                    if (e.note.isNotBlank()) add(e.note.replace('\n', ' '))
                }.flatMap { wrap(it, textP, W - 2 * M - 80f) }
                ensure(lines.size * 12f + 8f)
                c.drawText(DiaryInsights.nightLabel(e.night).substringBefore(" →"), M, y, paint(8.5f, dim, bold = true))
                lines.forEach { l ->
                    c.drawText(l, M + 80f, y, textP); y += 12f
                }
                y += 4f
            }
        }

        footer()
        doc.finishPage(page)
        doc.writeTo(out)
        doc.close()
    }

    private fun wrap(text: String, p: Paint, width: Float): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            var n = p.breakText(rest, true, width, null)
            if (n < rest.length) {
                val space = rest.lastIndexOf(' ', n)
                if (space > n / 2) n = space
            }
            out += rest.substring(0, n).trim()
            rest = rest.substring(n).trim()
        }
        return out
    }

    /** Writes the PDF to the app's cache and returns a share intent for it. */
    fun shareIntent(context: Context, entries: List<DiaryEntry>): Intent {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only ever keep the latest export
        val file = File(dir, fileName())
        file.outputStream().use { write(entries, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Schlaftagebuch")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "Schlaftagebuch teilen").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun fileName(): String = "Schlaftagebuch_${LocalDate.now()}.pdf"
}
