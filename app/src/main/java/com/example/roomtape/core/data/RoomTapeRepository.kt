package com.example.roomtape.core.data

import android.content.Context
import android.net.Uri
import com.example.roomtape.core.diagnostics.DiagnosticsLogger
import com.example.roomtape.core.geometry.RoomTapeGeometry
import com.example.roomtape.core.model.AccuracyTrialLog
import com.example.roomtape.core.model.CURRENT_SCHEMA_VERSION
import com.example.roomtape.core.model.CaptureDraft
import com.example.roomtape.core.model.LevelData
import com.example.roomtape.core.model.ProjectSummary
import com.example.roomtape.core.model.QuickSave
import com.example.roomtape.core.model.UnitPrefs
import com.example.roomtape.core.model.Vec2
import com.example.roomtape.core.model.newId
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class RoomTapeRepository(
    private val context: Context,
    private val db: RoomTapeDatabase
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val levelAdapter = moshi.adapter(LevelData::class.java)
    private val unitAdapter = moshi.adapter(UnitPrefs::class.java)
    private val quickSaveAdapter = moshi.adapter(QuickSave::class.java)
    private val trialAdapter = moshi.adapter(AccuracyTrialLog::class.java)
    private val draftAdapter = moshi.adapter(CaptureDraft::class.java)
    private val projectAdapter = moshi.adapter(ProjectEntity::class.java)

    val projectSummaries: Flow<List<ProjectSummary>> = db.projectDao().observeAll().map { projects ->
        projects.map { p ->
            val levels = db.levelDao().getForProject(p.id).mapNotNull(::decodeLevel)
            val allRooms = levels.flatMap { it.rooms }
            val totalArea = allRooms.sumOf { RoomTapeGeometry.polygonArea(it.vertices.map { v -> Vec2(v.x, v.y) }) }
            val thumb = levels.firstOrNull()?.rooms?.map { RoomTapeGeometry.roomToWorldPolygon(it) }.orEmpty()
            ProjectSummary(
                id = p.id,
                name = p.name,
                createdAt = p.createdAt,
                updatedAt = p.updatedAt,
                unitPrefsOverride = p.unitPrefsJson?.let { runCatching { unitAdapter.fromJson(it) }.getOrNull() },
                defaultWallThicknessM = p.defaultWallThicknessM,
                levelCount = levels.size.coerceAtLeast(1),
                roomCount = allRooms.size,
                totalAreaSqM = totalArea,
                thumbnailRooms = thumb
            )
        }
    }

    val quickSaves: Flow<List<QuickSave>> = db.quickSaveDao().observeAll().map { list ->
        list.mapNotNull { runCatching { quickSaveAdapter.fromJson(it.payloadJson) }.getOrNull() }
    }

    val accuracyTrials: Flow<List<AccuracyTrialLog>> = db.accuracyTrialDao().observeAll().map { list ->
        list.mapNotNull { runCatching { trialAdapter.fromJson(it.payloadJson) }.getOrNull() }
    }

    val latestDraft: Flow<CaptureDraft?> = db.captureDraftDao().observeLatest().map { entity ->
        entity?.let { runCatching { draftAdapter.fromJson(it.payloadJson) }.getOrNull() }
    }

    fun observeLevels(projectId: String): Flow<List<LevelData>> =
        db.levelDao().observeForProject(projectId).map { list -> list.mapNotNull(::decodeLevel) }

    suspend fun getLevels(projectId: String): List<LevelData> =
        db.levelDao().getForProject(projectId).mapNotNull(::decodeLevel)

    suspend fun getProject(projectId: String): ProjectEntity? =
        db.projectDao().getById(projectId)

    suspend fun createProject(
        name: String,
        firstLevelName: String = "Ground",
        unitsOverride: UnitPrefs? = null,
        wallThicknessM: Double = 0.1143
    ): Pair<ProjectEntity, LevelData> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val proj = ProjectEntity(
            id = newId("proj"),
            name = name.trim().ifBlank { "Untitled Plan" },
            createdAt = now,
            updatedAt = now,
            unitPrefsJson = unitsOverride?.let { unitAdapter.toJson(it) },
            defaultWallThicknessM = wallThicknessM
        )
        val lvl = LevelData(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            id = newId("lvl"),
            projectId = proj.id,
            name = firstLevelName.trim().ifBlank { "Ground" },
            order = 0
        )
        db.projectDao().upsert(proj)
        saveLevel(lvl)
        DiagnosticsLogger.log("DATA", "Created project ${proj.id} (${proj.name})")
        proj to lvl
    }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        val existing = db.projectDao().getById(projectId) ?: return@withContext
        db.projectDao().upsert(existing.copy(name = newName.trim().ifBlank { existing.name }, updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateProject(projectId: String): String? = withContext(Dispatchers.IO) {
        val existing = db.projectDao().getById(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val newProjId = newId("proj")
        db.projectDao().upsert(
            existing.copy(
                id = newProjId,
                name = "${existing.name} (Copy)",
                createdAt = now,
                updatedAt = now
            )
        )
        val levels = getLevels(projectId)
        levels.forEach { lvl ->
            saveLevel(lvl.copy(id = newId("lvl"), projectId = newProjId))
        }
        newProjId
    }

    suspend fun deleteProject(projectId: String): Pair<ProjectEntity, List<LevelData>>? = withContext(Dispatchers.IO) {
        val proj = db.projectDao().getById(projectId) ?: return@withContext null
        val levels = getLevels(projectId)
        db.levelDao().deleteForProject(projectId)
        db.projectDao().deleteById(projectId)
        proj to levels
    }

    suspend fun restoreProject(snapshot: Pair<ProjectEntity, List<LevelData>>) = withContext(Dispatchers.IO) {
        db.projectDao().upsert(snapshot.first)
        snapshot.second.forEach { saveLevel(it) }
    }

    suspend fun saveLevel(level: LevelData) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val json = levelAdapter.toJson(level.copy(schemaVersion = CURRENT_SCHEMA_VERSION))
        db.levelDao().upsert(
            LevelEntity(
                id = level.id,
                projectId = level.projectId,
                name = level.name,
                sortOrder = level.order,
                schemaVersion = CURRENT_SCHEMA_VERSION,
                levelJson = json,
                updatedAt = now
            )
        )
        db.projectDao().getById(level.projectId)?.let { proj ->
            db.projectDao().upsert(proj.copy(updatedAt = now))
        }
    }

    suspend fun addLevel(projectId: String, name: String, copyOutlineFrom: LevelData? = null): LevelData =
        withContext(Dispatchers.IO) {
            val existing = getLevels(projectId)
            val nextOrder = (existing.maxOfOrNull { it.order } ?: -1) + 1
            val copiedRooms = copyOutlineFrom?.rooms?.map { rm ->
                rm.copy(
                    id = newId("rm"),
                    walls = rm.walls.map { it.copy(id = newId("w"), openings = emptyList()) }
                )
            }.orEmpty()
            val lvl = LevelData(
                id = newId("lvl"),
                projectId = projectId,
                name = name.trim().ifBlank { "Level ${nextOrder + 1}" },
                order = nextOrder,
                elevationM = nextOrder * 2.7432,
                rooms = copiedRooms
            )
            saveLevel(lvl)
            lvl
        }

    suspend fun saveQuickSave(save: QuickSave) = withContext(Dispatchers.IO) {
        db.quickSaveDao().upsert(
            QuickSaveEntity(
                id = save.id,
                projectId = save.projectId,
                createdAt = save.createdAt,
                payloadJson = quickSaveAdapter.toJson(save)
            )
        )
        DiagnosticsLogger.log("DATA", "QuickSave saved: ${save.label}")
    }

    suspend fun deleteQuickSave(id: String) = withContext(Dispatchers.IO) {
        db.quickSaveDao().deleteById(id)
    }

    suspend fun logAccuracyTrial(trial: AccuracyTrialLog) = withContext(Dispatchers.IO) {
        db.accuracyTrialDao().upsert(
            AccuracyTrialEntity(
                id = trial.id,
                timestamp = trial.timestamp,
                payloadJson = trialAdapter.toJson(trial)
            )
        )
        DiagnosticsLogger.log("STAGE0", "Trial logged truth=${"%.3f".format(trial.tapeTruthM)}m ar=${"%.3f".format(trial.arMeasuredM)}m err=${"%.2f".format(trial.errorPercent)}%")
    }

    suspend fun clearAccuracyTrials() = withContext(Dispatchers.IO) {
        db.accuracyTrialDao().clearAll()
    }

    suspend fun saveDraft(draft: CaptureDraft) = withContext(Dispatchers.IO) {
        db.captureDraftDao().upsert(
            CaptureDraftEntity(
                id = draft.id,
                projectId = draft.projectId,
                levelId = draft.levelId,
                updatedAt = System.currentTimeMillis(),
                payloadJson = draftAdapter.toJson(draft)
            )
        )
    }

    suspend fun clearDraft(id: String) = withContext(Dispatchers.IO) {
        db.captureDraftDao().deleteById(id)
    }

    suspend fun encodeProjectJson(projectId: String): String? = withContext(Dispatchers.IO) {
        val levels = getLevels(projectId)
        if (levels.isEmpty()) return@withContext null
        levels.joinToString("\n") { levelAdapter.toJson(it) }
    }

    /**
     * Copy a user-selected photo URI (from zero-permission PickVisualMedia) into app-private storage.
     */
    suspend fun copyPhotoToPrivateStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
            val dest = File(photosDir, "${newId("photo")}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            dest.absolutePath
        }.getOrNull()
    }

    /**
     * Export a project as a single offline .zip backup containing project JSON, level JSONs, and photos.
     */
    suspend fun exportProjectZip(projectId: String): File? = withContext(Dispatchers.IO) {
        val proj = db.projectDao().getById(projectId) ?: return@withContext null
        val levels = getLevels(projectId)
        val saves = db.quickSaveDao().getForProject(projectId)
        val outDir = File(context.cacheDir, "backups").apply { mkdirs() }
        val safeName = proj.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val zipFile = File(outDir, "roomtape_${safeName}.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("project.json"))
            zos.write(projectAdapter.toJson(proj).toByteArray())
            zos.closeEntry()

            levels.forEach { lvl ->
                zos.putNextEntry(ZipEntry("levels/${lvl.id}.json"))
                zos.write(levelAdapter.toJson(lvl).toByteArray())
                zos.closeEntry()
            }

            saves.forEach { qs ->
                zos.putNextEntry(ZipEntry("quick_saves/${qs.id}.json"))
                zos.write(qs.payloadJson.toByteArray())
                zos.closeEntry()
            }

            // Include referenced private photos
            val photoPaths = buildSet {
                levels.flatMap { it.annotations }.mapNotNull { it.photoPath }.forEach(::add)
                saves.mapNotNull { runCatching { quickSaveAdapter.fromJson(it.payloadJson)?.photoPath }.getOrNull() }.forEach(::add)
            }
            photoPaths.forEach { path ->
                val f = File(path)
                if (f.exists()) {
                    zos.putNextEntry(ZipEntry("photos/${f.name}"))
                    FileInputStream(f).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        DiagnosticsLogger.log("DATA", "Backup zip written: ${zipFile.name}")
        zipFile
    }

    /**
     * Import a previously backed-up .zip project safely with fresh IDs to avoid collisions.
     */
    suspend fun importProjectZip(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            var projectJson: String? = null
            val levelJsons = mutableListOf<String>()
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }

            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        when {
                            entry.name == "project.json" -> projectJson = zis.bufferedReader().readText()
                            entry.name.startsWith("levels/") && entry.name.endsWith(".json") ->
                                levelJsons.add(zis.bufferedReader().readText())
                            entry.name.startsWith("photos/") && !entry.isDirectory -> {
                                val fileName = File(entry.name).name
                                val out = File(photosDir, fileName)
                                FileOutputStream(out).use { zis.copyTo(it) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            val parsedProj = projectJson?.let { projectAdapter.fromJson(it) } ?: return@withContext false
            val newProjId = newId("proj")
            db.projectDao().upsert(
                parsedProj.copy(
                    id = newProjId,
                    name = "${parsedProj.name} (Imported)",
                    updatedAt = System.currentTimeMillis()
                )
            )
            levelJsons.forEach { lj ->
                val lvl = levelAdapter.fromJson(lj) ?: return@forEach
                saveLevel(lvl.copy(id = newId("lvl"), projectId = newProjId))
            }
            true
        }.getOrElse {
            DiagnosticsLogger.log("DATA", "Zip import failed: ${it.message}")
            false
        }
    }

    private fun decodeLevel(entity: LevelEntity): LevelData? =
        runCatching {
            val raw = levelAdapter.fromJson(entity.levelJson) ?: return@runCatching null
            // Schema migration hook (version 1 is current)
            raw.copy(schemaVersion = CURRENT_SCHEMA_VERSION)
        }.onFailure {
            DiagnosticsLogger.log("DATA", "Failed decoding level ${entity.id}: ${it.message}")
        }.getOrNull()
}
