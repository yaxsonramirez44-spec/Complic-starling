package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BuildHistoryRepository
import com.example.data.CompiledBuildEntity
import com.example.data.StarlingDatabase
import com.example.engine.DefaultTemplatesRepository
import com.example.engine.HmodPackager
import com.example.engine.ModArchiveParser
import com.example.engine.SourceTranspiler
import com.example.model.CompilationPipelineResult
import com.example.model.DefaultModTemplate
import com.example.model.MinecraftVersionProfile
import com.example.model.ParsedModProject
import com.example.model.PipelineStage
import com.example.model.StarlingTargetMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ForgeUiState(
    val activeTemplateId: String = DefaultTemplatesRepository.templates.first().id,
    val activeProject: ParsedModProject = ModArchiveParser.fromTemplate(DefaultTemplatesRepository.templates.first()),
    val editableSourceCode: String = DefaultTemplatesRepository.templates.first().primarySourceCode,
    val editableHorizonManifest: String = "",
    val editableRustOutput: String = "",
    val selectedTargetMode: StarlingTargetMode = StarlingTargetMode.WASM_SANDBOX,
    val selectedVersionProfile: MinecraftVersionProfile = MinecraftVersionProfile.UNIVERSAL_ANDROID_COMPAT,
    val isCompiling: Boolean = false,
    val currentStage: PipelineStage? = null,
    val lastCompilationResult: CompilationPipelineResult? = null,
    val selectedOutputFilePath: String = "horizon-mod.toml",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = StarlingDatabase.getInstance(application)
    private val buildRepository = BuildHistoryRepository(database.compiledBuildDao())

    private val _uiState = MutableStateFlow(ForgeUiState())
    val uiState: StateFlow<ForgeUiState> = _uiState.asStateFlow()

    val savedBuilds: StateFlow<List<CompiledBuildEntity>> = buildRepository.allBuilds
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        refreshPreviewTranspilation()
    }

    fun loadTemplate(template: DefaultModTemplate) {
        val project = ModArchiveParser.fromTemplate(template)
        _uiState.update {
            it.copy(
                activeTemplateId = template.id,
                activeProject = project,
                editableSourceCode = project.primarySourceCode,
                editableHorizonManifest = "",
                editableRustOutput = "",
                lastCompilationResult = null,
                statusMessage = "Plantilla '${template.modName}' cargada en el motor.",
                errorMessage = null
            )
        }
        refreshPreviewTranspilation()
    }

    fun importModFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCompiling = true, currentStage = PipelineStage.PARSE, errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    ModArchiveParser.parseFromUri(getApplication(), uri)
                }
            }.onSuccess { parsed ->
                _uiState.update {
                    it.copy(
                        activeTemplateId = "custom_imported",
                        activeProject = parsed,
                        editableSourceCode = parsed.primarySourceCode,
                        editableHorizonManifest = "",
                        editableRustOutput = "",
                        isCompiling = false,
                        currentStage = null,
                        lastCompilationResult = null,
                        statusMessage = "Importado '${parsed.modName}' (${parsed.entries.size} archivos detectados)."
                    )
                }
                refreshPreviewTranspilation()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCompiling = false,
                        currentStage = null,
                        errorMessage = "Error al analizar el mod: ${err.localizedMessage ?: "archivo inválido"}"
                    )
                }
            }
        }
    }

    fun selectTargetMode(mode: StarlingTargetMode) {
        _uiState.update { it.copy(selectedTargetMode = mode, editableHorizonManifest = "", editableRustOutput = "") }
        refreshPreviewTranspilation()
    }

    fun selectVersionProfile(profile: MinecraftVersionProfile) {
        _uiState.update { it.copy(selectedVersionProfile = profile, editableHorizonManifest = "", editableRustOutput = "") }
        refreshPreviewTranspilation()
    }

    fun updateEditableSourceCode(newCode: String) {
        val updatedProject = _uiState.value.activeProject.copy(primarySourceCode = newCode)
        _uiState.update {
            it.copy(
                activeProject = updatedProject,
                editableSourceCode = newCode,
                editableRustOutput = ""
            )
        }
        refreshPreviewTranspilation()
    }

    fun updateEditableGeneratedFile(path: String, newText: String) {
        _uiState.update { state ->
            when (path) {
                "horizon-mod.toml" -> state.copy(editableHorizonManifest = newText)
                "src/lib.rs" -> state.copy(editableRustOutput = newText)
                else -> state
            }
        }
    }

    fun selectOutputFile(path: String) {
        _uiState.update { it.copy(selectedOutputFilePath = path) }
    }

    fun compileToHmod() {
        val current = _uiState.value
        if (current.isCompiling) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCompiling = true, errorMessage = null, statusMessage = null) }

            for (stage in PipelineStage.entries) {
                _uiState.update { it.copy(currentStage = stage) }
                delay(180)
            }

            runCatching {
                withContext(Dispatchers.IO) {
                    val result = HmodPackager.compileAndPackage(
                        context = getApplication(),
                        project = current.activeProject.copy(primarySourceCode = current.editableSourceCode),
                        targetMode = current.selectedTargetMode,
                        targetVersion = current.selectedVersionProfile,
                        editedManifestOverride = current.editableHorizonManifest.takeIf { it.isNotBlank() },
                        editedRustOverride = current.editableRustOutput.takeIf { it.isNotBlank() }
                    )
                    buildRepository.saveResult(result)
                    result
                }
            }.onSuccess { result ->
                val defaultPreview = result.generatedFiles.firstOrNull { it.relativePath == "src/lib.rs" }?.relativePath
                    ?: result.generatedFiles.firstOrNull()?.relativePath
                    ?: "horizon-mod.toml"
                _uiState.update {
                    it.copy(
                        isCompiling = false,
                        currentStage = null,
                        lastCompilationResult = result,
                        selectedOutputFilePath = defaultPreview,
                        statusMessage = "Compilado con éxito: ${result.outputFileName}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCompiling = false,
                        currentStage = null,
                        errorMessage = "Fallo en compilación .hmod: ${err.localizedMessage ?: "error desconocido"}"
                    )
                }
            }
        }
    }

    fun exportBuildToUri(sourcePath: String, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                HmodPackager.exportToUri(getApplication(), sourcePath, destinationUri)
            }
            _uiState.update {
                if (ok) it.copy(statusMessage = "Paquete .hmod exportado correctamente.")
                else it.copy(errorMessage = "No se pudo escribir el archivo .hmod en el destino.")
            }
        }
    }

    fun deleteSavedBuild(build: CompiledBuildEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            buildRepository.deleteBuild(build)
        }
    }

    fun clearStatusMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun refreshPreviewTranspilation() {
        val state = _uiState.value
        val previewBundle = SourceTranspiler.transpile(
            project = state.activeProject.copy(primarySourceCode = state.editableSourceCode),
            targetMode = state.selectedTargetMode,
            targetVersion = state.selectedVersionProfile,
            editedManifestOverride = state.editableHorizonManifest.takeIf { it.isNotBlank() },
            editedRustOverride = state.editableRustOutput.takeIf { it.isNotBlank() }
        )
        val manifestText = previewBundle.generatedFiles.firstOrNull { it.relativePath == "horizon-mod.toml" }?.contentText.orEmpty()
        val rustText = previewBundle.generatedFiles.firstOrNull { it.relativePath == "src/lib.rs" }?.contentText.orEmpty()
        _uiState.update {
            it.copy(
                editableHorizonManifest = it.editableHorizonManifest.ifBlank { manifestText },
                editableRustOutput = it.editableRustOutput.ifBlank { rustText }
            )
        }
    }
}
