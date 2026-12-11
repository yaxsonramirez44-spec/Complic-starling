package com.example.engine

import com.example.model.StarlingDocSection

object StarlingDocsRepository {

    val sections: List<StarlingDocSection> = listOf(
        StarlingDocSection(
            id = "arch_overview",
            title = "¿Qué es Minecraft Starling (Horizon Android)?",
            badge = "RUST + VULKAN",
            summary = "Starling (github.com/starling-client/starling, antes Horizon Android) es un cliente nativo de código abierto para Android que reimplementa Minecraft: Java Edition completamente en Rust usando Vulkan, sin necesidad de JVM ni PojavLauncher.",
            details = listOf(
                "Motor nativo ARM64 en Rust con renderizado Vulkan de alto rendimiento incluso con shaders Java (BSL, Complementary, Photon).",
                "A diferencia de PojavLauncher (que ejecuta bytecode JVM .jar mediante wrappers), Starling no ejecuta archivos .jar ni .mcaddon de Bedrock de forma directa.",
                "Todos los mods de Starling utilizan el formato unificado .hmod (un archivo ZIP estructurado con manifiesto horizon-mod.toml)."
            )
        ),
        StarlingDocSection(
            id = "hmod_format",
            title = "Anatomía del formato .hmod (3 Tipos de Mods)",
            badge = "FORMATO .HMOD",
            summary = "Todo paquete .hmod es un archivo ZIP que contiene horizon-mod.toml en la raíz y se clasifica en tres categorías según el campo 'kind'.",
            details = listOf(
                "1. Content Pack (kind = \"content\"): Solo datos JSON y assets (bloques, ítems, recetas, loot tables, texturas, idiomas). Se carga al instante en cualquier versión de Starling Android.",
                "2. WebAssembly Mod (kind = \"mod\"): Código compilado a mod.wasm usando horizon-mod-api. Se ejecuta en un sandbox seguro con límites estrictos de memoria sin recompilar en el teléfono.",
                "3. Native Mod (kind = \"native-mod\"): Código fuente Rust completo (Cargo.toml + src/lib.rs) contra horizon-mod-api. En Android se compila mediante el servidor/CI starling-client/mod-builds para ARM64."
            ),
            codeExampleTitle = "horizon-mod.toml (Esquema Estándar)",
            codeExample = """
                id = "emerald_veinminer"
                name = "Emerald VeinMiner"
                version = "1.4.0"
                kind = "native-mod" # "content" | "mod" (wasm) | "native-mod"
                license = "MIT"
                authors = ["StarlingForge"]

                [starling]
                api_version = "0.4"
                android_arch = ["arm64-v8a"]
            """.trimIndent()
        ),
        StarlingDocSection(
            id = "api_mapping",
            title = "Mapeo de APIs: Java / Bedrock -> Starling",
            badge = "TRANSPILACIÓN",
            summary = "StarlingForge traduce las APIs más comunes de Fabric, Forge/NeoForge y Bedrock (@minecraft/server) hacia la interfaz mod_api (horizon-mod-api) y esquemas data/ de Horizon.",
            details = listOf(
                "Fabric ModInitializer / Forge @Mod -> impl HorizonMod { fn on_init(&mut self, ctx: &mut ModContext) }",
                "Fabric PlayerBlockBreakEvents / Bedrock playerBreakBlock -> fn on_block_break(&mut self, ctx, event)",
                "Fabric ServerTickEvents / Bedrock system.runInterval -> fn on_tick(&mut self, ctx)",
                "Recetas Bedrock (minecraft:recipe_shaped) y Java 1.20 ('result.item') -> Esquema Horizon 26.3 / 1.21 ('data/<id>/recipe/*.json' con 'result.id').",
                "Texturas Bedrock (textures/...) -> assets/<id>/textures/ y traducciones en assets/<id>/lang/."
            ),
            codeExampleTitle = "Rust horizon-mod-api (mod_api)",
            codeExample = """
                use horizon_mod_api::prelude::*;

                #[horizon_mod(id = "mi_mod", version = "1.0.0")]
                pub struct MiMod;

                impl HorizonMod for MiMod {
                    fn on_init(&mut self, ctx: &mut ModContext) {
                        ctx.register_item(ItemDefinition::new("mi_mod:gema").max_stack(64));
                    }
                    fn on_block_break(&mut self, ctx: &mut EventContext, ev: &BlockBreakEvent) {
                        ctx.notify_player(ev.player_id(), "Bloque roto en Starling");
                    }
                }
            """.trimIndent()
        ),
        StarlingDocSection(
            id = "android_install",
            title = "Instalación en Starling para Android",
            badge = "GUÍA ANDROID",
            summary = "Una vez que StarlingForge exporta tu archivo .hmod, puedes instalarlo en cualquier versión de Starling Android sin PC.",
            details = listOf(
                "1. Usa el botón 'Exportar .hmod' y guarda el paquete en la carpeta 'horizon-mods/' o en Descargas.",
                "2. Abre Starling en tu dispositivo Android y entra a Ajustes -> Mods (o el gestor de paquetes integrado).",
                "3. Selecciona el archivo .hmod importado. Si compilaste en modo 'Content Pack' o 'WebAssembly (mod.wasm)', funcionará de inmediato sin dependencias.",
                "4. Si compilaste un 'Native Mod (Rust)', sube el proyecto generado a un repo con el workflow incluido (.github/workflows/build-starling-hmod.yml) compatible con starling-client/mod-builds para generar el binario .so ARM64."
            )
        )
    )
}
