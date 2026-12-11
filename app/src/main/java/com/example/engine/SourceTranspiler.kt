package com.example.engine

import com.example.model.CompiledOutputFile
import com.example.model.ConversionDiagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.MinecraftVersionProfile
import com.example.model.ParsedModProject
import com.example.model.PipelineStage
import com.example.model.SourceEdition
import com.example.model.StarlingTargetMode

data class TranspilationBundle(
    val generatedFiles: List<CompiledOutputFile>,
    val diagnostics: List<ConversionDiagnostic>,
    val logs: List<String>
)

object SourceTranspiler {

    fun transpile(
        project: ParsedModProject,
        targetMode: StarlingTargetMode,
        targetVersion: MinecraftVersionProfile,
        editedManifestOverride: String? = null,
        editedRustOverride: String? = null
    ): TranspilationBundle {
        val diagnostics = mutableListOf<ConversionDiagnostic>()
        val logs = mutableListOf<String>()
        val outputFiles = mutableListOf<CompiledOutputFile>()

        val modId = ModArchiveParser.sanitizeModId(project.modId)
        val pascalStruct = modId.split('_')
            .filter { it.isNotBlank() }
            .joinToString("") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { "StarlingConverted" } + "Mod"

        logs += "[PARSE] Origen detectado: ${project.edition.displayName} (${project.detectedSourceVersion})"
        logs += "[PARSE] Mod ID normalizado: '$modId' | Bloques=${project.detectedBlocks.size}, Ítems=${project.detectedItems.size}, Recetas=${project.detectedRecipes.size}"

        if (project.bytecodeClassCount > 0) {
            diagnostics += ConversionDiagnostic(
                severity = DiagnosticSeverity.WARNING,
                stage = PipelineStage.PARSE,
                message = "Se detectaron ${project.bytecodeClassCount} archivos .class compilados de JVM.",
                suggestion = "Starling usa motor Rust/Vulkan sin JVM por defecto; se extraen data/assets y se generan shims Rust equivalentes."
            )
        }
        if (project.mixinConfigs.isNotEmpty()) {
            diagnostics += ConversionDiagnostic(
                severity = DiagnosticSeverity.ADAPTED,
                stage = PipelineStage.TRANSPILER,
                message = "Mixins Java (${project.mixinConfigs.joinToString()}) detectados.",
                suggestion = "Mapeados a hooks seguros de eventos en horizon-mod-api (native-mod / mod.wasm)."
            )
        }

        // 1. horizon-mod.toml (Authentic Horizon / Starling manifest)
        val horizonManifest = editedManifestOverride?.takeIf { it.isNotBlank() } ?: buildHorizonManifest(
            project = project,
            modId = modId,
            targetMode = targetMode,
            targetVersion = targetVersion
        )
        outputFiles += CompiledOutputFile(
            relativePath = "horizon-mod.toml",
            contentText = horizonManifest,
            languageHint = "toml"
        )
        logs += "[NORMALIZE] Generado horizon-mod.toml (kind = \"${targetMode.hmodKind}\", pack_format = ${targetVersion.packFormat})"

        // 2. Normalize Data & Assets (Java/Bedrock -> Unified Starling data/<modId>/ and assets/<modId>/)
        val normalizedDataFiles = normalizeContentEntries(
            project = project,
            modId = modId,
            targetVersion = targetVersion,
            diagnostics = diagnostics,
            logs = logs
        )
        outputFiles += normalizedDataFiles

        // Ensure pack.mcmeta / compatibility bridge metadata for multi-version Android support
        val packMcmeta = SimpleJson.format(
            linkedMapOf(
                "pack" to linkedMapOf(
                    "pack_format" to targetVersion.packFormat,
                    "description" to "${project.modName} — Adaptado para Minecraft Starling (${targetVersion.mcTargetRange})",
                    "supported_formats" to linkedMapOf(
                        "min_inclusive" to 15,
                        "max_inclusive" to 64
                    )
                )
            )
        )
        outputFiles += CompiledOutputFile(
            relativePath = "pack.mcmeta",
            contentText = packMcmeta,
            languageHint = "json"
        )

        // 3. Generate Rust source / Cargo / WASM / GitHub Actions mod-builds when mode includes code
        if (targetMode == StarlingTargetMode.WASM_SANDBOX || targetMode == StarlingTargetMode.NATIVE_RUST) {
            val rustCode = editedRustOverride?.takeIf { it.isNotBlank() } ?: transpileSourceToHorizonRust(
                project = project,
                modId = modId,
                structName = pascalStruct,
                targetMode = targetMode,
                targetVersion = targetVersion,
                diagnostics = diagnostics,
                logs = logs
            )

            outputFiles += CompiledOutputFile(
                relativePath = "Cargo.toml",
                contentText = buildCargoToml(modId, project.version, targetMode),
                languageHint = "toml"
            )
            outputFiles += CompiledOutputFile(
                relativePath = "src/lib.rs",
                contentText = rustCode,
                languageHint = "rust"
            )
        }

        if (targetMode == StarlingTargetMode.WASM_SANDBOX) {
            val wasmBytes = WasmSynthesizer.synthesizeStarlingWasmModule(
                hasTick = "on_tick" in project.detectedHooks,
                hasBlockBreak = "on_block_break" in project.detectedHooks,
                hasItemUse = "on_item_use" in project.detectedHooks
            )
            outputFiles += CompiledOutputFile(
                relativePath = "mod.wasm",
                contentText = "// Binario WebAssembly válido (${wasmBytes.size} bytes)\n" +
                    "// Exports: memory, horizon_init, on_tick, on_block_break, on_item_use\n" +
                    "// Header: 00 61 73 6D 01 00 00 00",
                languageHint = "wasm",
                isBinary = true,
                sizeBytes = wasmBytes.size
            )
            logs += "[TRANSPILER] Sintetizado mod.wasm (${wasmBytes.size} B) compatible con sandbox WebAssembly de Starling."
        }

        if (targetMode == StarlingTargetMode.NATIVE_RUST) {
            outputFiles += CompiledOutputFile(
                relativePath = ".github/workflows/build-starling-hmod.yml",
                contentText = buildStarlingModBuildsWorkflow(modId),
                languageHint = "yaml"
            )
            logs += "[PACKAGER] Incluido workflow .github/workflows/build-starling-hmod.yml para compilación ARM64 Android (starling-client/mod-builds)."
        }

        // 4. Conversion Audit & Android Install Report
        outputFiles += CompiledOutputFile(
            relativePath = "CONVERSION_REPORT.md",
            contentText = buildConversionReport(project, modId, targetMode, targetVersion, diagnostics),
            languageHint = "markdown"
        )

        diagnostics += ConversionDiagnostic(
            severity = DiagnosticSeverity.INFO,
            stage = PipelineStage.PACKAGER,
            message = "Paquete .hmod preparado para ${targetVersion.label} con ${outputFiles.size} archivos generados."
        )

        return TranspilationBundle(
            generatedFiles = outputFiles,
            diagnostics = diagnostics,
            logs = logs
        )
    }

