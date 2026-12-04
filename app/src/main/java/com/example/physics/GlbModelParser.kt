package com.example.physics

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Base64
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ParsedGlbTexture(
    val id: String,
    val bytes: ByteArray = ByteArray(0),
    val file: File? = null
)

data class ParsedGlbBatch(
    val name: String,
    /** Interleaved floats per vertex: pos(3), normal(3), uv(2) = 8 floats */
    val vertices: FloatArray,
    /** Optional 16-bit triangle indices; if null, draw with glDrawArrays */
    val indices: ShortArray?,
    val baseR: Float = 1f,
    val baseG: Float = 1f,
    val baseB: Float = 1f,
    val baseA: Float = 1f,
    val emissiveR: Float = 0f,
    val emissiveG: Float = 0f,
    val emissiveB: Float = 0f,
    val shininess: Float = 28f,
    val specStrength: Float = 0.28f,
    val textureIndex: Int = -1,
    val isTransparent: Boolean = false,
    val isDoubleSided: Boolean = false
) {
    val triangleCount: Int
        get() = indices?.let { it.size / 3 } ?: (vertices.size / 24)

    val vertexCount: Int
        get() = vertices.size / 8
}

data class ParsedGlbModel(
    val name: String,
    val baseWidth: Float,
    val baseLength: Float,
    val baseHeight: Float,
    val autoScaleApplied: Float,
    val totalVertices: Int,
    val totalTriangles: Int,
    val textures: List<ParsedGlbTexture>,
    val batches: List<ParsedGlbBatch>,
    val suggestedOffsetY: Float = 0f
)

/**
 * Pure-Kotlin glTF 2.0 (.glb / .gltf) & .zip (GLB + external PNG/JPG/WebP textures) parser.
 * Supports streaming disk extraction and FileChannel memory-mapping so 100-150 MB+ full-map GLBs
 * parse without blowing the JVM heap, preserving 1:1 real-world meter scale for full maps.
 */
object GlbModelParser {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val GLB_CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val GLB_CHUNK_BIN = 0x004E4942 // "BIN\0"
    private const val MAX_BATCH_VERTS = 65000
    private const val CHUNK_UNIQUE_VERTS = 60000
    private const val MAX_ZIP_ENTRY_BYTES = 256L * 1024L * 1024L
    private const val MAX_ZIP_TOTAL_BYTES = 384L * 1024L * 1024L

