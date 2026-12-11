package com.example.model

enum class SourceEdition(
    val displayName: String,
    val shortBadge: String,
    val platformLabel: String
) {
    JAVA_FABRIC("Java Fabric / Quilt", "FABRIC", "Java Edition"),
    JAVA_FORGE("Java Forge", "FORGE", "Java Edition"),
    JAVA_NEOFORGE("Java NeoForge", "NEOFORGE", "Java Edition"),
    BEDROCK_ADDON("Bedrock Behavior + Resource", "BEDROCK", "Bedrock Android"),
    BEDROCK_SCRIPT("Bedrock Script API (@minecraft/server)", "MC-SCRIPT", "Bedrock Android"),
    STARLING_RUST("Starling / Horizon Rust (mod_api)", "HORIZON", "Starling Native"),
    UNIVERSAL_DATAPACK("Universal Data / Resource Pack", "DATAPACK", "Multi-Edición")
}

enum class StarlingTargetMode(
    val hmodKind: String,
    val title: String,
    val subtitle: String,
    val requiresToolchainNote: String
) {
    CONTENT_PACK(
        hmodKind = "content",
        title = "Content Pack (.hmod)",
        subtitle = "Datos, bloques, ítems, recetas y texturas normalizadas. Funciona al instante en cualquier Starling Android.",
        requiresToolchainNote = "Carga directa en Starling sin compilación externa."
    ),
    WASM_SANDBOX(
        hmodKind = "mod",
        title = "WebAssembly Sandbox (mod.wasm)",
        subtitle = "Transpila lógica Java/Bedrock a Rust + genera binario mod.wasm aislado con hooks de eventos.",
        requiresToolchainNote = "Incluye mod.wasm + fuentes Rust de respaldo."
    ),
    NATIVE_RUST(
        hmodKind = "native-mod",
        title = "Native Mod (horizon-mod-api)",
        subtitle = "Genera crate Cargo completo con horizon-mod.toml, src/lib.rs y workflow starling-client/mod-builds.",
        requiresToolchainNote = "Compilable vía Cargo o GitHub Actions mod-builds."
    )
}

enum class MinecraftVersionProfile(
    val label: String,
    val packFormat: Int,
    val mcTargetRange: String,
    val compatibilityNote: String
) {
    UNIVERSAL_ANDROID_COMPAT(
        label = "Universal Android (Todas las versiones)",
        packFormat = 48,
        mcTargetRange = "1.16.5 - 1.21.5 / Horizon 26.3",
        compatibilityNote = "Aplica normalización multi-versión para Java, Bedrock y cualquier build de Starling."
    ),
    STARLING_LATEST_26_3(
        label = "Starling Actual (Horizon 26.3 / Java 1.21.4+)",
        packFormat = 61,
        mcTargetRange = "26.3 / 1.21.4+",
        compatibilityNote = "Esquema moderno de componentes de ítem, recetas y API horizon-mod-api v0.4."
    ),
    STARLING_JAVA_1_20(
        label = "Starling / Java 1.20.x Legacy Bridge",
        packFormat = 26,
        mcTargetRange = "1.20.1 - 1.20.6",
        compatibilityNote = "Convierte identificadores 'item' antiguos y tags pre-1.21 al formato Starling."
    ),
    BEDROCK_TO_STARLING_1_21(
        label = "Bedrock 1.19 - 1.21+ -> Starling",
        packFormat = 48,
        mcTargetRange = "Bedrock 1.19 - 1.21.60",
        compatibilityNote = "Mapea format_version, minecraft:icon, recipes y @minecraft/server a Horizon."
    )
}

enum class DiagnosticSeverity {
    INFO,
    ADAPTED,
    WARNING,
    ERROR
}

enum class PipelineStage(val label: String) {
    PARSE("Análisis de Mod"),
    NORMALIZE("Normalización Multi-Versión"),
    TRANSPILER("Transpilador AST -> Rust/WASM"),
    PACKAGER("Empaquetado .hmod")
}

data class ConversionDiagnostic(
    val severity: DiagnosticSeverity,
    val stage: PipelineStage,
    val message: String,
    val suggestion: String? = null
)

data class ParsedAssetEntry(
    val path: String,
    val sizeBytes: Long,
    val isBinary: Boolean,
    val textContent: String? = null,
    val rawBytes: ByteArray? = null
)

data class ParsedModProject(
    val modId: String,
    val modName: String,
    val version: String,
    val authors: List<String>,
    val description: String,
    val license: String,
    val edition: SourceEdition,
    val loaderVersion: String,
    val detectedSourceVersion: String,
    val detectedBlocks: List<String>,
    val detectedItems: List<String>,
    val detectedRecipes: List<String>,
    val detectedEntities: List<String>,
    val detectedHooks: List<String>,
    val bytecodeClassCount: Int,
    val mixinConfigs: List<String>,
    val primarySourceCode: String,
    val primaryManifestText: String,
    val sourceFileName: String,
    val entries: List<ParsedAssetEntry>,
    val sourceUriString: String? = null
)

data class CompiledOutputFile(
    val relativePath: String,
    val contentText: String,
    val languageHint: String,
    val isBinary: Boolean = false,
    val sizeBytes: Int = contentText.toByteArray().size
)

data class CompilationPipelineResult(
    val projectId: String,
    val modId: String,
    val modName: String,
    val modVersion: String,
    val sourceEdition: SourceEdition,
    val targetMode: StarlingTargetMode,
    val targetVersion: MinecraftVersionProfile,
    val outputHmodPath: String,
    val outputFileName: String,
    val outputSizeBytes: Long,
    val sha256Hex: String,
    val generatedFiles: List<CompiledOutputFile>,
    val diagnostics: List<ConversionDiagnostic>,
    val buildLogs: List<String>,
    val timestampMillis: Long
)

data class DefaultModTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val edition: SourceEdition,
    val modId: String,
    val modName: String,
    val version: String,
    val author: String,
    val description: String,
    val sourceFileName: String,
    val primarySourceCode: String,
    val primaryManifestText: String,
    val extraSampleFiles: Map<String, String>
)

data class StarlingDocSection(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val details: List<String>,
    val codeExampleTitle: String? = null,
    val codeExample: String? = null
)
