package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.DefaultModTemplate
import com.example.model.ParsedAssetEntry
import com.example.model.ParsedModProject
import com.example.model.SourceEdition
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object ModArchiveParser {

    private val textExtensions = setOf(
        "json", "mcmeta", "toml", "java", "kt", "js", "ts", "rs",
        "txt", "md", "yml", "yaml", "properties", "lang", "cfg", "mcfunction"
    )

    fun fromTemplate(template: DefaultModTemplate): ParsedModProject {
        val entries = mutableListOf<ParsedAssetEntry>()
        entries.add(
            ParsedAssetEntry(
                path = template.sourceFileName,
                sizeBytes = template.primarySourceCode.toByteArray().size.toLong(),
                isBinary = false,
                textContent = template.primarySourceCode
            )
        )
        val manifestPath = when (template.edition) {
            SourceEdition.JAVA_FABRIC -> "fabric.mod.json"
            SourceEdition.JAVA_FORGE, SourceEdition.JAVA_NEOFORGE -> "META-INF/mods.toml"
            SourceEdition.BEDROCK_ADDON, SourceEdition.BEDROCK_SCRIPT -> "manifest.json"
            SourceEdition.STARLING_RUST -> "horizon-mod.toml"
            SourceEdition.UNIVERSAL_DATAPACK -> "pack.mcmeta"
        }
        entries.add(
            ParsedAssetEntry(
                path = manifestPath,
                sizeBytes = template.primaryManifestText.toByteArray().size.toLong(),
                isBinary = false,
                textContent = template.primaryManifestText
            )
        )
        template.extraSampleFiles.forEach { (path, content) ->
            entries.add(
                ParsedAssetEntry(
                    path = path,
                    sizeBytes = content.toByteArray().size.toLong(),
                    isBinary = false,
                    textContent = content
                )
            )
        }
        return analyzeEntries(
            fileName = template.sourceFileName,
            entries = entries,
            fallbackModId = template.modId,
            fallbackModName = template.modName,
            fallbackVersion = template.version,
            fallbackAuthor = template.author,
            fallbackDescription = template.description,
            sourceUriString = null
        )
    }

    fun parseFromUri(context: Context, uri: Uri): ParsedModProject {
        val fileName = resolveDisplayName(context, uri) ?: "imported_mod.zip"
        val bytes = context.contentResolver.openInputStream(uri)?.use { readAllBytesLimited(it) }
            ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado.")
        return parseFromBytes(fileName, bytes, uri.toString())
    }

    fun parseFromBytes(
        fileName: String,
        bytes: ByteArray,
        sourceUriString: String? = null
    ): ParsedModProject {
        val lower = fileName.lowercase()
        val entries = mutableListOf<ParsedAssetEntry>()

        val looksLikeZip = lower.endsWith(".jar") ||
            lower.endsWith(".zip") ||
            lower.endsWith(".mcpack") ||
            lower.endsWith(".mcaddon") ||
            lower.endsWith(".hmod") ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

        if (looksLikeZip) {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 600) {
                    if (!entry.isDirectory) {
                        val contentBytes = readZipEntryBytes(zis, maxBytes = 1024 * 1024)
                        val ext = entry.name.substringAfterLast('.', "").lowercase()
                        val isText = ext in textExtensions
                        entries.add(
                            ParsedAssetEntry(
                                path = entry.name,
                                sizeBytes = contentBytes.size.toLong(),
                                isBinary = !isText,
                                textContent = if (isText) contentBytes.toString(Charsets.UTF_8) else null,
                                rawBytes = if (!isText) contentBytes else null
                            )
                        )
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } else {
            val text = bytes.toString(Charsets.UTF_8)
            entries.add(
                ParsedAssetEntry(
                    path = fileName,
                    sizeBytes = bytes.size.toLong(),
                    isBinary = false,
                    textContent = text
                )
            )
        }

        val cleanBaseName = fileName.substringBeforeLast('.')
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
            .ifBlank { "custom_starling_mod" }

        return analyzeEntries(
            fileName = fileName,
            entries = entries,
            fallbackModId = cleanBaseName,
            fallbackModName = fileName.substringBeforeLast('.'),
            fallbackVersion = "1.0.0",
            fallbackAuthor = "Android User",
            fallbackDescription = "Mod importado y adaptado para Minecraft Starling.",
            sourceUriString = sourceUriString
        )
    }

    private fun analyzeEntries(
        fileName: String,
        entries: List<ParsedAssetEntry>,
        fallbackModId: String,
        fallbackModName: String,
        fallbackVersion: String,
        fallbackAuthor: String,
        fallbackDescription: String,
        sourceUriString: String?
    ): ParsedModProject {
        val fabricJson = entries.find { it.path.equals("fabric.mod.json", ignoreCase = true) }
        val neoforgeToml = entries.find { it.path.equals("META-INF/neoforge.mods.toml", ignoreCase = true) }
        val forgeToml = entries.find { it.path.equals("META-INF/mods.toml", ignoreCase = true) }
        val mcmodInfo = entries.find { it.path.equals("mcmod.info", ignoreCase = true) }
        val horizonToml = entries.find { it.path.equals("horizon-mod.toml", ignoreCase = true) }
        val bedrockManifest = entries.find {
            it.path.equals("manifest.json", ignoreCase = true) ||
                it.path.endsWith("/manifest.json", ignoreCase = true)
        }
        val packMcmeta = entries.find { it.path.equals("pack.mcmeta", ignoreCase = true) }

        var modId = fallbackModId
        var modName = fallbackModName
        var version = fallbackVersion
        var authors = listOf(fallbackAuthor)
        var description = fallbackDescription
        var license = "MIT"
        var loaderVersion = "Desconocido"
        var detectedSourceVersion = "Multi-versión"
        var primaryManifestText = ""

        val hasBedrockScripts = entries.any {
            it.path.endsWith(".js", true) || it.path.endsWith(".ts", true)
        } || (bedrockManifest?.textContent?.contains("\"script\"") == true)

        val edition = when {
            horizonToml != null -> SourceEdition.STARLING_RUST
            fabricJson != null -> SourceEdition.JAVA_FABRIC
            neoforgeToml != null -> SourceEdition.JAVA_NEOFORGE
            forgeToml != null || mcmodInfo != null -> SourceEdition.JAVA_FORGE
            bedrockManifest != null && hasBedrockScripts -> SourceEdition.BEDROCK_SCRIPT
            bedrockManifest != null -> SourceEdition.BEDROCK_ADDON
            entries.any { it.path.endsWith(".java", true) || it.path.endsWith(".class", true) } ->
                SourceEdition.JAVA_FABRIC
            entries.any { it.path.endsWith(".js", true) || it.path.endsWith(".ts", true) } ->
                SourceEdition.BEDROCK_SCRIPT
            entries.any { it.path.endsWith(".rs", true) } -> SourceEdition.STARLING_RUST
            else -> SourceEdition.UNIVERSAL_DATAPACK
        }

        // Extract manifest metadata cleanly
        when {
            fabricJson?.textContent != null -> {
                primaryManifestText = fabricJson.textContent
                SimpleJson.parseObject(fabricJson.textContent)?.let { obj ->
                    modId = sanitizeModId((obj["id"] as? String) ?: modId)
                    modName = (obj["name"] as? String)?.ifBlank { modName } ?: modName
                    version = (obj["version"] as? String)?.ifBlank { version } ?: version
                    description = (obj["description"] as? String)?.ifBlank { description } ?: description
                    license = (obj["license"] as? String)?.ifBlank { license } ?: license
                    val authArr = obj["authors"] as? List<*>
                    if (authArr != null && authArr.isNotEmpty()) {
                        authors = authArr.mapNotNull { item ->
                            when (item) {
                                is String -> item
                                is Map<*, *> -> item["name"] as? String
                                else -> null
                            }
                        }.filter { it.isNotBlank() }
                    }
                    val depends = obj["depends"] as? Map<*, *>
                    if (depends != null) {
                        detectedSourceVersion = (depends["minecraft"] as? String) ?: "1.20.x - 1.21.x"
                        val fl = (depends["fabricloader"] as? String) ?: ">=0.15"
                        loaderVersion = "Fabric Loader $fl"
                    }
                }
            }
            (neoforgeToml ?: forgeToml)?.textContent != null -> {
                val text = (neoforgeToml ?: forgeToml)!!.textContent!!
                primaryManifestText = text
                modId = sanitizeModId(extractTomlValue(text, "modId") ?: modId)
                modName = extractTomlValue(text, "displayName") ?: modName
                version = extractTomlValue(text, "version") ?: version
                license = extractTomlValue(text, "license") ?: license
                extractTomlValue(text, "authors")?.let { authors = listOf(it) }
                extractTomlValue(text, "description")?.let { description = it }
                loaderVersion = if (neoforgeToml != null) "NeoForge FML" else "Forge FML"
                detectedSourceVersion = extractTomlValue(text, "versionRange") ?: "1.20.x / 1.21.x"
            }
            horizonToml?.textContent != null -> {
                val text = horizonToml.textContent
                primaryManifestText = text
                modId = sanitizeModId(extractTomlValue(text, "id") ?: modId)
                modName = extractTomlValue(text, "name") ?: modName
                version = extractTomlValue(text, "version") ?: version
                license = extractTomlValue(text, "license") ?: license
                extractTomlValue(text, "description")?.let { description = it }
                loaderVersion = "Horizon / Starling SDK"
                detectedSourceVersion = "Horizon 26.3"
            }
            bedrockManifest?.textContent != null -> {
                primaryManifestText = bedrockManifest.textContent
                SimpleJson.parseObject(bedrockManifest.textContent)?.let { obj ->
                    val header = obj["header"] as? Map<*, *>
                    if (header != null) {
                        val rawName = (header["name"] as? String)?.ifBlank { modName } ?: modName
                        modName = rawName
                        modId = sanitizeModId(rawName)
                        description = (header["description"] as? String)?.ifBlank { description } ?: description
                        version = formatVersionList(header["version"] as? List<*>) ?: version
                        val minEng = formatVersionList(header["min_engine_version"] as? List<*>)
                        if (minEng != null) {
                            detectedSourceVersion = "Bedrock $minEng"
                        }
                    }
                    val fmt = (obj["format_version"] as? Number)?.toInt() ?: 2
                    loaderVersion = if (hasBedrockScripts) "Bedrock Script API" else "Bedrock Add-on v$fmt"
                }
            }
            packMcmeta?.textContent != null -> {
                primaryManifestText = packMcmeta.textContent
                SimpleJson.parseObject(packMcmeta.textContent)?.let { obj ->
                    val pack = obj["pack"] as? Map<*, *>
                    if (pack != null) {
                        description = (pack["description"] as? String) ?: description
                        val pf = (pack["pack_format"] as? Number)?.toInt() ?: 48
                        detectedSourceVersion = "pack_format $pf"
                        loaderVersion = "Vanilla Data/Resource Pack"
                    }
                }
            }
        }

        val primaryCodeEntry = entries.firstOrNull {
            it.path.endsWith(".java", true) ||
                it.path.endsWith(".kt", true) ||
                it.path.endsWith(".js", true) ||
                it.path.endsWith(".ts", true) ||
                it.path.endsWith(".rs", true)
        } ?: entries.firstOrNull { !it.isBinary && it.textContent != null }

        val allTextForScan = entries.mapNotNull { it.textContent }.joinToString("\n")

        val detectedBlocks = linkedSetOf<String>()
        val detectedItems = linkedSetOf<String>()
        val detectedRecipes = linkedSetOf<String>()
        val detectedEntities = linkedSetOf<String>()
        val detectedHooks = linkedSetOf<String>()

        entries.forEach { entry ->
            val p = entry.path.lowercase()
            val fileBase = entry.path.substringAfterLast('/').substringBeforeLast('.')
            when {
                "/blocks/" in p || p.startsWith("blocks/") || "/blockstates/" in p -> detectedBlocks += fileBase
                "/items/" in p || p.startsWith("items/") -> detectedItems += fileBase
                "/recipe/" in p || "/recipes/" in p || p.startsWith("recipes/") -> detectedRecipes += fileBase
                "/entities/" in p || p.startsWith("entities/") -> detectedEntities += fileBase
            }
        }

        // Scan code for registrations and event hooks
        Regex("""Identifier\.(?:of|tryParse)\([^,]+,\s*"([a-z0-9_]+)"\)""").findAll(allTextForScan)
            .forEach { detectedItems += it.groupValues[1] }
        Regex("""register\("([a-z0-9_]+)"\s*,""").findAll(allTextForScan)
            .forEach { detectedBlocks += it.groupValues[1] }
        Regex("""(?:ItemDefinition|BlockDefinition)::new\("([^"]+)"""").findAll(allTextForScan)
            .forEach { detectedItems += it.groupValues[1].substringAfter(':') }
        Regex("""([a-z0-9_]+:[a-z0-9_]+)""").findAll(allTextForScan).forEach { match ->
            val id = match.groupValues[1]
            if (!id.startsWith("minecraft:")) {
                if ("item" in id || "pick" in id || "feather" in id || "wrench" in id || "ingot" in id) {
                    detectedItems += id.substringAfter(':')
                }
            }
        }

        val hookChecks = listOf(
            "PlayerBlockBreakEvents" to "on_block_break",
            "playerBreakBlock" to "on_block_break",
            "on_block_break" to "on_block_break",
            "ServerTickEvents" to "on_tick",
            "TickEvent" to "on_tick",
            "runInterval" to "on_tick",
            "on_tick" to "on_tick",
            "itemUse" to "on_item_use",
            "UseItem" to "on_item_use",
            "onInitialize" to "on_init",
            "@Mod" to "on_init",
            "@Inject" to "mixin_hook"
        )
        hookChecks.forEach { (needle, hookName) ->
            if (allTextForScan.contains(needle)) detectedHooks += hookName
        }

        val bytecodeCount = entries.count { it.path.endsWith(".class", true) }
        val mixinConfigs = entries.filter { it.path.endsWith("mixins.json", true) }.map { it.path }

        return ParsedModProject(
            modId = modId,
            modName = modName,
            version = version,
            authors = authors.ifEmpty { listOf("Unknown") },
            description = description,
            license = license,
            edition = edition,
            loaderVersion = loaderVersion,
            detectedSourceVersion = detectedSourceVersion,
            detectedBlocks = detectedBlocks.toList(),
            detectedItems = detectedItems.toList(),
            detectedRecipes = detectedRecipes.toList(),
            detectedEntities = detectedEntities.toList(),
            detectedHooks = detectedHooks.toList(),
            bytecodeClassCount = bytecodeCount,
            mixinConfigs = mixinConfigs,
            primarySourceCode = primaryCodeEntry?.textContent ?: "// Archivo binario o sin código fuente directo.\n// StarlingForge adaptará los datos JSON, recetas y texturas.",
            primaryManifestText = primaryManifestText.ifBlank { "// Sin manifiesto explícito; se generará horizon-mod.toml" },
            sourceFileName = primaryCodeEntry?.path ?: fileName,
            entries = entries,
            sourceUriString = sourceUriString
        )
    }

    private fun extractTomlValue(toml: String, key: String): String? {
        val regex = Regex("""(?m)^\s*${Regex.escape(key)}\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        val match = regex.find(toml) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }.trim().ifBlank { null }
    }

    private fun formatVersionList(arr: List<*>?): String? {
        if (arr == null || arr.isEmpty()) return null
        return arr.joinToString(".") { ((it as? Number)?.toInt() ?: 0).toString() }
    }

    fun sanitizeModId(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return cleaned.ifBlank { "starling_converted_mod" }.take(40)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun readAllBytesLimited(input: InputStream, maxBytes: Int = 24 * 1024 * 1024): ByteArray {
        val buffer = ByteArrayOutputStream()
        val data = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(data)
            if (read == -1) break
            total += read
            if (total > maxBytes) break
            buffer.write(data, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun readZipEntryBytes(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val data = ByteArray(4096)
        var total = 0
        while (true) {
            val read = zis.read(data)
            if (read == -1) break
            total += read
            if (total > maxBytes) break
            buffer.write(data, 0, read)
        }
        return buffer.toByteArray()
    }
}
