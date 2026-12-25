package com.example.roomtape.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import androidx.core.content.FileProvider
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.ExportImageFormat
import com.example.roomtape.core.model.LevelData
import com.example.roomtape.core.model.ObjectCategory
import com.example.roomtape.core.model.OpeningType
import com.example.roomtape.core.model.Room
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.units.UnitMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

object PlanExporter {

    private const val PAGE_W = 1240
    private const val PAGE_H = 1754

    /**
     * Generates a scaled PDF with one page per floor/level.
     */
    suspend fun exportProjectPdf(
        context: Context,
        projectName: String,
        levels: List<LevelData>,
        units: UnitPrefs
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            levels.forEachIndexed { idx, level ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, idx + 1).create()
                val page = doc.startPage(pageInfo)
                drawLevelSheet(
                    canvas = page.canvas,
                    width = PAGE_W,
                    height = PAGE_H,
                    projectName = projectName,
                    level = level,
                    pageLabel = "Floor ${idx + 1} of ${levels.size}",
                    units = units
                )
                doc.finishPage(page)
            }
            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safe = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(outDir, "roomtape_${safe}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            file
        } finally {
            doc.close()
        }
    }

    /**
     * Exports one image per floor/level in PNG, JPEG, or WebP format.
     */
    suspend fun exportLevelImages(
        context: Context,
        projectName: String,
        levels: List<LevelData>,
        units: UnitPrefs,
        format: ExportImageFormat
    ): List<File> = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeProj = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        levels.mapIndexed { idx, level ->
            val bitmap = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawLevelSheet(
                canvas = canvas,
                width = 1600,
                height = 1200,
                projectName = projectName,
                level = level,
                pageLabel = "Floor ${idx + 1} of ${levels.size}",
                units = units
            )
            val safeLvl = level.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(outDir, "roomtape_${safeProj}_${idx + 1}_${safeLvl}.${format.extension}")
            FileOutputStream(file).use { out ->
                val compressFmt = when (format) {
                    ExportImageFormat.PNG -> Bitmap.CompressFormat.PNG
                    ExportImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
                    ExportImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                val quality = if (format == ExportImageFormat.PNG) 100 else 90
                bitmap.compress(compressFmt, quality, out)
            }
            bitmap.recycle()
            file
        }
    }

    fun shareFiles(context: Context, files: List<File>, mimeType: String, title: String) {
        if (files.isEmpty()) return
        val authority = "${context.packageName}.fileprovider"
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, authority, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawLevelSheet(
        canvas: Canvas,
        width: Int,
        height: Int,
        projectName: String,
        level: LevelData,
        pageLabel: String,
        units: UnitPrefs
    ) {
        canvas.drawColor(Color.parseColor("#F7F7F4"))

        val teal = Color.parseColor("#0F766E")
        val ink = Color.parseColor("#11181C")
        val muted = Color.parseColor("#52606D")
        val gridCol = Color.parseColor("#E2E5E2")

        // Header block
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 20f
        }
        canvas.drawText("$projectName — ${level.name}", 56f, 70f, headerPaint)
        val totalSqM = level.rooms.sumOf { RoomTapeGeometry.polygonArea(it.vertices.map { v -> Vec2(v.x, v.y) }) }
        canvas.drawText(
            "$pageLabel  ·  Measured floor area: ${UnitMath.formatArea(totalSqM, units.areaUnit)}",
            56f,
            104f,
            subPaint
        )

        // Subtle north arrow (top-right)
        val nCx = width - 90f
        val nCy = 80f
        val nPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = teal; strokeWidth = 3f; style = Paint.Style.STROKE }
        canvas.drawCircle(nCx, nCy, 28f, nPaint)
        val arrowPath = Path().apply {
            moveTo(nCx, nCy - 20f)
            lineTo(nCx - 8f, nCy + 8f)
            lineTo(nCx, nCy + 2f)
            lineTo(nCx + 8f, nCy + 8f)
            close()
        }
        nPaint.style = Paint.Style.FILL
        canvas.drawPath(arrowPath, nPaint)
        canvas.drawText("N", nCx - 7f, nCy + 23f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 16f; typeface = Typeface.DEFAULT_BOLD })

        // Plan drawing frame
        val scheduleHeight = if (height > 1400) 290f else 180f
        val frame = RectF(56f, 132f, width - 56f, height - scheduleHeight)
        canvas.drawRect(frame, Paint().apply { color = Color.WHITE; style = Paint.Style.FILL })
        canvas.drawRect(frame, Paint().apply { color = Color.parseColor("#CBD2D9"); style = Paint.Style.STROKE; strokeWidth = 2f })

        // Grid inside frame
        val gPaint = Paint().apply { color = gridCol; strokeWidth = 1f }
        var gx = frame.left + 40f
        while (gx < frame.right) { canvas.drawLine(gx, frame.top, gx, frame.bottom, gPaint); gx += 40f }
        var gy = frame.top + 40f
        while (gy < frame.bottom) { canvas.drawLine(frame.left, gy, frame.right, gy, gPaint); gy += 40f }

        // Gather bounding box in metres
        val allPts = mutableListOf<Vec2>()
        level.rooms.forEach { allPts.addAll(RoomTapeGeometry.roomToWorldPolygon(it)) }
        level.objects.forEach {
            allPts.add(Vec2(it.xM - it.widthM * 0.5, it.yM - it.depthM * 0.5))
            allPts.add(Vec2(it.xM + it.widthM * 0.5, it.yM + it.depthM * 0.5))
        }

        if (allPts.isEmpty()) {
            canvas.drawText("No rooms placed on this floor yet.", frame.centerX() - 180f, frame.centerY(), subPaint)
        } else {
            val minX = allPts.minOf { it.x }
            val maxX = allPts.maxOf { it.x }
            val minY = allPts.minOf { it.y }
            val maxY = allPts.maxOf { it.y }
            val spanX = (maxX - minX).coerceAtLeast(1.0)
            val spanY = (maxY - minY).coerceAtLeast(1.0)
            val pad = 80f
            val scale = min((frame.width() - pad * 2) / spanX, (frame.height() - pad * 2) / spanY).toFloat()
            val offsetX = frame.left + (frame.width() - (spanX * scale).toFloat()) * 0.5f - (minX * scale).toFloat()
            val offsetY = frame.top + (frame.height() - (spanY * scale).toFloat()) * 0.5f - (minY * scale).toFloat()

            fun toScreen(p: Vec2) = Pair(offsetX + (p.x * scale).toFloat(), offsetY + (p.y * scale).toFloat())

            // Draw rooms
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6F4F2"); style = Paint.Style.FILL }
            val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            val estPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = teal
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                textSize = 16f
                typeface = Typeface.MONOSPACE
                textAlign = Paint.Align.CENTER
            }
            val roomLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                textSize = 22f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            level.rooms.forEach { room ->
                val worldPoly = RoomTapeGeometry.roomToWorldPolygon(room)
                if (worldPoly.size >= 3) {
                    val path = Path()
                    worldPoly.forEachIndexed { idx, p ->
                        val (sx, sy) = toScreen(p)
                        if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                    }
                    path.close()
                    canvas.drawPath(path, fillPaint)

                    // Walls with exact thickness + trust style (solid verified vs dashed estimated)
                    if (level.layers.structure) {
                        val vIndex = room.vertices.mapIndexed { idx, v -> v.id to worldPoly[idx] }.toMap()
                        room.walls.forEach { w ->
                            val a = vIndex[w.startVertexId] ?: return@forEach
                            val b = vIndex[w.endVertexId] ?: return@forEach
                            val (ax, ay) = toScreen(a)
                            val (bx, by) = toScreen(b)
                            val thickPx = (w.thicknessM * scale).toFloat().coerceIn(4f, 22f)
                            val wp = if (w.length.isVerified) wallPaint else estPaint
                            wp.strokeWidth = thickPx
                            canvas.drawLine(ax, ay, bx, by, wp)

                            // Openings
                            if (level.layers.openings) {
                                val lenM = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-4)
                                val ux = (b.x - a.x) / lenM
                                val uy = (b.y - a.y) / lenM
                                w.openings.forEach { op ->
                                    val sPt = Vec2(a.x + ux * op.offsetM, a.y + uy * op.offsetM)
                                    val ePt = Vec2(a.x + ux * (op.offsetM + op.widthM), a.y + uy * (op.offsetM + op.widthM))
                                    val (osx, osy) = toScreen(sPt)
                                    val (oex, oey) = toScreen(ePt)
                                    // Clear wall gap
                                    canvas.drawLine(osx, osy, oex, oey, Paint().apply { color = Color.WHITE; strokeWidth = thickPx + 2f })
                                    if (op.type.isWindow) {
                                        canvas.drawLine(osx, osy, oex, oey, Paint().apply { color = teal; strokeWidth = 3f })
                                    } else if (!op.type.isOpenPassage) {
                                        // Door arc
                                        val r = hypot((oex - osx).toDouble(), (oey - osy).toDouble()).toFloat()
                                        val startDeg = Math.toDegrees(atan2((oey - osy).toDouble(), (oex - osx).toDouble())).toFloat()
                                        canvas.drawArc(
                                            RectF(osx - r, osy - r, osx + r, osy + r),
                                            startDeg,
                                            -90f,
                                            false,
                                            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = teal; style = Paint.Style.STROKE; strokeWidth = 2f }
                                        )
                                    }
                                }
                            }

                            if (level.layers.dimensions) {
                                val mx = (ax + bx) * 0.5f
                                val my = (ay + by) * 0.5f - 10f
                                canvas.drawText(UnitMath.formatDimension(w.length, units), mx, my, dimPaint)
                            }
                        }
                    }

                    // Room label & measured floor area
                    val cx = worldPoly.map { it.x }.average()
                    val cy = worldPoly.map { it.y }.average()
                    val (scx, scy) = toScreen(Vec2(cx, cy))
                    val area = RoomTapeGeometry.polygonArea(room.vertices.map { Vec2(it.x, it.y) })
                    canvas.drawText(room.name, scx, scy - 4f, roomLabelPaint)
                    canvas.drawText(
                        UnitMath.formatArea(area, units.areaUnit),
                        scx,
                        scy + 20f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 17f; textAlign = Paint.Align.CENTER }
                    )
                }
            }

            // Placed objects & stairs
            level.objects.forEach { obj ->
                if (obj.type.category == ObjectCategory.UTILITIES && !level.layers.utilities) return@forEach
                if (obj.type.category != ObjectCategory.UTILITIES && !level.layers.furnitureAndFixtures) return@forEach
                val (ox, oy) = toScreen(Vec2(obj.xM, obj.yM))
                val ow = (obj.widthM * scale).toFloat().coerceAtLeast(16f)
                val od = (obj.depthM * scale).toFloat().coerceAtLeast(16f)
                canvas.save()
                canvas.rotate(obj.rotationDeg.toFloat(), ox, oy)
                val rect = RectF(ox - ow * 0.5f, oy - od * 0.5f, ox + ow * 0.5f, oy + od * 0.5f)
                canvas.drawRect(rect, Paint().apply { color = Color.parseColor("#E0F2F1"); style = Paint.Style.FILL })
                canvas.drawRect(rect, Paint().apply { color = teal; style = Paint.Style.STROKE; strokeWidth = 2f })
                canvas.drawText(
                    if (obj.type.category == ObjectCategory.STAIRS) {
                        if (obj.stairsGoingUp) "↑ ${obj.label}" else "↓ ${obj.label}"
                    } else obj.label,
                    ox,
                    oy + 5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 12f; textAlign = Paint.Align.CENTER }
                )
                canvas.restore()
            }

            // Scale bar (1 m / 2 m)
            val barMetres = if (spanX > 6.0) 2.0 else 1.0
            val barPx = (barMetres * scale).toFloat().coerceIn(60f, 240f)
            val bx0 = frame.left + 32f
            val by0 = frame.bottom - 32f
            canvas.drawLine(bx0, by0, bx0 + barPx, by0, Paint().apply { color = ink; strokeWidth = 4f })
            canvas.drawLine(bx0, by0 - 8f, bx0, by0 + 8f, Paint().apply { color = ink; strokeWidth = 3f })
            canvas.drawLine(bx0 + barPx, by0 - 8f, bx0 + barPx, by0 + 8f, Paint().apply { color = ink; strokeWidth = 3f })
            canvas.drawText(
                UnitMath.formatLength(barMetres, units.lengthUnit, units.inchFraction),
                bx0 + barPx * 0.5f,
                by0 - 12f,
                dimPaint
            )
        }

        // Footer schedule & honest disclaimer
        val footY = height - scheduleHeight + 40f
        val schedTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        canvas.drawText("Room Summary (Measured Floor Area)", 56f, footY, schedTitle)
        var rowY = footY + 30f
        level.rooms.take(5).forEach { rm ->
            val area = RoomTapeGeometry.polygonArea(rm.vertices.map { Vec2(it.x, it.y) })
            val verifiedCount = rm.walls.count { it.length.isVerified }
            canvas.drawText(
                "${rm.name}: ${UnitMath.formatArea(area, units.areaUnit)}  ·  ${rm.walls.size} walls ($verifiedCount verified)",
                56f,
                rowY,
                subPaint
            )
            rowY += 26f
        }
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 14f }
        canvas.drawText(
            "Generated by RoomTape · Planning estimate only (not for cutting material, ordering countertops, or legal surveys). Dashed walls = AR estimate (~); solid = verified.",
            56f,
            height - 28f,
            discPaint
        )
    }
}
