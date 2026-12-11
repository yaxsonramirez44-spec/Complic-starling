package com.example.data

import com.example.model.CompilationPipelineResult
import kotlinx.coroutines.flow.Flow
import java.io.File

class BuildHistoryRepository(private val dao: CompiledBuildDao) {

    val allBuilds: Flow<List<CompiledBuildEntity>> = dao.getAllBuilds()

    suspend fun saveResult(result: CompilationPipelineResult) {
        val warningCount = result.diagnostics.count {
            it.severity.name == "WARNING" || it.severity.name == "ERROR"
        }
        dao.insertBuild(
            CompiledBuildEntity(
                id = result.projectId,
                modId = result.modId,
                modName = result.modName,
                modVersion = result.modVersion,
                sourceEditionName = result.sourceEdition.name,
                targetModeName = result.targetMode.name,
                targetVersionName = result.targetVersion.name,
                outputHmodPath = result.outputHmodPath,
                outputFileName = result.outputFileName,
                outputSizeBytes = result.outputSizeBytes,
                sha256Hex = result.sha256Hex,
                fileCount = result.generatedFiles.size,
                warningCount = warningCount,
                timestampMillis = result.timestampMillis
            )
        )
    }

    suspend fun deleteBuild(build: CompiledBuildEntity) {
        runCatching { File(build.outputHmodPath).delete() }
        dao.deleteBuildById(build.id)
    }
}