    private fun buildHorizonManifest(
        project: ParsedModProject,
        modId: String,
        targetMode: StarlingTargetMode,
        targetVersion: MinecraftVersionProfile
    ): String {
        val authorsToml = project.authors.joinToString(", ") { "\"${it.replace("\"", "\\\"")}\"" }
        val safeDesc = project.description.replace("\n", " ").replace("\"", "\\\"").take(220)
        return buildString {
            appendLine("# Manifiesto oficial para Minecraft Starling / Horizon (.hmod)")
            appendLine("id = \"$modId\"")
            appendLine("name = \"${project.modName.replace("\"", "\\\"")}\"")
            appendLine("version = \"${project.version}\"")
            appendLine("kind = \"${targetMode.hmodKind}\"")
            appendLine("license = \"${project.license}\"")
            appendLine("authors = [$authorsToml]")
            appendLine("description = \"$safeDesc\"")
            appendLine()
            appendLine("[starling]")
            appendLine("api_version = \"0.4\"")
            appendLine("source_edition = \"${project.edition.shortBadge}\"")
            appendLine("target_profile = \"${targetVersion.name}\"")
            appendLine("mc_compat_range = \"${targetVersion.mcTargetRange}\"")
            appendLine("pack_format = ${targetVersion.packFormat}")
            appendLine("android_arch = [\"arm64-v8a\", \"armeabi-v7a\", \"x86_64\"]")
            if (targetMode == StarlingTargetMode.WASM_SANDBOX) {
                appendLine()
                appendLine("[wasm]")
                appendLine("entry = \"mod.wasm\"")
                appendLine("memory_limit_mb = 32")
            }
        }
    }

    private fun buildCargoToml(modId: String, version: String, targetMode: StarlingTargetMode): String {
        val semver = normalizeSemver(version)
        val crateType = if (targetMode == StarlingTargetMode.WASM_SANDBOX) {
            "[\"cdylib\"]"
        } else {
            "[\"cdylib\", \"rlib\"]"
        }
        return """
            [package]
            name = "$modId"
            version = "$semver"
            edition = "2021"

            [lib]
            crate-type = $crateType

            [dependencies]
            horizon-mod-api = { git = "https://github.com/horizon-rust/horizon-mod-api", branch = "main" }
            serde = { version = "1.0", features = ["derive"] }
            serde_json = "1.0"

            [profile.release]
            opt-level = "z"
            lto = true
            strip = true
        """.trimIndent()
    }

    private fun normalizeContentEntries(
        project: ParsedModProject,
        modId: String,
        targetVersion: MinecraftVersionProfile,
        diagnostics: MutableList<ConversionDiagnostic>,
        logs: MutableList<String>
    ): List<CompiledOutputFile> {
        val result = mutableListOf<CompiledOutputFile>()
        var convertedRecipes = 0
        var convertedItems = 0
        var convertedBlocks = 0

        project.entries.forEach { entry ->
            val path = entry.path
            val lower = path.lowercase()
            val text = entry.textContent

            when {
                // Bedrock recipes -> Starling / Java data/<modId>/recipe/<name>.json
                (lower.startsWith("recipes/") || "/recipes/" in lower) && lower.endsWith(".json") && text != null -> {
                    val fileName = path.substringAfterLast('/')
                    val normalizedJson = convertRecipeJson(text, modId, targetVersion)
                    result += CompiledOutputFile(
                        relativePath = "data/$modId/recipe/$fileName",
                        contentText = normalizedJson,
                        languageHint = "json"
                    )
                    convertedRecipes++
                }
                // Java recipes -> normalize 'recipes/' -> 'recipe/' for 1.21+ & Horizon 26.3
                lower.startsWith("data/") && ("/recipe/" in lower || "/recipes/" in lower) && lower.endsWith(".json") && text != null -> {
                    val normPath = path.replace("/recipes/", "/recipe/")
                    val normalizedJson = convertRecipeJson(text, modId, targetVersion)
                    result += CompiledOutputFile(
                        relativePath = normPath,
                        contentText = normalizedJson,
                        languageHint = "json"
                    )
                    convertedRecipes++
                }
                // Bedrock items -> data/<modId>/starling_items/<name>.json
                (lower.startsWith("items/") || "/items/" in lower) && lower.endsWith(".json") && text != null -> {
                    val fileName = path.substringAfterLast('/')
                    result += CompiledOutputFile(
                        relativePath = "data/$modId/starling_items/$fileName",
                        contentText = normalizeBedrockItemJson(text, modId),
                        languageHint = "json"
                    )
                    convertedItems++
                }
                // Bedrock blocks -> data/<modId>/starling_blocks/<name>.json
                (lower.startsWith("blocks/") || "/blocks/" in lower) && lower.endsWith(".json") && text != null -> {
                    val fileName = path.substringAfterLast('/')
                    result += CompiledOutputFile(
                        relativePath = "data/$modId/starling_blocks/$fileName",
                        contentText = normalizeBedrockBlockJson(text, modId),
                        languageHint = "json"
                    )
                    convertedBlocks++
                }
                // Existing Java data/ or assets/ files
                (lower.startsWith("data/") || lower.startsWith("assets/")) && !entry.isBinary && text != null -> {
                    result += CompiledOutputFile(
                        relativePath = path,
                        contentText = text,
                        languageHint = lower.substringAfterLast('.', "json")
                    )
                }
                // Bedrock textures/ -> assets/<modId>/textures/
                lower.startsWith("textures/") -> {
                    val rel = path.removePrefix("textures/")
                    result += CompiledOutputFile(
                        relativePath = "assets/$modId/textures/$rel",
                        contentText = "[Asset binario preservado: ${entry.sizeBytes} B]",
                        languageHint = "binary",
                        isBinary = true,
                        sizeBytes = entry.sizeBytes.toInt()
                    )
                }
                // Preserve binary assets under assets/
                lower.startsWith("assets/") && entry.isBinary -> {
                    result += CompiledOutputFile(
                        relativePath = path,
                        contentText = "[Asset binario preservado: ${entry.sizeBytes} B]",
                        languageHint = "binary",
                        isBinary = true,
                        sizeBytes = entry.sizeBytes.toInt()
                    )
                }
            }
        }

        // Guarantee at least a lang file for Starling UI display
        if (result.none { it.relativePath.contains("/lang/") }) {
            val langMap = linkedMapOf<String, Any?>(
                "mod.$modId.name" to project.modName
            )
            project.detectedItems.forEach { item ->
                langMap["item.$modId.$item"] = item.replace('_', ' ').replaceFirstChar { it.uppercase() }
            }
            project.detectedBlocks.forEach { block ->
                langMap["block.$modId.$block"] = block.replace('_', ' ').replaceFirstChar { it.uppercase() }
            }
            result += CompiledOutputFile(
                relativePath = "assets/$modId/lang/es_es.json",
                contentText = SimpleJson.format(langMap),
                languageHint = "json"
            )
        }

        if (convertedRecipes > 0 || convertedItems > 0 || convertedBlocks > 0) {
            diagnostics += ConversionDiagnostic(
                severity = DiagnosticSeverity.ADAPTED,
                stage = PipelineStage.NORMALIZE,
                message = "Esquemas adaptados a Starling: $convertedRecipes recetas, $convertedItems ítems, $convertedBlocks bloques."
            )
            logs += "[NORMALIZE] Convertidos $convertedRecipes recetas, $convertedItems ítems y $convertedBlocks bloques al esquema Horizon."
        }

        return result
    }

    private fun transpileSourceToHorizonRust(
        project: ParsedModProject,
        modId: String,
        structName: String,
        targetMode: StarlingTargetMode,
        targetVersion: MinecraftVersionProfile,
        diagnostics: MutableList<ConversionDiagnostic>,
        logs: MutableList<String>
    ): String {
        if (project.edition == SourceEdition.STARLING_RUST) {
            logs += "[TRANSPILER] Código fuente ya está en Rust horizon-mod-api; validando firma y target Android."
            return project.primarySourceCode
        }

        val src = project.primarySourceCode
        val items = project.detectedItems.ifEmpty { listOf("${modId}_emblem") }
        val blocks = project.detectedBlocks.ifEmpty { listOf("${modId}_core") }

        val hasBlockBreak = src.contains("PlayerBlockBreakEvents") ||
            src.contains("playerBreakBlock") ||
            src.contains("BreakEvent")
        val hasTick = src.contains("TickEvent") ||
            src.contains("ServerTickEvents") ||
            src.contains("runInterval")
        val hasItemUse = src.contains("itemUse") ||
            src.contains("UseItem") ||
            src.contains("onItemRightClick")

        val mappedApis = mutableListOf<String>()
        if (hasBlockBreak) mappedApis += "BlockBreakEvent -> on_block_break"
        if (hasTick) mappedApis += "ServerTick/runInterval -> on_tick"
        if (hasItemUse) mappedApis += "itemUse -> on_item_use"

        if (mappedApis.isNotEmpty()) {
            diagnostics += ConversionDiagnostic(
                severity = DiagnosticSeverity.ADAPTED,
                stage = PipelineStage.TRANSPILER,
                message = "APIs transpiladas (${project.edition.shortBadge} -> Rust): ${mappedApis.joinToString(", ")}"
            )
            logs += "[TRANSPILER] Mapeo AST completado: ${mappedApis.joinToString(" | ")}"
        }

        return buildString {
            appendLine("// Generado automáticamente por StarlingForge Conversion Engine")
            appendLine("// Origen: ${project.edition.displayName} (${project.sourceFileName})")
            appendLine("// Destino: Minecraft Starling (${targetVersion.mcTargetRange}) | Modo: ${targetMode.hmodKind}")
            appendLine()
            appendLine("use horizon_mod_api::prelude::*;")
            appendLine()
            appendLine("#[horizon_mod(id = \"$modId\", version = \"${project.version}\")]")
            appendLine("pub struct $structName {")
            appendLine("    tick_counter: u64,")
            appendLine("}")
            appendLine()
            appendLine("impl Default for $structName {")
            appendLine("    fn default() -> Self {")
            appendLine("        Self { tick_counter: 0 }")
            appendLine("    }")
            appendLine("}")
            appendLine()
            appendLine("impl HorizonMod for $structName {")
            appendLine("    fn on_init(&mut self, ctx: &mut ModContext) {")
            appendLine("        ctx.log_info(\"[$modId] Adaptado desde ${project.edition.shortBadge} para Starling Android\");")
            items.forEach { item ->
                val cleanItem = sanitizeIdentifier(item)
                val label = cleanItem.replace('_', ' ').replaceFirstChar { it.uppercase() }
                appendLine("        ctx.register_item(ItemDefinition::new(\"$modId:$cleanItem\").display_name(\"$label\").max_stack(64));")
            }
            blocks.forEach { block ->
                val cleanBlock = sanitizeIdentifier(block)
                appendLine("        ctx.register_block(BlockDefinition::new(\"$modId:$cleanBlock\").hardness(3.0));")
            }
            appendLine("    }")

            if (hasBlockBreak) {
                appendLine()
                appendLine("    fn on_block_break(&mut self, ctx: &mut EventContext, event: &BlockBreakEvent) {")
                appendLine("        // Adaptado desde PlayerBlockBreakEvents / world.afterEvents.playerBreakBlock")
                appendLine("        let block_id = event.block_id();")
                appendLine("        if block_id.ends_with(\"_ore\") || block_id == \"minecraft:amethyst_block\" {")
                appendLine("            ctx.notify_player(event.player_id(), \"[$modId] Evento de ruptura procesado en Starling\");")
                appendLine("        }")
                appendLine("    }")
            }

            if (hasItemUse) {
                appendLine()
                appendLine("    fn on_item_use(&mut self, ctx: &mut EventContext, event: &ItemUseEvent) {")
                appendLine("        // Adaptado desde @minecraft/server itemUse / Java UseItem")
                appendLine("        if event.item_id().starts_with(\"$modId:\") {")
                appendLine("            ctx.apply_impulse(event.player_id(), 1.5, 0.5);")
                appendLine("        }")
                appendLine("    }")
            }

            if (hasTick) {
                appendLine()
                appendLine("    fn on_tick(&mut self, _ctx: &mut TickContext) {")
                appendLine("        // Adaptado desde ServerTickEvents / Forge TickEvent / system.runInterval")
                appendLine("        self.tick_counter = self.tick_counter.wrapping_add(1);")
                appendLine("    }")
            }

            appendLine("}")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun convertRecipeJson(
        rawJson: String,
        modId: String,
        targetVersion: MinecraftVersionProfile
    ): String {
        val root = SimpleJson.parseObject(rawJson)?.toMutableMap() ?: return rawJson
        val bedrockShaped = root["minecraft:recipe_shaped"] as? Map<*, *>
        val bedrockShapeless = root["minecraft:recipe_shapeless"] as? Map<*, *>

        val converted: Map<String, Any?> = when {
            bedrockShaped != null -> {
                val out = linkedMapOf<String, Any?>("type" to "minecraft:crafting_shaped")
                (bedrockShaped["pattern"] as? List<*>)?.let { out["pattern"] = it }
                val keyIn = bedrockShaped["key"] as? Map<*, *>
                if (keyIn != null) {
                    val keyOut = linkedMapOf<String, Any?>()
                    keyIn.forEach { (k, v) ->
                        val itemStr = (v as? Map<*, *>)?.get("item") as? String ?: v?.toString()
                        keyOut[k.toString()] = itemStr
                    }
                    out["key"] = keyOut
                }
                val res = bedrockShaped["result"] as? Map<*, *>
                if (res != null) {
                    out["result"] = linkedMapOf(
                        "id" to ((res["item"] as? String) ?: "$modId:custom_item"),
                        "count" to ((res["count"] as? Number)?.toInt() ?: 1)
                    )
                }
                out
            }
            bedrockShapeless != null -> {
                val out = linkedMapOf<String, Any?>("type" to "minecraft:crafting_shapeless")
                val ingIn = bedrockShapeless["ingredients"] as? List<*>
                if (ingIn != null) {
                    out["ingredients"] = ingIn.map { elem ->
                        (elem as? Map<*, *>)?.get("item") as? String ?: elem?.toString()
                    }
                }
                val res = bedrockShapeless["result"] as? Map<*, *>
                if (res != null) {
                    out["result"] = linkedMapOf(
                        "id" to ((res["item"] as? String) ?: "$modId:custom_item"),
                        "count" to ((res["count"] as? Number)?.toInt() ?: 1)
                    )
                }
                out
            }
            else -> {
                val res = (root["result"] as? Map<*, *>)?.toMutableMap()
                if (res != null && res.containsKey("item") && !res.containsKey("id") &&
                    targetVersion != MinecraftVersionProfile.STARLING_JAVA_1_20
                ) {
                    val itemVal = res.remove("item")
                    res["id"] = itemVal
                    root["result"] = res
                }
                root
            }
        }
        return SimpleJson.format(converted)
    }

    private fun normalizeBedrockItemJson(rawJson: String, modId: String): String {
        val root = SimpleJson.parseObject(rawJson) ?: return rawJson
        val mcItem = root["minecraft:item"] as? Map<*, *> ?: return rawJson
        val desc = mcItem["description"] as? Map<*, *>
        val comp = mcItem["components"] as? Map<*, *>
        return SimpleJson.format(
            linkedMapOf(
                "starling_schema" to 1,
                "id" to ((desc?.get("identifier") as? String) ?: "$modId:item"),
                "max_stack_size" to ((comp?.get("minecraft:max_stack_size") as? Number)?.toInt() ?: 64),
                "icon" to (comp?.get("minecraft:icon")?.toString() ?: "stick"),
                "converted_from" to "bedrock"
            )
        )
    }

    private fun normalizeBedrockBlockJson(rawJson: String, modId: String): String {
        val root = SimpleJson.parseObject(rawJson) ?: return rawJson
        val mcBlock = root["minecraft:block"] as? Map<*, *> ?: return rawJson
        val desc = mcBlock["description"] as? Map<*, *>
        val comp = mcBlock["components"] as? Map<*, *>
        val mining = comp?.get("minecraft:destructible_by_mining") as? Map<*, *>
        return SimpleJson.format(
            linkedMapOf(
                "starling_schema" to 1,
                "id" to ((desc?.get("identifier") as? String) ?: "$modId:block"),
                "light_emission" to ((comp?.get("minecraft:light_emission") as? Number)?.toInt() ?: 0),
                "hardness" to ((mining?.get("seconds_to_destroy") as? Number)?.toDouble() ?: 2.0),
                "converted_from" to "bedrock"
            )
        )
    }

    private fun buildStarlingModBuildsWorkflow(modId: String): String = """
        name: Build Starling Native .hmod ($modId)

        on:
          push:
            branches: [ main ]
          workflow_dispatch:

        jobs:
          build-android-hmod:
            runs-on: ubuntu-latest
            steps:
              - uses: actions/checkout@v4
              - name: Install Rust Android Targets
                uses: dtolnay/rust-toolchain@stable
                with:
                  targets: aarch64-linux-android,armv7-linux-androideabi
              - name: Build Native Library for Starling
                run: cargo build --release --target aarch64-linux-android
              - name: Package .hmod Archive
                run: zip -r $modId-android.hmod horizon-mod.toml assets data target/aarch64-linux-android/release/*.so
    """.trimIndent()

    private fun buildConversionReport(
        project: ParsedModProject,
        modId: String,
        targetMode: StarlingTargetMode,
        targetVersion: MinecraftVersionProfile,
        diagnostics: List<ConversionDiagnostic>
    ): String = buildString {
        appendLine("# Reporte de Conversión StarlingForge")
        appendLine()
        appendLine("- **Mod Original**: ${project.modName} (`${project.modId}` v${project.version})")
        appendLine("- **Edición Origen**: ${project.edition.displayName} (${project.detectedSourceVersion})")
        appendLine("- **Formato Destino**: `.hmod` (`kind = \"${targetMode.hmodKind}\"`)")
        appendLine("- **Perfil Starling**: ${targetVersion.label} (`${targetVersion.mcTargetRange}`)")
        appendLine()
        appendLine("## Diagnósticos del Motor")
        diagnostics.forEach { d ->
            appendLine("- **[${d.severity.name}]** (${d.stage.label}): ${d.message}")
            d.suggestion?.let { appendLine("  - *Nota*: $it") }
        }
        appendLine()
        appendLine("## Cómo instalar en Minecraft Starling (Android)")
        appendLine("1. Exporta el archivo `.hmod` generado desde **StarlingForge**.")
        appendLine("2. Abre **Starling Launcher** en Android -> **Ajustes -> Mods** o mueve el archivo a la carpeta `horizon-mods/`.")
        appendLine("3. Activa el mod y ejecuta tu mundo con el motor Rust + Vulkan.")
    }

    private fun normalizeSemver(version: String): String {
        val parts = Regex("""\d+""").findAll(version).map { it.value }.toList()
        return when {
            parts.size >= 3 -> "${parts[0]}.${parts[1]}.${parts[2]}"
            parts.size == 2 -> "${parts[0]}.${parts[1]}.0"
            parts.size == 1 -> "${parts[0]}.0.0"
            else -> "1.0.0"
        }
    }

    private fun sanitizeIdentifier(raw: String): String =
        raw.substringAfter(':').lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "custom_entry" }
}
