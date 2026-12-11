package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.DefaultTemplatesRepository
import com.example.engine.HmodPackager
import com.example.engine.ModArchiveParser
import com.example.model.MinecraftVersionProfile
import com.example.model.StarlingTargetMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("StarlingForge", appName)
    }

    @Test
    fun `compile bedrock template to valid hmod archive with wasm and manifest`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bedrockTemplate = DefaultTemplatesRepository.templates.first {
            it.id == "tpl_bedrock_script_dash"
        }
        val project = ModArchiveParser.fromTemplate(bedrockTemplate)

        val result = HmodPackager.compileAndPackage(
            context = context,
            project = project,
            targetMode = StarlingTargetMode.WASM_SANDBOX,
            targetVersion = MinecraftVersionProfile.UNIVERSAL_ANDROID_COMPAT
        )

        val outFile = File(result.outputHmodPath)
        assertTrue("Expected .hmod file to exist", outFile.exists())
        assertTrue("Expected non-empty .hmod file", outFile.length() > 100)

        ZipFile(outFile).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("horizon-mod.toml"))
            assertTrue(names.contains("src/lib.rs"))
            assertTrue(names.contains("Cargo.toml"))
            assertTrue(names.contains("mod.wasm"))
            assertTrue(names.contains("data/starling_dash/recipe/wind_feather_recipe.json"))

            val wasmBytes = zip.getInputStream(zip.getEntry("mod.wasm")).readBytes()
            assertEquals(0x00.toByte(), wasmBytes[0])
            assertEquals(0x61.toByte(), wasmBytes[1])
            assertEquals(0x73.toByte(), wasmBytes[2])
            assertEquals(0x6D.toByte(), wasmBytes[3])
        }
    }
}