    fun parsePackage(rawBytes: ByteArray, fileNameHint: String = "model.glb"): Result<ParsedGlbModel> {
        return try {
            require(rawBytes.size >= 12) { "Selected file is too small or empty." }
            val cleanHint = fileNameHint.trim().ifEmpty { "model.glb" }
            val modelDisplayBase = cleanHint
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBeforeLast('.')
                .trim()
                .ifEmpty { "Imported 3D" }

            if (isZipArchive(rawBytes, cleanHint)) {
                parseZipPackageBytes(rawBytes, modelDisplayBase)
            } else if (isGlbBinary(rawBytes)) {
                parseGlbBytes(rawBytes, modelDisplayBase, emptyMap(), emptyMap())
            } else {
                val asText = rawBytes.toString(Charsets.UTF_8).trimStart()
                if (asText.startsWith("{")) {
                    parseGltfJson(
                        jsonStr = asText,
                        glbBinBuffer = null,
                        displayName = modelDisplayBase,
                        externalImageBytes = emptyMap(),
                        externalBinBytes = emptyMap()
                    )
                } else {
                    Result.failure(IllegalArgumentException("Unsupported file format. Select a .glb or .zip (GLB + textures) file."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Memory-safe parser for large 100-150 MB+ .glb and .zip files stored on disk.
     * Uses FileChannel.map() for GLB binary buffers and streams ZIP entries directly to [extractDir]
     * so large city/terrain maps never require giant ByteArray copies on the JVM heap.
     */
    fun parsePackageFile(
        sourceFile: File,
        extractDir: File? = null,
        fileNameHint: String = sourceFile.name
    ): Result<ParsedGlbModel> {
        return try {
            require(sourceFile.exists() && sourceFile.length() >= 12L) {
                "Selected file is missing, empty, or too small."
            }
            val cleanHint = fileNameHint.trim().ifEmpty { sourceFile.name.ifEmpty { "model.glb" } }
            val modelDisplayBase = cleanHint
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBeforeLast('.')
                .trim()
                .ifEmpty { "Imported 3D" }

            val header = ByteArray(12)
            FileInputStream(sourceFile).use { fis ->
                var readTotal = 0
                while (readTotal < 12) {
                    val r = fis.read(header, readTotal, 12 - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                require(readTotal >= 12) { "Could not read file header." }
            }

            when {
                isZipArchive(header, cleanHint) -> {
                    val targetDir = extractDir ?: File(sourceFile.parentFile, "tmp_extract_${System.nanoTime()}")
                    parseZipPackageFile(sourceFile, targetDir, modelDisplayBase)
                }
                isGlbBinary(header) -> {
                    parseGlbFile(sourceFile, modelDisplayBase, extractDir, emptyMap(), emptyMap())
                }
                else -> {
                    val prefix = header.toString(Charsets.UTF_8).trimStart()
                    if (prefix.startsWith("{") && sourceFile.length() <= 64L * 1024L * 1024L) {
                        val text = sourceFile.readText(Charsets.UTF_8)
                        parseGltfJson(
                            jsonStr = text,
                            glbBinBuffer = null,
                            displayName = modelDisplayBase,
                            extractDir = extractDir
                        )
                    } else {
                        Result.failure(IllegalArgumentException("Unsupported file format. Select a .glb or .zip (GLB + textures) file."))
                    }
                }
            }
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("Model exceeded device memory during geometry upload. Reduce vertex/texture count or split zones."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isZipArchive(bytes: ByteArray, hint: String): Boolean {
        if (bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())
        ) {
            return true
        }
        return hint.lowercase().endsWith(".zip")
    }

    private fun isGlbBinary(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val magic = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return magic == GLB_MAGIC
    }

    private fun parseZipPackageFile(
        zipFile: File,
        extractDir: File,
        fallbackName: String
    ): Result<ParsedGlbModel> {
        if (!extractDir.exists()) extractDir.mkdirs()
        val canonicalRoot = extractDir.canonicalFile

        var primaryGlbName: String? = null
        var primaryGlbFile: File? = null
        var primaryGltfName: String? = null
        var primaryGltfFile: File? = null

        val imageFileMap = LinkedHashMap<String, File>()
        val binFileMap = LinkedHashMap<String, File>()

        var totalExtracted = 0L
        val buf = ByteArray(65536)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 65536)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val rawName = entry.name ?: ""
                val normPath = normalizeAssetKey(rawName)
                val baseName = normPath.substringAfterLast('/')
                if (entry.isDirectory ||
                    normPath.isEmpty() ||
                    normPath.startsWith("__macosx/") ||
                    baseName.startsWith("._")
                ) {
                    zis.closeEntry()
                    continue
                }

                val safeDest = File(canonicalRoot, normPath).canonicalFile
                require(safeDest.path.startsWith(canonicalRoot.path + File.separator)) {
                    "Unsafe ZIP path detected: $rawName"
                }
                safeDest.parentFile?.let { if (!it.exists()) it.mkdirs() }

                var entryLen = 0L
                FileOutputStream(safeDest).use { fos ->
                    while (true) {
                        val r = zis.read(buf)
                        if (r <= 0) break
                        entryLen += r
                        totalExtracted += r
                        require(entryLen <= MAX_ZIP_ENTRY_BYTES) {
                            "Single file inside ZIP exceeds 256 MB limit."
                        }
                        require(totalExtracted <= MAX_ZIP_TOTAL_BYTES) {
                            "ZIP archive exceeds 384 MB uncompressed limit."
                        }
                        fos.write(buf, 0, r)
                    }
                }

                val lower = normPath.lowercase()
                val looksLikeGlb = if (lower.endsWith(".glb")) {
                    true
                } else if (entryLen >= 12L && !lower.endsWith(".png") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg")) {
                    val hdr = ByteArray(12)
                    FileInputStream(safeDest).use { it.read(hdr) }
                    isGlbBinary(hdr)
                } else false

                when {
                    looksLikeGlb -> {
                        if (primaryGlbFile == null || entryLen > primaryGlbFile!!.length()) {
                            primaryGlbFile = safeDest
                            primaryGlbName = rawName
                        }
                    }
                    lower.endsWith(".gltf") -> {
                        if (primaryGltfFile == null || entryLen > primaryGltfFile!!.length()) {
                            primaryGltfFile = safeDest
                            primaryGltfName = rawName
                        }
                    }
                    lower.endsWith(".bin") -> {
                        binFileMap[normPath] = safeDest
                        binFileMap.putIfAbsent(baseName, safeDest)
                    }
                    lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                        lower.endsWith(".webp") || lower.endsWith(".bmp") -> {
                        imageFileMap[normPath] = safeDest
                        imageFileMap.putIfAbsent(baseName, safeDest)
                    }
                }
                zis.closeEntry()
            }
        }

        return when {
            primaryGlbFile != null -> {
                val name = primaryGlbName
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() } ?: fallbackName
                parseGlbFile(primaryGlbFile!!, name, extractDir, imageFileMap, binFileMap)
            }
            primaryGltfFile != null -> {
                val name = primaryGltfName
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() } ?: fallbackName
                parseGltfJson(
                    jsonStr = primaryGltfFile!!.readText(Charsets.UTF_8),
                    glbBinBuffer = null,
                    displayName = name,
                    extractDir = extractDir,
                    externalImageFiles = imageFileMap,
                    externalBinFiles = binFileMap
                )
            }
            else -> Result.failure(IllegalArgumentException("No .glb or .gltf model found inside the ZIP archive."))
        }
    }

    private fun parseZipPackageBytes(zipBytes: ByteArray, fallbackName: String): Result<ParsedGlbModel> {
        var primaryGlbName: String? = null
        var primaryGlbBytes: ByteArray? = null
        var primaryGltfName: String? = null
        var primaryGltfBytes: ByteArray? = null

        val imageMap = LinkedHashMap<String, ByteArray>()
        val binMap = LinkedHashMap<String, ByteArray>()

        var totalExtracted = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val rawName = entry.name ?: ""
                val normPath = normalizeAssetKey(rawName)
                val baseName = normPath.substringAfterLast('/')
                if (entry.isDirectory ||
                    normPath.isEmpty() ||
                    normPath.startsWith("__macosx/") ||
                    baseName.startsWith("._")
                ) {
                    zis.closeEntry()
                    continue
                }

                val entryBytes = readZipEntryLimited(zis)
                totalExtracted += entryBytes.size
                require(totalExtracted <= MAX_ZIP_TOTAL_BYTES) { "ZIP archive exceeds 384 MB uncompressed limit." }

                val lower = normPath.lowercase()
                when {
                    lower.endsWith(".glb") || isGlbBinary(entryBytes) -> {
                        if (primaryGlbBytes == null || entryBytes.size > primaryGlbBytes!!.size) {
                            primaryGlbBytes = entryBytes
                            primaryGlbName = rawName
                        }
                    }
                    lower.endsWith(".gltf") -> {
                        if (primaryGltfBytes == null || entryBytes.size > primaryGltfBytes!!.size) {
                            primaryGltfBytes = entryBytes
                            primaryGltfName = rawName
                        }
                    }
                    lower.endsWith(".bin") -> {
                        binMap[normPath] = entryBytes
                        binMap.putIfAbsent(baseName, entryBytes)
                    }
                    lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                        lower.endsWith(".webp") || lower.endsWith(".bmp") -> {
                        imageMap[normPath] = entryBytes
                        imageMap.putIfAbsent(baseName, entryBytes)
                    }
                }
                zis.closeEntry()
            }
        }

        return when {
            primaryGlbBytes != null -> {
                val name = primaryGlbName
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() } ?: fallbackName
                parseGlbBytes(primaryGlbBytes!!, name, imageMap, binMap)
            }
            primaryGltfBytes != null -> {
                val name = primaryGltfName
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() } ?: fallbackName
                parseGltfJson(
                    jsonStr = primaryGltfBytes!!.toString(Charsets.UTF_8),
                    glbBinBuffer = null,
                    displayName = name,
                    externalImageBytes = imageMap,
                    externalBinBytes = binMap
                )
            }
            else -> Result.failure(IllegalArgumentException("No .glb or .gltf model found inside the ZIP archive."))
        }
    }

    private fun readZipEntryLimited(zis: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        var count = 0L
        while (true) {
            val r = zis.read(buf)
            if (r <= 0) break
            count += r
            require(count <= MAX_ZIP_ENTRY_BYTES) { "Single file inside ZIP exceeds 256 MB limit." }
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    private fun parseGlbFile(
        glbFile: File,
        displayName: String,
        extractDir: File?,
        externalImageFiles: Map<String, File>,
        externalBinFiles: Map<String, File>
    ): Result<ParsedGlbModel> {
        val fileLen = glbFile.length()
        if (fileLen < 12L) {
            return Result.failure(IllegalArgumentException("Corrupt GLB header."))
        }
        RandomAccessFile(glbFile, "r").use { raf ->
            val hdrBytes = ByteArray(12)
            raf.readFully(hdrBytes)
            val hdr = ByteBuffer.wrap(hdrBytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = hdr.int
            val version = hdr.int
            val totalLen = hdr.int.toLong() and 0xFFFFFFFFL
            if (magic != GLB_MAGIC) {
                return Result.failure(IllegalArgumentException("Invalid GLB magic header."))
            }
            if (version != 2) {
                return Result.failure(IllegalArgumentException("Unsupported glTF version $version (only glTF 2.0 is supported)."))
            }

            val effectiveEnd = min(fileLen, totalLen)
            var offset = 12L
            var jsonChunk: String? = null
            var binOffset = -1L
            var binLen = 0L
            val chunkHdr = ByteArray(8)
            val chunkHdrBuf = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)

            while (offset + 8L <= effectiveEnd) {
                raf.seek(offset)
                raf.readFully(chunkHdr)
                chunkHdrBuf.position(0)
                val chunkLen = chunkHdrBuf.int.toLong() and 0xFFFFFFFFL
                val chunkType = chunkHdrBuf.int
                offset += 8L
                if (chunkLen < 0L || offset + chunkLen > fileLen) break
                when (chunkType) {
                    GLB_CHUNK_JSON -> if (jsonChunk == null) {
                        require(chunkLen <= 64L * 1024L * 1024L) { "GLB JSON metadata chunk is too large." }
                        val jsonBytes = ByteArray(chunkLen.toInt())
                        raf.readFully(jsonBytes)
                        jsonChunk = String(jsonBytes, Charsets.UTF_8)
                    }
                    GLB_CHUNK_BIN -> if (binOffset < 0L) {
                        binOffset = offset
                        binLen = chunkLen
                    }
                }
                offset += chunkLen
            }

            val jsonStr = jsonChunk ?: return Result.failure(IllegalArgumentException("GLB is missing JSON chunk."))
            raf.channel.use { fc ->
                val binBuffer: ByteBuffer? = if (binOffset >= 0L && binLen > 0L) {
                    fc.map(FileChannel.MapMode.READ_ONLY, binOffset, binLen).order(ByteOrder.LITTLE_ENDIAN)
                } else {
                    null
                }
                return parseGltfJson(
                    jsonStr = jsonStr,
                    glbBinBuffer = binBuffer,
                    displayName = displayName,
                    extractDir = extractDir,
                    externalImageFiles = externalImageFiles,
                    externalBinFiles = externalBinFiles
                )
            }
        }
    }

    private fun parseGlbBytes(
        glbBytes: ByteArray,
        displayName: String,
        externalImages: Map<String, ByteArray>,
        externalBins: Map<String, ByteArray>
    ): Result<ParsedGlbModel> {
        if (glbBytes.size < 12) {
            return Result.failure(IllegalArgumentException("Corrupt GLB header."))
        }
        val hdr = ByteBuffer.wrap(glbBytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
        val magic = hdr.int
        val version = hdr.int
        val totalLen = hdr.int
        if (magic != GLB_MAGIC) {
            return Result.failure(IllegalArgumentException("Invalid GLB magic header."))
        }
        if (version != 2) {
            return Result.failure(IllegalArgumentException("Unsupported glTF version $version (only glTF 2.0 is supported)."))
        }

        val effectiveEnd = min(glbBytes.size, totalLen)
        var offset = 12
        var jsonChunk: String? = null
        var binOffset = -1
        var binLen = 0

        while (offset + 8 <= effectiveEnd) {
            val chHdr = ByteBuffer.wrap(glbBytes, offset, 8).order(ByteOrder.LITTLE_ENDIAN)
            val chunkLen = chHdr.int
            val chunkType = chHdr.int
            offset += 8
            if (chunkLen < 0 || offset + chunkLen > glbBytes.size) break
            when (chunkType) {
                GLB_CHUNK_JSON -> if (jsonChunk == null) {
                    jsonChunk = String(glbBytes, offset, chunkLen, Charsets.UTF_8)
                }
                GLB_CHUNK_BIN -> if (binOffset < 0) {
                    binOffset = offset
                    binLen = chunkLen
                }
            }
            offset += chunkLen
        }

        val jsonStr = jsonChunk ?: return Result.failure(IllegalArgumentException("GLB is missing JSON chunk."))
        val binBuffer: ByteBuffer? = if (binOffset >= 0 && binLen > 0) {
            ByteBuffer.wrap(glbBytes, binOffset, binLen).slice().order(ByteOrder.LITTLE_ENDIAN)
        } else null
        return parseGltfJson(
            jsonStr = jsonStr,
            glbBinBuffer = binBuffer,
            displayName = displayName,
            externalImageBytes = externalImages,
            externalBinBytes = externalBins
        )
    }

    private fun parseGltfJson(
        jsonStr: String,
        glbBinBuffer: ByteBuffer?,
        displayName: String,
        extractDir: File? = null,
        externalImageBytes: Map<String, ByteArray> = emptyMap(),
        externalBinBytes: Map<String, ByteArray> = emptyMap(),
        externalImageFiles: Map<String, File> = emptyMap(),
        externalBinFiles: Map<String, File> = emptyMap()
    ): Result<ParsedGlbModel> {
        val root = JsonReader(jsonStr).parseValue() as? Map<*, *>
            ?: return Result.failure(IllegalArgumentException("Invalid glTF JSON root."))

        val requiredExt = (root["extensionsRequired"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        if ("KHR_draco_mesh_compression" in requiredExt) {
            return Result.failure(
                IllegalArgumentException("GLB requires Draco mesh compression; re-export from Blender with Compression OFF.")
            )
        }

        val mappedChannels = ArrayList<RandomAccessFile>()
        try {
            // Resolve buffers as ByteBuffers (memory-mapped where backed by files)
            val buffersJson = root["buffers"] as? List<*> ?: emptyList<Any>()
            val resolvedBuffers = ArrayList<ByteBuffer>(buffersJson.size)
            for (i in buffersJson.indices) {
                val bufObj = buffersJson[i] as? Map<*, *>
                val uri = bufObj?.get("uri") as? String
                val bb: ByteBuffer = when {
                    uri == null && i == 0 && glbBinBuffer != null -> glbBinBuffer
                    uri != null && uri.startsWith("data:", ignoreCase = true) -> {
                        val decoded = decodeDataUri(uri) ?: ByteArray(0)
                        ByteBuffer.wrap(decoded).order(ByteOrder.LITTLE_ENDIAN)
                    }
                    uri != null && externalBinFiles.isNotEmpty() -> {
                        val binFile = resolveAsset(uri, externalBinFiles)
                        if (binFile != null && binFile.exists() && binFile.length() > 0L) {
                            val raf = RandomAccessFile(binFile, "r")
                            mappedChannels.add(raf)
                            raf.channel.map(FileChannel.MapMode.READ_ONLY, 0L, binFile.length())
                                .order(ByteOrder.LITTLE_ENDIAN)
                        } else {
                            ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
                        }
                    }
                    uri != null -> {
                        val binArr = resolveAsset(uri, externalBinBytes) ?: ByteArray(0)
                        ByteBuffer.wrap(binArr).order(ByteOrder.LITTLE_ENDIAN)
                    }
                    i == 0 && glbBinBuffer != null -> glbBinBuffer
                    else -> ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
                }
                resolvedBuffers.add(bb)
            }
            if (resolvedBuffers.isEmpty() && glbBinBuffer != null) {
                resolvedBuffers.add(glbBinBuffer)
            }

            val bufferViews = root["bufferViews"] as? List<*> ?: emptyList<Any>()
            val accessors = root["accessors"] as? List<*> ?: emptyList<Any>()
            val materials = root["materials"] as? List<*> ?: emptyList<Any>()
            val textures = root["textures"] as? List<*> ?: emptyList<Any>()
            val images = root["images"] as? List<*> ?: emptyList<Any>()
            val meshes = root["meshes"] as? List<*> ?: emptyList<Any>()
            val nodes = root["nodes"] as? List<*> ?: emptyList<Any>()

            if (meshes.isEmpty()) {
                return Result.failure(IllegalArgumentException("GLB contains no 3D meshes."))
            }

            // Resolve images: prefer File-backed references so multi-texture full maps stay off heap!
            val parsedTextures = ArrayList<ParsedGlbTexture>()
            val gltfImageToTexIdx = HashMap<Int, Int>()
            if (extractDir != null && !extractDir.exists()) extractDir.mkdirs()

            for (imgIdx in images.indices) {
                val imgObj = images[imgIdx] as? Map<*, *> ?: continue
                val bvIdx = (imgObj["bufferView"] as? Number)?.toInt()
                val uri = imgObj["uri"] as? String
                val imgName = (imgObj["name"] as? String)
                    ?: uri?.substringAfterLast('/')
                    ?: "tex_$imgIdx"

                var texBytes: ByteArray? = null
                var texFile: File? = null

                when {
                    bvIdx != null && bvIdx in bufferViews.indices -> {
                        if (extractDir != null) {
                            val spilled = spillBufferViewToFile(
                                bv = bufferViews[bvIdx] as? Map<*, *>,
                                buffers = resolvedBuffers,
                                outFile = File(extractDir, "_emb_tex_$imgIdx.bin")
                            )
                            if (spilled != null) texFile = spilled
                        } else {
                            texBytes = readBufferViewBytes(bufferViews[bvIdx] as? Map<*, *>, resolvedBuffers)
                        }
                    }
                    uri != null && uri.startsWith("data:", ignoreCase = true) -> {
                        texBytes = decodeDataUri(uri)
                    }
                    uri != null && externalImageFiles.isNotEmpty() -> {
                        texFile = resolveAsset(uri, externalImageFiles)
                    }
                    uri != null -> {
                        texBytes = resolveAsset(uri, externalImageBytes)
                    }
                }

                if ((texFile != null && texFile.exists() && texFile.length() > 0L) ||
                    (texBytes != null && texBytes.isNotEmpty())
                ) {
                    val outIdx = parsedTextures.size
                    parsedTextures.add(
                        ParsedGlbTexture(
                            id = imgName,
                            bytes = texBytes ?: ByteArray(0),
                            file = texFile
                        )
                    )
                    gltfImageToTexIdx[imgIdx] = outIdx
                }
            }

            // Traverse scene hierarchy to gather mesh instances with world transforms
            val rootNodeIndices = resolveSceneRootNodes(root, nodes)
            val collectedPrimitives = ArrayList<TransformedPrimitive>()
            for (nodeIdx in rootNodeIndices) {
                traverseNode(
                    nodeIdx = nodeIdx,
                    parentWorld = identityMat4(),
                    nodes = nodes,
                    meshes = meshes,
                    out = collectedPrimitives
                )
            }

            if (collectedPrimitives.isEmpty()) {
                val ident = identityMat4()
                for (mIdx in meshes.indices) {
                    val meshObj = meshes[mIdx] as? Map<*, *> ?: continue
                    val prims = meshObj["primitives"] as? List<*> ?: continue
                    for (p in prims) {
                        val primObj = p as? Map<*, *> ?: continue
                        collectedPrimitives.add(TransformedPrimitive(primObj, ident))
                    }
                }
            }

            if (collectedPrimitives.isEmpty()) {
                return Result.failure(IllegalArgumentException("GLB contains no renderable mesh primitives."))
            }

            val rawBatches = ArrayList<RawBatchData>()
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY

            for (tp in collectedPrimitives) {
                val mode = (tp.prim["mode"] as? Number)?.toInt() ?: 4
                if (mode != 4) continue // TRIANGLES only

                val attrs = tp.prim["attributes"] as? Map<*, *> ?: continue
                val posAccIdx = (attrs["POSITION"] as? Number)?.toInt() ?: continue
                val posFloats = readAccessorFloats(posAccIdx, accessors, bufferViews, resolvedBuffers) ?: continue
                val vertCount = posFloats.size / 3
                if (vertCount < 3) continue

                val nrmAccIdx = (attrs["NORMAL"] as? Number)?.toInt()
                val nrmFloats = if (nrmAccIdx != null) {
                    readAccessorFloats(nrmAccIdx, accessors, bufferViews, resolvedBuffers)
                } else null

                val uvAccIdx = (attrs["TEXCOORD_0"] as? Number)?.toInt()
                val uvFloats = if (uvAccIdx != null) {
                    readAccessorFloats(uvAccIdx, accessors, bufferViews, resolvedBuffers)
                } else null

                val idxAccIdx = (tp.prim["indices"] as? Number)?.toInt()
                val rawIndices = if (idxAccIdx != null) {
                    readAccessorIndices(idxAccIdx, accessors, bufferViews, resolvedBuffers)
                } else {
                    IntArray(vertCount) { it }
                }
                if (rawIndices == null || rawIndices.size < 3) continue

                val worldMat = tp.worldMatrix
                val normalMat3 = upper3x3InverseTranspose(worldMat)
                val flipWinding = upper3x3Determinant(worldMat) < 0f

                val packedVerts = FloatArray(vertCount * 8)
                for (v in 0 until vertCount) {
                    val base = v * 8
                    val px = posFloats[v * 3]
                    val py = posFloats[v * 3 + 1]
                    val pz = posFloats[v * 3 + 2]
                    val wx = worldMat[0] * px + worldMat[4] * py + worldMat[8] * pz + worldMat[12]
                    val wy = worldMat[1] * px + worldMat[5] * py + worldMat[9] * pz + worldMat[13]
                    val wz = worldMat[2] * px + worldMat[6] * py + worldMat[10] * pz + worldMat[14]
                    packedVerts[base] = wx
                    packedVerts[base + 1] = wy
                    packedVerts[base + 2] = wz

                    if (wx < minX) minX = wx; if (wx > maxX) maxX = wx
                    if (wy < minY) minY = wy; if (wy > maxY) maxY = wy
                    if (wz < minZ) minZ = wz; if (wz > maxZ) maxZ = wz

                    if (nrmFloats != null && v * 3 + 2 < nrmFloats.size) {
                        val nx = nrmFloats[v * 3]
                        val ny = nrmFloats[v * 3 + 1]
                        val nz = nrmFloats[v * 3 + 2]
                        var tnx = normalMat3[0] * nx + normalMat3[3] * ny + normalMat3[6] * nz
                        var tny = normalMat3[1] * nx + normalMat3[4] * ny + normalMat3[7] * nz
                        var tnz = normalMat3[2] * nx + normalMat3[5] * ny + normalMat3[8] * nz
                        val nLen = sqrt(tnx * tnx + tny * tny + tnz * tnz)
                        if (nLen > 1e-6f) {
                            tnx /= nLen; tny /= nLen; tnz /= nLen
                        } else {
                            tnx = 0f; tny = 1f; tnz = 0f
                        }
                        packedVerts[base + 3] = tnx
                        packedVerts[base + 4] = tny
                        packedVerts[base + 5] = tnz
                    }

                    if (uvFloats != null && v * 2 + 1 < uvFloats.size) {
                        packedVerts[base + 6] = uvFloats[v * 2]
                        packedVerts[base + 7] = uvFloats[v * 2 + 1]
                    }
                }

                if (flipWinding) {
                    var i = 0
                    while (i + 2 < rawIndices.size) {
                        val tmp = rawIndices[i + 1]
                        rawIndices[i + 1] = rawIndices[i + 2]
                        rawIndices[i + 2] = tmp
                        i += 3
                    }
                }

                if (nrmFloats == null) {
                    var i = 0
                    while (i + 2 < rawIndices.size) {
                        val i0 = rawIndices[i].coerceIn(0, vertCount - 1)
                        val i1 = rawIndices[i + 1].coerceIn(0, vertCount - 1)
                        val i2 = rawIndices[i + 2].coerceIn(0, vertCount - 1)
                        val b0 = i0 * 8; val b1 = i1 * 8; val b2 = i2 * 8
                        val ax = packedVerts[b1] - packedVerts[b0]
                        val ay = packedVerts[b1 + 1] - packedVerts[b0 + 1]
                        val az = packedVerts[b1 + 2] - packedVerts[b0 + 2]
                        val bx = packedVerts[b2] - packedVerts[b0]
                        val by = packedVerts[b2 + 1] - packedVerts[b0 + 1]
                        val bz = packedVerts[b2 + 2] - packedVerts[b0 + 2]
                        val fnx = ay * bz - az * by
                        val fny = az * bx - ax * bz
                        val fnz = ax * by - ay * bx
                        for (bi in intArrayOf(b0, b1, b2)) {
                            packedVerts[bi + 3] += fnx
                            packedVerts[bi + 4] += fny
                            packedVerts[bi + 5] += fnz
                        }
                        i += 3
                    }
                    for (v in 0 until vertCount) {
                        val bi = v * 8
                        val nx = packedVerts[bi + 3]; val ny = packedVerts[bi + 4]; val nz = packedVerts[bi + 5]
                        val len = sqrt(nx * nx + ny * ny + nz * nz)
                        if (len > 1e-6f) {
                            packedVerts[bi + 3] = nx / len
                            packedVerts[bi + 4] = ny / len
                            packedVerts[bi + 5] = nz / len
                        } else {
                            packedVerts[bi + 4] = 1f
                        }
                    }
                }

                val matIdx = (tp.prim["material"] as? Number)?.toInt()
                val mat = if (matIdx != null && matIdx in materials.indices) materials[matIdx] as? Map<*, *> else null
                val matName = (mat?.get("name") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "Material"
                val pbr = mat?.get("pbrMetallicRoughness") as? Map<*, *>
                val baseFactor = pbr?.get("baseColorFactor") as? List<*>
                val br = ((baseFactor?.getOrNull(0) as? Number)?.toFloat() ?: 1f).coerceIn(0f, 1f)
                val bg = ((baseFactor?.getOrNull(1) as? Number)?.toFloat() ?: 1f).coerceIn(0f, 1f)
                val bb = ((baseFactor?.getOrNull(2) as? Number)?.toFloat() ?: 1f).coerceIn(0f, 1f)
                val ba = ((baseFactor?.getOrNull(3) as? Number)?.toFloat() ?: 1f).coerceIn(0f, 1f)

                val emissive = mat?.get("emissiveFactor") as? List<*>
                val er = ((emissive?.getOrNull(0) as? Number)?.toFloat() ?: 0f).coerceIn(0f, 2f)
                val eg = ((emissive?.getOrNull(1) as? Number)?.toFloat() ?: 0f).coerceIn(0f, 2f)
                val eb = ((emissive?.getOrNull(2) as? Number)?.toFloat() ?: 0f).coerceIn(0f, 2f)

                val roughness = ((pbr?.get("roughnessFactor") as? Number)?.toFloat() ?: 0.55f).coerceIn(0.05f, 1f)
                val metallic = ((pbr?.get("metallicFactor") as? Number)?.toFloat() ?: 0.1f).coerceIn(0f, 1f)
                val shininess = (92f * (1f - roughness * 0.85f)).coerceIn(8f, 96f)
                val specStrength = ((1f - roughness * 0.72f) * (0.28f + metallic * 0.45f)).coerceIn(0.08f, 0.9f)

                val baseTexInfo = pbr?.get("baseColorTexture") as? Map<*, *>
                val gltfTexIdx = (baseTexInfo?.get("index") as? Number)?.toInt()
                val texSourceImgIdx = if (gltfTexIdx != null && gltfTexIdx in textures.indices) {
                    ((textures[gltfTexIdx] as? Map<*, *>)?.get("source") as? Number)?.toInt()
                } else null
                val resolvedTexIdx = if (texSourceImgIdx != null) {
                    gltfImageToTexIdx[texSourceImgIdx] ?: -1
                } else -1

                val alphaMode = (mat?.get("alphaMode") as? String) ?: "OPAQUE"
                val isTransparent = alphaMode == "BLEND" || ba < 0.97f
                val doubleSided = (mat?.get("doubleSided") as? Boolean) ?: false

                rawBatches.add(
                    RawBatchData(
                        name = matName,
                        verts = packedVerts,
                        indices = rawIndices,
                        baseR = br, baseG = bg, baseB = bb, baseA = ba,
                        emissiveR = er, emissiveG = eg, emissiveB = eb,
                        shininess = shininess, specStrength = specStrength,
                        textureIndex = resolvedTexIdx,
                        isTransparent = isTransparent,
                        isDoubleSided = doubleSided
                    )
                )
            }

            if (rawBatches.isEmpty() || !minX.isFinite() || !minY.isFinite() || !minZ.isFinite()) {
                return Result.failure(IllegalArgumentException("GLB contains no valid triangle geometry."))
            }

            // Center horizontally around (0, 0) and ground base cleanly at minY = 0
            val centerX = (minX + maxX) * 0.5f
            val centerZ = (minZ + maxZ) * 0.5f
            val rawW = (maxX - minX).coerceAtLeast(0.01f)
            val rawH = (maxY - minY).coerceAtLeast(0.01f)
            val rawL = (maxZ - minZ).coerceAtLeast(0.01f)
            val maxRawDim = max(rawW, max(rawH, rawL))

            // Preserve 1:1 real-world meters up to 6 km for props, buildings, AND full-map GLBs.
            // Only normalize giant cm/mm exports (>6000 units) or tiny unit models (<1.2 units).
            val autoScale = when {
                maxRawDim > 6000f -> 1200f / maxRawDim
                maxRawDim < 1.2f -> 8f / maxRawDim
                else -> 1.0f
            }

            val finalWidth = (rawW * autoScale).coerceIn(0.5f, 25000f)
            val finalHeight = (rawH * autoScale).coerceIn(0.5f, 25000f)
            val finalLength = (rawL * autoScale).coerceIn(0.5f, 25000f)

            val finalBatches = ArrayList<ParsedGlbBatch>(rawBatches.size)
            var totalVerts = 0
            var totalTris = 0

            for (rb in rawBatches) {
                val vCount = rb.verts.size / 8
                for (v in 0 until vCount) {
                    val base = v * 8
                    rb.verts[base] = (rb.verts[base] - centerX) * autoScale
                    rb.verts[base + 1] = (rb.verts[base + 1] - minY) * autoScale
                    rb.verts[base + 2] = (rb.verts[base + 2] - centerZ) * autoScale
                }

                if (vCount <= MAX_BATCH_VERTS && rb.indices.size >= 3) {
                    val triCount = rb.indices.size / 3
                    val validCount = triCount * 3
                    val shortIdx = ShortArray(validCount) { k ->
                        rb.indices[k].coerceIn(0, vCount - 1).toShort()
                    }
                    finalBatches.add(
                        ParsedGlbBatch(
                            name = rb.name,
                            vertices = rb.verts,
                            indices = shortIdx,
                            baseR = rb.baseR, baseG = rb.baseG, baseB = rb.baseB, baseA = rb.baseA,
                            emissiveR = rb.emissiveR, emissiveG = rb.emissiveG, emissiveB = rb.emissiveB,
                            shininess = rb.shininess, specStrength = rb.specStrength,
                            textureIndex = rb.textureIndex,
                            isTransparent = rb.isTransparent,
                            isDoubleSided = rb.isDoubleSided
                        )
                    )
                    totalVerts += vCount
                    totalTris += triCount
                } else {
                    // High-poly mesh (>65k verts): compact vertex-remapped indexed chunks (avoids 3x vertex duplication!)
                    val chunks = emitRemappedIndexedChunks(rb, vCount)
                    for (chunk in chunks) {
                        finalBatches.add(chunk)
                        totalVerts += chunk.vertexCount
                        totalTris += chunk.triangleCount
                    }
                }
            }

            val sortedBatches = finalBatches.sortedBy { if (it.isTransparent) 1 else 0 }
            val suggestedOffsetY = estimateSuggestedGroundOffsetY(
                batches = sortedBatches,
                baseWidth = finalWidth,
                baseLength = finalLength,
                baseHeight = finalHeight
            )

            return Result.success(
                ParsedGlbModel(
                    name = displayName,
                    baseWidth = finalWidth,
                    baseLength = finalLength,
                    baseHeight = finalHeight,
                    autoScaleApplied = autoScale,
                    totalVertices = totalVerts,
                    totalTriangles = totalTris,
                    textures = parsedTextures,
                    batches = sortedBatches,
                    suggestedOffsetY = suggestedOffsetY
                )
            )
        } finally {
            for (raf in mappedChannels) {
                runCatching { raf.close() }
            }
        }
    }

    /**
     * For city/terrain GLBs that include deep below-street geometry (pilings, sewers, ocean skirts),
     * minY sits far below the primary drivable street plateau. Detect the lowest horizontal plateau
     * with significant XZ surface area and return a negative vertical offset that seats it at y=+0.08m.
     */
    private fun estimateSuggestedGroundOffsetY(
        batches: List<ParsedGlbBatch>,
        baseWidth: Float,
        baseLength: Float,
        baseHeight: Float
    ): Float {
        if (max(baseWidth, baseLength) < 40f || baseHeight < 1.0f) return 0f

        val binCount = 128
        val areaBins = DoubleArray(binCount)
        val invH = 1f / baseHeight.coerceAtLeast(0.01f)
        val binStep = baseHeight / binCount.toFloat()

        var totalTriEst = 0
        for (b in batches) totalTriEst += b.triangleCount
        val stride = max(1, totalTriEst / 160_000)
        var triOrd = 0

        for (batch in batches) {
            val verts = batch.vertices
            val indices = batch.indices
            val triCount = batch.triangleCount
            for (t in 0 until triCount) {
                if (triOrd++ % stride != 0) continue
                val i0: Int
                val i1: Int
                val i2: Int
                if (indices != null) {
                    val k = t * 3
                    i0 = (indices[k].toInt() and 0xFFFF) * 8
                    i1 = (indices[k + 1].toInt() and 0xFFFF) * 8
                    i2 = (indices[k + 2].toInt() and 0xFFFF) * 8
                } else {
                    val k = t * 24
                    i0 = k
                    i1 = k + 8
                    i2 = k + 16
                }
                if (i0 + 2 >= verts.size || i1 + 2 >= verts.size || i2 + 2 >= verts.size) continue

                val x0 = verts[i0]; val y0 = verts[i0 + 1]; val z0 = verts[i0 + 2]
                val x1 = verts[i1]; val y1 = verts[i1 + 1]; val z1 = verts[i1 + 2]
                val x2 = verts[i2]; val y2 = verts[i2 + 1]; val z2 = verts[i2 + 2]

                val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
                val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
                val nx = uy * vz - uz * vy
                val ny = uz * vx - ux * vz
                val nz = ux * vy - uy * vx
                val lenSq = nx * nx + ny * ny + nz * nz
                if (lenSq < 1e-8f) continue

                val upDot = abs(ny) / sqrt(lenSq)
                if (upDot < 0.72f) continue

                val xzArea = 0.5 * abs(ny.toDouble())
                val midY = ((y0 + y1 + y2) / 3f).coerceIn(0f, baseHeight)
                val bin = (midY * invH * (binCount - 1)).toInt().coerceIn(0, binCount - 1)
                areaBins[bin] += xzArea
            }
        }

        var maxSmoothArea = 0.0
        val smoothBins = DoubleArray(binCount)
        for (i in 0 until binCount) {
            val prev = if (i > 0) areaBins[i - 1] * 0.5 else 0.0
            val next = if (i + 1 < binCount) areaBins[i + 1] * 0.5 else 0.0
            val s = areaBins[i] + prev + next
            smoothBins[i] = s
            if (s > maxSmoothArea) maxSmoothArea = s
        }
        if (maxSmoothArea <= 1.0) return 0f

        val threshold = maxSmoothArea * 0.14
        for (i in 0 until binCount) {
            if (smoothBins[i] >= threshold) {
                val deckY = (i + 0.5f) * binStep
                return if (deckY > 0.9f) -(deckY - 0.08f) else 0f
            }
        }
        return 0f
    }

    private fun emitRemappedIndexedChunks(rb: RawBatchData, vCount: Int): List<ParsedGlbBatch> {
        val triCount = rb.indices.size / 3
        if (triCount == 0) return emptyList()

        val out = ArrayList<ParsedGlbBatch>()
        val remap = IntArray(vCount) { -1 }
        val touched = IntArray(CHUNK_UNIQUE_VERTS)
        var chunkVerts = FloatArray(CHUNK_UNIQUE_VERTS * 8)
        var chunkIdx = ShortArray(min(triCount * 3, CHUNK_UNIQUE_VERTS * 6).coerceAtLeast(1024))

        var uniqueCount = 0
        var idxCount = 0

        fun flushChunk() {
            if (idxCount < 3 || uniqueCount == 0) return
            out.add(
                ParsedGlbBatch(
                    name = rb.name,
                    vertices = chunkVerts.copyOf(uniqueCount * 8),
                    indices = chunkIdx.copyOf(idxCount),
                    baseR = rb.baseR, baseG = rb.baseG, baseB = rb.baseB, baseA = rb.baseA,
                    emissiveR = rb.emissiveR, emissiveG = rb.emissiveG, emissiveB = rb.emissiveB,
                    shininess = rb.shininess, specStrength = rb.specStrength,
                    textureIndex = rb.textureIndex,
                    isTransparent = rb.isTransparent,
                    isDoubleSided = rb.isDoubleSided
                )
            )
            for (k in 0 until uniqueCount) {
                remap[touched[k]] = -1
            }
            uniqueCount = 0
            idxCount = 0
        }

        for (t in 0 until triCount) {
            val i0 = rb.indices[t * 3].coerceIn(0, vCount - 1)
            val i1 = rb.indices[t * 3 + 1].coerceIn(0, vCount - 1)
            val i2 = rb.indices[t * 3 + 2].coerceIn(0, vCount - 1)

            var newNeeded = 0
            if (remap[i0] < 0) newNeeded++
            if (i1 != i0 && remap[i1] < 0) newNeeded++
            if (i2 != i0 && i2 != i1 && remap[i2] < 0) newNeeded++

            if (uniqueCount + newNeeded > CHUNK_UNIQUE_VERTS) {
                flushChunk()
            }

            if (idxCount + 3 > chunkIdx.size) {
                chunkIdx = chunkIdx.copyOf(chunkIdx.size * 2)
            }

            for (origIdx in intArrayOf(i0, i1, i2)) {
                var mapped = remap[origIdx]
                if (mapped < 0) {
                    mapped = uniqueCount++
                    remap[origIdx] = mapped
                    touched[mapped] = origIdx
                    val srcBase = origIdx * 8
                    val dstBase = mapped * 8
                    for (k in 0..7) {
                        chunkVerts[dstBase + k] = rb.verts[srcBase + k]
                    }
                }
                chunkIdx[idxCount++] = mapped.toShort()
            }
        }
        flushChunk()
        return out
    }

    private data class TransformedPrimitive(
        val prim: Map<*, *>,
        val worldMatrix: FloatArray
    )

    private data class RawBatchData(
        val name: String,
        val verts: FloatArray,
        val indices: IntArray,
        val baseR: Float,
        val baseG: Float,
        val baseB: Float,
        val baseA: Float,
        val emissiveR: Float,
        val emissiveG: Float,
        val emissiveB: Float,
        val shininess: Float,
        val specStrength: Float,
        val textureIndex: Int,
        val isTransparent: Boolean,
        val isDoubleSided: Boolean
    )

    private fun resolveSceneRootNodes(root: Map<*, *>, nodes: List<*>): List<Int> {
        val scenes = root["scenes"] as? List<*>
        val activeSceneIdx = (root["scene"] as? Number)?.toInt() ?: 0
        val sceneNodes = (scenes?.getOrNull(activeSceneIdx) as? Map<*, *>)?.get("nodes") as? List<*>
        if (sceneNodes != null) {
            return sceneNodes.mapNotNull { (it as? Number)?.toInt() }
        }
        if (nodes.isEmpty()) return emptyList()
        val isChild = BooleanArray(nodes.size)
        for (n in nodes) {
            val ch = (n as? Map<*, *>)?.get("children") as? List<*> ?: continue
            for (c in ch) {
                val ci = (c as? Number)?.toInt() ?: continue
                if (ci in isChild.indices) isChild[ci] = true
            }
        }
        return nodes.indices.filter { !isChild[it] }
    }

    private fun traverseNode(
        nodeIdx: Int,
        parentWorld: FloatArray,
        nodes: List<*>,
        meshes: List<*>,
        out: MutableList<TransformedPrimitive>
    ) {
        if (nodeIdx !in nodes.indices) return
        val node = nodes[nodeIdx] as? Map<*, *> ?: return
        val local = readNodeLocalMatrix(node)
        val world = mulMat4(parentWorld, local)

        val meshIdx = (node["mesh"] as? Number)?.toInt()
        if (meshIdx != null && meshIdx in meshes.indices) {
            val meshObj = meshes[meshIdx] as? Map<*, *>
            val prims = meshObj?.get("primitives") as? List<*>
            if (prims != null) {
                for (p in prims) {
                    val primObj = p as? Map<*, *> ?: continue
                    out.add(TransformedPrimitive(primObj, world))
                }
            }
        }

        val children = node["children"] as? List<*> ?: return
        for (c in children) {
            val childIdx = (c as? Number)?.toInt() ?: continue
            traverseNode(childIdx, world, nodes, meshes, out)
        }
    }

    private fun readNodeLocalMatrix(node: Map<*, *>): FloatArray {
        val matList = node["matrix"] as? List<*>
        if (matList != null && matList.size == 16) {
            return FloatArray(16) { i -> (matList[i] as? Number)?.toFloat() ?: 0f }
        }
        val tList = node["translation"] as? List<*>
        val tx = (tList?.getOrNull(0) as? Number)?.toFloat() ?: 0f
        val ty = (tList?.getOrNull(1) as? Number)?.toFloat() ?: 0f
        val tz = (tList?.getOrNull(2) as? Number)?.toFloat() ?: 0f

        val rList = node["rotation"] as? List<*>
        val qx = (rList?.getOrNull(0) as? Number)?.toFloat() ?: 0f
        val qy = (rList?.getOrNull(1) as? Number)?.toFloat() ?: 0f
        val qz = (rList?.getOrNull(2) as? Number)?.toFloat() ?: 0f
        val qw = (rList?.getOrNull(3) as? Number)?.toFloat() ?: 1f

        val sList = node["scale"] as? List<*>
        val sx = (sList?.getOrNull(0) as? Number)?.toFloat() ?: 1f
        val sy = (sList?.getOrNull(1) as? Number)?.toFloat() ?: 1f
        val sz = (sList?.getOrNull(2) as? Number)?.toFloat() ?: 1f

        val x2 = qx + qx; val y2 = qy + qy; val z2 = qz + qz
        val xx = qx * x2; val xy = qx * y2; val xz = qx * z2
        val yy = qy * y2; val yz = qy * z2; val zz = qz * z2
        val wx = qw * x2; val wy = qw * y2; val wz = qw * z2

        return floatArrayOf(
            (1f - (yy + zz)) * sx, (xy + wz) * sx, (xz - wy) * sx, 0f,
            (xy - wz) * sy, (1f - (xx + zz)) * sy, (yz + wx) * sy, 0f,
            (xz + wy) * sz, (yz - wx) * sz, (1f - (xx + yy)) * sz, 0f,
            tx, ty, tz, 1f
        )
    }

    private fun readBufferViewBytes(bv: Map<*, *>?, buffers: List<ByteBuffer>): ByteArray? {
        if (bv == null) return null
        val bufIdx = (bv["buffer"] as? Number)?.toInt() ?: 0
        if (bufIdx !in buffers.indices) return null
        val src = buffers[bufIdx]
        val offset = ((bv["byteOffset"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val len = ((bv["byteLength"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        if (len == 0 || offset + len > src.limit()) return null
        val out = ByteArray(len)
        val dup = src.duplicate()
        dup.position(offset)
        dup.get(out)
        return out
    }

    private fun spillBufferViewToFile(bv: Map<*, *>?, buffers: List<ByteBuffer>, outFile: File): File? {
        if (bv == null) return null
        val bufIdx = (bv["buffer"] as? Number)?.toInt() ?: 0
        if (bufIdx !in buffers.indices) return null
        val src = buffers[bufIdx]
        val offset = ((bv["byteOffset"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val len = ((bv["byteLength"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        if (len == 0 || offset + len > src.limit()) return null
        val dup = src.duplicate()
        dup.position(offset)
        val chunk = ByteArray(65536)
        var remaining = len
        FileOutputStream(outFile).use { fos ->
            while (remaining > 0) {
                val n = min(chunk.size, remaining)
                dup.get(chunk, 0, n)
                fos.write(chunk, 0, n)
                remaining -= n
            }
        }
        return outFile
    }

    private fun readAccessorFloats(
        accIdx: Int,
        accessors: List<*>,
        bufferViews: List<*>,
        buffers: List<ByteBuffer>
    ): FloatArray? {
        if (accIdx !in accessors.indices) return null
        val acc = accessors[accIdx] as? Map<*, *> ?: return null
        val bvIdx = (acc["bufferView"] as? Number)?.toInt() ?: return null
        if (bvIdx !in bufferViews.indices) return null
        val bv = bufferViews[bvIdx] as? Map<*, *> ?: return null
        val bufIdx = (bv["buffer"] as? Number)?.toInt() ?: 0
        if (bufIdx !in buffers.indices) return null
        val bb = buffers[bufIdx].duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bufLimit = bb.limit()

        val count = (acc["count"] as? Number)?.toInt() ?: return null
        val compType = (acc["componentType"] as? Number)?.toInt() ?: return null
        val typeStr = (acc["type"] as? String) ?: "SCALAR"
        val normalized = (acc["normalized"] as? Boolean) ?: false
        val comps = componentCountForType(typeStr)
        val compSize = byteSizeForComponent(compType)
        val defaultStride = comps * compSize
        val stride = max(defaultStride, (bv["byteStride"] as? Number)?.toInt() ?: defaultStride)

        val bvOffset = (bv["byteOffset"] as? Number)?.toInt() ?: 0
        val accOffset = (acc["byteOffset"] as? Number)?.toInt() ?: 0
        val baseOffset = bvOffset + accOffset

        val out = FloatArray(count * comps)

        for (i in 0 until count) {
            val rowOffset = baseOffset + i * stride
            if (rowOffset + defaultStride > bufLimit) break
            for (c in 0 until comps) {
                val p = rowOffset + c * compSize
                out[i * comps + c] = when (compType) {
                    5126 -> bb.getFloat(p)
                    5120 -> {
                        val v = bb.get(p).toInt()
                        if (normalized) max(-1f, v / 127f) else v.toFloat()
                    }
                    5121 -> {
                        val v = bb.get(p).toInt() and 0xFF
                        if (normalized) v / 255f else v.toFloat()
                    }
                    5122 -> {
                        val v = bb.getShort(p).toInt()
                        if (normalized) max(-1f, v / 32767f) else v.toFloat()
                    }
                    5123 -> {
                        val v = bb.getShort(p).toInt() and 0xFFFF
                        if (normalized) v / 65535f else v.toFloat()
                    }
                    5125 -> (bb.getInt(p).toLong() and 0xFFFFFFFFL).toFloat()
                    else -> 0f
                }
            }
        }
        return out
    }

    private fun readAccessorIndices(
        accIdx: Int,
        accessors: List<*>,
        bufferViews: List<*>,
        buffers: List<ByteBuffer>
    ): IntArray? {
        if (accIdx !in accessors.indices) return null
        val acc = accessors[accIdx] as? Map<*, *> ?: return null
        val bvIdx = (acc["bufferView"] as? Number)?.toInt() ?: return null
        if (bvIdx !in bufferViews.indices) return null
        val bv = bufferViews[bvIdx] as? Map<*, *> ?: return null
        val bufIdx = (bv["buffer"] as? Number)?.toInt() ?: 0
        if (bufIdx !in buffers.indices) return null
        val bb = buffers[bufIdx].duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bufLimit = bb.limit()

        val count = (acc["count"] as? Number)?.toInt() ?: return null
        val compType = (acc["componentType"] as? Number)?.toInt() ?: return null
        val compSize = byteSizeForComponent(compType)
        val stride = max(compSize, (bv["byteStride"] as? Number)?.toInt() ?: compSize)
        val baseOffset = ((bv["byteOffset"] as? Number)?.toInt() ?: 0) + ((acc["byteOffset"] as? Number)?.toInt() ?: 0)

        val out = IntArray(count)
        for (i in 0 until count) {
            val p = baseOffset + i * stride
            if (p + compSize > bufLimit) break
            out[i] = when (compType) {
                5121 -> bb.get(p).toInt() and 0xFF
                5123 -> bb.getShort(p).toInt() and 0xFFFF
                5125 -> bb.getInt(p)
                5122 -> bb.getShort(p).toInt() and 0xFFFF
                else -> 0
            }
        }
        return out
    }

    private fun componentCountForType(type: String): Int = when (type) {
        "SCALAR" -> 1
        "VEC2" -> 2
        "VEC3" -> 3
        "VEC4" -> 4
        "MAT2" -> 4
        "MAT3" -> 9
        "MAT4" -> 16
        else -> 1
    }

    private fun byteSizeForComponent(compType: Int): Int = when (compType) {
        5120, 5121 -> 1
        5122, 5123 -> 2
        5125, 5126 -> 4
        else -> 4
    }

    private fun <T> resolveAsset(uri: String, map: Map<String, T>): T? {
        if (map.isEmpty()) return null
        val decodedUri = decodePercentEncoding(uri)
        val norm = normalizeAssetKey(decodedUri)
        map[norm]?.let { return it }
        val base = norm.substringAfterLast('/')
        map[base]?.let { return it }
        // Fallback suffix match (handles "../../textures/albedo.png" etc.)
        for ((k, v) in map) {
            if (k.endsWith("/$base") || k == base) return v
        }
        return null
    }

    private fun normalizeAssetKey(raw: String): String {
        return raw.replace('\\', '/')
            .trim()
            .trimStart('/')
            .removePrefix("./")
            .lowercase()
    }

    private fun decodePercentEncoding(s: String): String {
        if ('%' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '%' && i + 2 < s.length) {
                val hex = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    sb.append(hex.toChar())
                    i += 3
                    continue
                }
            }
            sb.append(s[i])
            i++
        }
        return sb.toString()
    }

    private fun decodeDataUri(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val header = uri.substring(0, comma)
        val payload = uri.substring(comma + 1)
        return if (header.contains(";base64", ignoreCase = true)) {
            Base64.getDecoder().decode(payload)
        } else {
            payload.toByteArray(Charsets.UTF_8)
        }
    }

    private fun identityMat4(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private fun mulMat4(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0..3) {
            for (row in 0..3) {
                r[col * 4 + row] =
                    a[row] * b[col * 4] +
                    a[4 + row] * b[col * 4 + 1] +
                    a[8 + row] * b[col * 4 + 2] +
                    a[12 + row] * b[col * 4 + 3]
            }
        }
        return r
    }

    private fun upper3x3Determinant(m: FloatArray): Float {
        val a00 = m[0]; val a01 = m[4]; val a02 = m[8]
        val a10 = m[1]; val a11 = m[5]; val a12 = m[9]
        val a20 = m[2]; val a21 = m[6]; val a22 = m[10]
        return a00 * (a11 * a22 - a12 * a21) -
            a01 * (a10 * a22 - a12 * a20) +
            a02 * (a10 * a21 - a11 * a20)
    }

    private fun upper3x3InverseTranspose(m: FloatArray): FloatArray {
        val a00 = m[0]; val a01 = m[4]; val a02 = m[8]
        val a10 = m[1]; val a11 = m[5]; val a12 = m[9]
        val a20 = m[2]; val a21 = m[6]; val a22 = m[10]

        val c00 = a11 * a22 - a12 * a21
        val c01 = -(a10 * a22 - a12 * a20)
        val c02 = a10 * a21 - a11 * a20
        val c10 = -(a01 * a22 - a02 * a21)
        val c11 = a00 * a22 - a02 * a20
        val c12 = -(a00 * a21 - a01 * a20)
        val c20 = a01 * a12 - a02 * a11
        val c21 = -(a00 * a12 - a02 * a10)
        val c22 = a00 * a11 - a01 * a10

        val det = a00 * c00 + a01 * c01 + a02 * c02
        if (abs(det) < 1e-8f) {
            return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        }
        val invDet = 1f / det
        // Inverse-transpose in column-major 3x3 matches cofactor matrix directly
        return floatArrayOf(
            c00 * invDet, c10 * invDet, c20 * invDet,
            c01 * invDet, c11 * invDet, c21 * invDet,
            c02 * invDet, c12 * invDet, c22 * invDet
        )
    }

    private class JsonReader(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected token '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(pos < src.length && src[pos] == ':') { "Expected ':' in JSON object" }
                pos++
                map[key] = parseValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                require(pos < src.length && src[pos] == '}') { "Expected '}' in JSON object" }
                pos++
                return map
            }
        }

        private fun parseArray(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                require(pos < src.length && src[pos] == ']') { "Expected ']' in JSON array" }
                pos++
                return list
            }
        }

        private fun parseString(): String {
            require(pos < src.length && src[pos] == '"') { "Expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val esc = src[pos++]
                        when (esc) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val code = src.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length) {
                val c = src[pos]
                if (c in '0'..'9' || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++
                } else break
            }
            val token = src.substring(start, pos)
            return if ('.' in token || 'e' in token || 'E' in token) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos] <= ' ') pos++
        }
    }
}
