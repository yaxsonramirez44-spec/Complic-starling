package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.DefaultTemplatesRepository
import com.example.model.DefaultModTemplate
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CodeStudioScreen(
    uiState: ForgeUiState,
    onSelectTemplate: (DefaultModTemplate) -> Unit,
    onUpdateSourceCode: (String) -> Unit,
    onUpdateGeneratedFile: (String, String) -> Unit,
    onCompileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeEditorTab by rememberSaveable { mutableIntStateOf(0) } // 0: Origen, 1: horizon-mod.toml, 2: src/lib.rs

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Estudio de Código Fuente y Transpilación",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Edita los códigos fuente predeterminados o de tu mod importado, ajusta el manifiesto horizon-mod.toml y recompila directo a .hmod.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Preset selector chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DefaultTemplatesRepository.templates.forEach { tpl ->
                    FilterChip(
                        selected = uiState.activeTemplateId == tpl.id,
                        onClick = { onSelectTemplate(tpl) },
                        label = { Text(tpl.edition.shortBadge + ": " + tpl.modName) },
                        modifier = Modifier.testTag("studio_tpl_${tpl.id}")
                    )
                }
            }
        }

        // Editor switcher tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "Código Origen (${uiState.activeProject.sourceFileName.substringAfterLast('/')})",
                    "horizon-mod.toml",
                    "src/lib.rs (Rust Starling)"
                )
                tabs.forEachIndexed { index, label ->
                    FilterChip(
                        selected = activeEditorTab == index,
                        onClick = { activeEditorTab = index },
                        leadingIcon = {
                            Icon(
                                imageVector = if (index == 0) Icons.Rounded.Code else Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("editor_tab_$index")
                    )
                }
            }
        }

        // Active Editor Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val (fieldLabel, currentValue, onValueChanged) = when (activeEditorTab) {
                        0 -> Triple(
                            "Código Fuente Original (${uiState.activeProject.edition.displayName})",
                            uiState.editableSourceCode,
                            onUpdateSourceCode
                        )
                        1 -> Triple(
                            "Manifiesto Starling / Horizon (horizon-mod.toml)",
                            uiState.editableHorizonManifest
                        ) { v: String -> onUpdateGeneratedFile("horizon-mod.toml", v) }
                        else -> Triple(
                            "Código Rust Transpilado (horizon-mod-api)",
                            uiState.editableRustOutput
                        ) { v: String -> onUpdateGeneratedFile("src/lib.rs", v) }
                    }

                    Text(
                        text = fieldLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = onValueChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 260.dp)
                            .testTag("code_editor_input"),
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Button(
                        onClick = onCompileClick,
                        enabled = !uiState.isCompiling,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("studio_recompile_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = stringResource(R.string.cd_compile_mod),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Recompilar Código Editado a .hmod")
                    }
                }
            }
        }

        // Side-by-side live Rust preview when viewing source
        if (activeEditorTab == 0 && uiState.editableRustOutput.isNotBlank()) {
            item {
                MonoCodeViewer(
                    title = "Vista Previa Transpilada -> src/lib.rs (horizon-mod-api)",
                    code = uiState.editableRustOutput
                )
            }
        }
    }
}
