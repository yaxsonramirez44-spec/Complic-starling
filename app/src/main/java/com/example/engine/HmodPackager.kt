package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.CompilationPipelineResult
import com.example.model.MinecraftVersionProfile
import com.example.model.ParsedModProject
import com.example.model.StarlingTargetMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object HmodPackager {

    fun compileAndPackage(
        context: Context,
        project: ParsedModProject,
        targetMode: StarlingTargetMode,
        targetVersion: MinecraftVersionProfile,
        editedManifestOverride: String? = null,
        editedRustOverride: String? = null
    ): CompilationPipelineResult {
        val modId = ModArchiveParser.sanitizeModId(project.modId)
        val bundle = SourceTranspiler.transpile(
            project = project,
            targetMode = targetMode,
            targetVersion = targetVersion,
            editedManifestOverride = editedManifestOverride,
            editedRustOverride = editedRustOverride
        )

        val buildsDir = File(context.filesDir, "hmod_builds").apply { mkdirs() }
        val safeVersion = project.version.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outputFileName = "${modId}-v${safeVersion}-${targetMode.hmodKind}.hmod"
        val outputFile = File(buildsDir, outputFileName)

        val zipBytes = buildHmodArchiveBytes(project, modId, bundle.generatedFiles)

        FileOutputStream(outputFile).use { fos ->
            fos.write(zipBytes)
        }

        val sha256 = WasmSynthesizer.sha256Hex(zipBytes)
        val finalLogs = bundle.logs +
            "[PACKAGER] Archivo .hmod compilado: $outputFileName (${zipBytes.size} bytes)" +
            "[PACKAGER] SHA-256: ${sha256.take(16)}..."

        return CompilationPipelineResult(
            projectId = UUID.randomUUID().toString(),
            modId = modId,
            modName = project.modName,
            modVersion = project.version,
            sourceEdition = project.edition,
            targetMode = targetMode,
            targetVersion = targetVersion,
            outputHmodPath = outputFile.absolutePath,
            outputFileName = outputFileName,
            outputSizeBytes = zipBytes.size.toLong(),
            sha256Hex = sha256,
            generatedFiles = bundle.generatedFiles,
            diagnostics = bundle.diagnostics,
            buildLogs = finalLogs,
            timestampMillis = System.currentTimeMillis()
        )
    }

    fun buildHmodArchiveBytes(
        project: ParsedModProject,
        modId: String,
        generatedFiles: List<com.example.model.CompiledOutputFile>
    ): ByteArray {
        val binaryLookup = project.entries
            .filter { it.isBinary && it.rawBytes != null }
            .associateBy { entry ->
                val lower = entry.path.lowercase()
                if (lower.startsWith("textures/")) {
                    "assets/$modId/textures/${entry.path.removePrefix("textures/")}"
                } else {
                    entry.path
                }
            }

        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                val seenPaths = mutableSetOf<String>()
                generatedFiles.forEach { file ->
                    if (!seenPaths.add(file.relativePath)) return@forEach
                    val entryBytes = when {
                        file.relativePath == "mod.wasm" -> {
                            WasmSynthesizer.synthesizeStarlingWasmModule(
                                hasTick = "on_tick" in project.detectedHooks,
                                hasBlockBreak = "on_block_break" in project.detectedHooks,
                                hasItemUse = "on_item_use" in project.detectedHooks
                            )
                        }
                        file.isBinary -> {
                            binaryLookup[file.relativePath]?.rawBytes ?: ByteArray(0)
                        }
                        else -> file.contentText.toByteArray(Charsets.UTF_8)
                    }
                    zos.putNextEntry(ZipEntry(file.relativePath))
                    zos.write(entryBytes)
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }
    }

    fun exportToUri(context: Context, sourcePath: String, destinationUri: Uri): Boolean {
        val file = File(sourcePath)
        if (!file.exists()) return false
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            file.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: return false
        return true
    }

    fun getShareableUri(context: Context, sourcePath: String): Uri? {
        val file = File(sourcePath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }
}
