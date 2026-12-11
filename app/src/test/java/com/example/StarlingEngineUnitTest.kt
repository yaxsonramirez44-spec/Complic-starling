package com.example

import com.example.engine.DefaultTemplatesRepository
import com.example.engine.HmodPackager
import com.example.engine.ModArchiveParser
import com.example.engine.SourceTranspiler
import com.example.engine.WasmSynthesizer
import com.example.model.MinecraftVersionProfile
import com.example.model.SourceEdition
import com.example.model.StarlingTargetMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class StarlingEngineUnitTest {

    @Test
    fun `parse synthetic java fabric jar detects mod metadata and normalizes recipe`() {
        val jarBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("fabric.mod.json"))
                zos.write(
                    """
                    {
                      "schemaVersion": 1,
                      "id": "ruby_tools",
                      "version": "1.2.3",
                      "name": "Ruby Tools",
                      "authors": ["TestDev"],
                      "depends": { "minecraft": "1.20.4" }
                    }
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("data/ruby_tools/recipes/ruby_pick.json"))
                zos.write(
                    """
                    {
                      "type": "minecraft:crafting_shaped",
                      "pattern": ["RRR", " S ", " S "],
                      "key": { "R": { "item": "minecraft:diamond" }, "S": { "item": "minecraft:stick" } },
                      "result": { "item": "ruby_tools:ruby_pick", "count": 1 }
                    }
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val parsed = ModArchiveParser.parseFromBytes("ruby_tools.jar", jarBytes)
        assertEquals("ruby_tools", parsed.modId)
        assertEquals("Ruby Tools", parsed.modName)
        assertEquals(SourceEdition.JAVA_FABRIC, parsed.edition)
        assertTrue(parsed.detectedRecipes.contains("ruby_pick"))

        val bundle = SourceTranspiler.transpile(
            project = parsed,
            targetMode = StarlingTargetMode.NATIVE_RUST,
            targetVersion = MinecraftVersionProfile.STARLING_LATEST_26_3
        )
        val recipe = bundle.generatedFiles.first { it.relativePath == "data/ruby_tools/recipe/ruby_pick.json" }
        assertTrue(
            "1.20 result.item should normalize to result.id for 26.3",
            recipe.contentText.contains("\"id\": \"ruby_tools:ruby_pick\"")
        )
        assertTrue(bundle.generatedFiles.any { it.relativePath == ".github/workflows/build-starling-hmod.yml" })
    }

    @Test
    fun `transpile java fabric template to rust horizon mod api`() {
        val tpl = DefaultTemplatesRepository.templates.first { it.id == "tpl_java_fabric_veinminer" }
        val project = ModArchiveParser.fromTemplate(tpl)
        val bundle = SourceTranspiler.transpile(
            project = project,
            targetMode = StarlingTargetMode.NATIVE_RUST,
            targetVersion = MinecraftVersionProfile.UNIVERSAL_ANDROID_COMPAT
        )

        val rustFile = bundle.generatedFiles.first { it.relativePath == "src/lib.rs" }
        assertTrue(rustFile.contentText.contains("use horizon_mod_api::prelude::*;"))
        assertTrue(rustFile.contentText.contains("fn on_block_break"))
        assertTrue(rustFile.contentText.contains("fn on_tick"))
    }

    @Test
    fun `compile bedrock script template to valid hmod zip with wasm binary`() {
        val tpl = DefaultTemplatesRepository.templates.first { it.id == "tpl_bedrock_script_dash" }
        val project = ModArchiveParser.fromTemplate(tpl)
        val bundle = SourceTranspiler.transpile(
            project = project,
            targetMode = StarlingTargetMode.WASM_SANDBOX,
            targetVersion = MinecraftVersionProfile.BEDROCK_TO_STARLING_1_21
        )
        val hmodBytes = HmodPackager.buildHmodArchiveBytes(project, project.modId, bundle.generatedFiles)
        assertTrue(hmodBytes.size > 200)

        val entryMap = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(hmodBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryMap[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals("starling_dash_add_on", project.modId)
        assertTrue(entryMap.containsKey("horizon-mod.toml"))
        assertTrue(entryMap.containsKey("src/lib.rs"))
        assertTrue(entryMap.containsKey("mod.wasm"))
        assertTrue(entryMap.containsKey("data/${project.modId}/recipe/wind_feather_recipe.json"))
        assertTrue(entryMap.containsKey("data/${project.modId}/starling_items/wind_feather.json"))
        assertTrue(entryMap.containsKey("data/${project.modId}/starling_blocks/starling_beacon.json"))

        val wasm = entryMap.getValue("mod.wasm")
        assertEquals(0x00.toByte(), wasm[0])
        assertEquals('a'.code.toByte(), wasm[1])
        assertEquals('s'.code.toByte(), wasm[2])
        assertEquals('m'.code.toByte(), wasm[3])
    }

    @Test
    fun `wasm synthesizer emits valid magic header`() {
        val wasm = WasmSynthesizer.synthesizeStarlingWasmModule(
            hasTick = true,
            hasBlockBreak = true,
            hasItemUse = false
        )
        assertTrue(wasm.size > 20)
        assertEquals(0x00.toByte(), wasm[0])
        assertEquals('a'.code.toByte(), wasm[1])
        assertEquals('s'.code.toByte(), wasm[2])
        assertEquals('m'.code.toByte(), wasm[3])
    }
}
