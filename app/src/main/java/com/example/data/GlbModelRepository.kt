package com.example.data

import android.content.Context
import com.example.physics.GlbModelParser
import com.example.physics.ImportedGlbSummary
import com.example.physics.ParsedGlbModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL

/**
 * Stores user-imported .glb and .zip (GLB + PNG textures) packages locally inside app storage
 * using streaming disk I/O and memory-mapped parsing so 100-150 MB+ full-map GLBs work reliably
 * without OOM or broad storage permissions.
 */
class GlbModelRepository(context: Context) {

    private val modelsDir: File = File(context.applicationContext.filesDir, "imported_glb").apply {
        if (!exists()) mkdirs()
    }

    private val extractedRootDir: File = File(modelsDir, "extracted").apply {
        if (!exists()) mkdirs()
    }

    private val indexFile: File
        get() = File(modelsDir, "models_index.json")

    private val parsedCache = HashMap<String, WeakReference<ParsedGlbModel>>()

    @Synchronized
    fun listImportedModels(): List<ImportedGlbSummary> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val out = ArrayList<ImportedGlbSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val modelId = o.optString("modelId").takeIf { it.isNotBlank() } ?: continue
                val pkgFile = File(modelsDir, "$modelId.pkg")
                if (!pkgFile.exists()) continue
                out.add(
                    ImportedGlbSummary(
                        modelId = modelId,
                        name = o.optString("name", "Imported 3D"),
                        baseWidth = o.optDouble("baseWidth", 8.0).toFloat(),
                        baseLength = o.optDouble("baseLength", 8.0).toFloat(),
                        baseHeight = o.optDouble("baseHeight", 8.0).toFloat(),
                        triangleCount = o.optInt("triangleCount", 0),
                        textureCount = o.optInt("textureCount", 0),
                        addedAtMs = o.optLong("addedAtMs", 0L),
                        suggestedOffsetY = o.optDouble("suggestedOffsetY", 0.0).toFloat()
                    )
                )
            }
            out.sortedByDescending { it.addedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun importPackageBytes(rawBytes: ByteArray, fileNameHint: String): Result<ImportedGlbSummary> {
        return rawBytes.inputStream().use { input ->
            importPackageStream(input, fileNameHint, null)
        }
    }

    fun importPackageStream(
        input: InputStream,
        fileNameHint: String,
        onProgress: ((String) -> Unit)? = null
    ): Result<ImportedGlbSummary> {
        val now = System.currentTimeMillis()
        val slug = fileNameHint
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "model" }
            .take(24)
        val modelId = "glb_${now}_$slug"
        val pkgFile = File(modelsDir, "$modelId.pkg")
        val extractDir = File(extractedRootDir, modelId)

        return try {
            val buf = ByteArray(65536)
            var totalRead = 0L
            var nextReportMb = 5L
            FileOutputStream(pkgFile).use { fos ->
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    fos.write(buf, 0, r)
                    totalRead += r
                    val mb = totalRead / (1024L * 1024L)
                    if (mb >= nextReportMb) {
                        onProgress?.invoke("Copying file: $mb MB...")
                        nextReportMb = mb + 5L
                    }
                }
            }
            val mbStr = "%.1f MB".format(totalRead / (1024.0 * 1024.0))
            onProgress?.invoke("Parsing $mbStr 3D map...")
            finalizeFileImport(modelId, pkgFile, extractDir, fileNameHint, now)
        } catch (e: Exception) {
            if (pkgFile.exists()) pkgFile.delete()
            if (extractDir.exists()) extractDir.deleteRecursively()
            Result.failure(e)
        }
    }

    fun importPackageFromUrl(
        rawUrl: String,
        onProgress: ((String) -> Unit)? = null
    ): Result<ImportedGlbSummary> {
        val normalizedUrl = normalizeDirectUrl(rawUrl.trim())
        if (!normalizedUrl.startsWith("http://", ignoreCase = true) &&
            !normalizedUrl.startsWith("https://", ignoreCase = true)
        ) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// direct .glb or .zip URL."))
        }

        val now = System.currentTimeMillis()
        val urlPathName = normalizedUrl.substringBefore('?').substringAfterLast('/').ifBlank { "remote_map.glb" }
        val slug = urlPathName.substringBeforeLast('.')
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "map" }
            .take(24)
        val modelId = "glb_${now}_$slug"
        val pkgFile = File(modelsDir, "$modelId.pkg")
        val extractDir = File(extractedRootDir, modelId)

        var conn: HttpURLConnection? = null
        return try {
            onProgress?.invoke("Connecting to URL...")
            conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "ApexDrive3D/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return Result.failure(IllegalArgumentException("Server returned HTTP $code."))
            }
            val contentType = (conn.contentType ?: "").lowercase()
            if ("text/html" in contentType) {
                return Result.failure(
                    IllegalArgumentException("URL returned a webpage instead of a direct .glb or .zip binary file.")
                )
            }

            val disposition = conn.getHeaderField("Content-Disposition") ?: ""
            val cdName = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.getOrNull(1)?.trim()
            val fileNameHint = cdName?.takeIf { it.isNotBlank() } ?: urlPathName
            val contentLength = conn.contentLengthLong

            val buf = ByteArray(65536)
            var downloaded = 0L
            var nextReportMb = 2L
            BufferedInputStream(conn.inputStream, 65536).use { input ->
                FileOutputStream(pkgFile).use { fos ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        fos.write(buf, 0, r)
                        downloaded += r
                        val mb = downloaded / (1024L * 1024L)
                        if (mb >= nextReportMb) {
                            val totalMsg = if (contentLength > 0L) {
                                " / ${contentLength / (1024L * 1024L)} MB"
                            } else " MB"
                            onProgress?.invoke("Downloading $mb$totalMsg...")
                            nextReportMb = mb + 3L
                        }
                    }
                }
            }

            val mbStr = "%.1f MB".format(downloaded / (1024.0 * 1024.0))
            onProgress?.invoke("Parsing $mbStr 3D map...")
            finalizeFileImport(modelId, pkgFile, extractDir, fileNameHint, now)
        } catch (e: Exception) {
            if (pkgFile.exists()) pkgFile.delete()
            if (extractDir.exists()) extractDir.deleteRecursively()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    @Synchronized
    private fun finalizeFileImport(
        modelId: String,
        pkgFile: File,
        extractDir: File,
        fileNameHint: String,
        addedAtMs: Long
    ): Result<ImportedGlbSummary> {
        val parsed = GlbModelParser.parsePackageFile(pkgFile, extractDir, fileNameHint)
        if (parsed.isFailure) {
            if (pkgFile.exists()) pkgFile.delete()
            if (extractDir.exists()) extractDir.deleteRecursively()
            return Result.failure(parsed.exceptionOrNull() ?: IllegalArgumentException("Invalid GLB package"))
        }

        val model = parsed.getOrThrow()
        parsedCache[modelId] = WeakReference(model)

        val summary = ImportedGlbSummary(
            modelId = modelId,
            name = model.name.take(36),
            baseWidth = model.baseWidth,
            baseLength = model.baseLength,
            baseHeight = model.baseHeight,
            triangleCount = model.totalTriangles,
            textureCount = model.textures.size,
            addedAtMs = addedAtMs,
            suggestedOffsetY = model.suggestedOffsetY
        )
        val current = listImportedModels().filterNot { it.modelId == modelId }
        writeIndex(listOf(summary) + current)
        return Result.success(summary)
    }

    @Synchronized
    fun loadParsedModel(modelId: String): ParsedGlbModel? {
        parsedCache[modelId]?.get()?.let { return it }
        val safeId = File(modelId).name
        val pkgFile = File(modelsDir, "$safeId.pkg")
        if (!pkgFile.exists()) return null
        val extractDir = File(extractedRootDir, safeId)
        val summary = listImportedModels().firstOrNull { it.modelId == safeId }
        val hint = "${summary?.name ?: safeId}.pkg"
        val parsed = GlbModelParser.parsePackageFile(pkgFile, extractDir, hint).getOrNull() ?: return null
        parsedCache[safeId] = WeakReference(parsed)
        return parsed
    }

    @Synchronized
    fun deleteImportedModel(modelId: String) {
        val safeId = File(modelId).name
        parsedCache.remove(safeId)
        val pkgFile = File(modelsDir, "$safeId.pkg")
        if (pkgFile.exists()) pkgFile.delete()
        val extractDir = File(extractedRootDir, safeId)
        if (extractDir.exists()) extractDir.deleteRecursively()
        val remaining = listImportedModels().filterNot { it.modelId == safeId }
        writeIndex(remaining)
    }

    private fun normalizeDirectUrl(url: String): String {
        val driveMatch = Regex("https?://drive\\.google\\.com/file/d/([^/?#]+)", RegexOption.IGNORE_CASE).find(url)
        if (driveMatch != null) {
            val fileId = driveMatch.groupValues[1]
            return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
        }
        return url
    }

    private fun writeIndex(items: List<ImportedGlbSummary>) {
        val arr = JSONArray()
        for (item in items) {
            val o = JSONObject()
            o.put("modelId", item.modelId)
            o.put("name", item.name)
            o.put("baseWidth", item.baseWidth.toDouble())
            o.put("baseLength", item.baseLength.toDouble())
            o.put("baseHeight", item.baseHeight.toDouble())
            o.put("triangleCount", item.triangleCount)
            o.put("textureCount", item.textureCount)
            o.put("addedAtMs", item.addedAtMs)
            o.put("suggestedOffsetY", item.suggestedOffsetY.toDouble())
            arr.put(o)
        }
        indexFile.writeText(arr.toString(2), Charsets.UTF_8)
    }
}
