package com.example.engine

import com.example.model.DefaultModTemplate
import com.example.model.SourceEdition

object DefaultTemplatesRepository {

    val templates: List<DefaultModTemplate> = listOf(
        DefaultModTemplate(
            id = "tpl_java_fabric_veinminer",
            title = "Java Fabric 1.21 — Emerald VeinMiner",
            subtitle = "ModInitializer + PlayerBlockBreakEvents + bloque/receta",
            edition = SourceEdition.JAVA_FABRIC,
            modId = "emerald_veinminer",
            modName = "Emerald VeinMiner",
            version = "1.4.0",
            author = "StarlingForge Templates",
            description = "Minería en cadena para menas y pico de esmeralda adaptado desde Fabric API.",
            sourceFileName = "EmeraldVeinMinerMod.java",
            primaryManifestText = """
                {
                  "schemaVersion": 1,
                  "id": "emerald_veinminer",
                  "version": "1.4.0",
                  "name": "Emerald VeinMiner",
                  "description": "Chain-mine matching ore blocks with a custom emerald pickaxe.",
                  "authors": ["StarlingForge Templates"],
                  "license": "MIT",
                  "environment": "*",
                  "entrypoints": {
                    "main": ["com.example.veinminer.EmeraldVeinMinerMod"]
                  },
                  "depends": {
                    "fabricloader": ">=0.16.0",
                    "minecraft": "~1.21",
                    "java": ">=21"
                  }
                }
            """.trimIndent(),
            primarySourceCode = """
                package com.example.veinminer;

                import net.fabricmc.api.ModInitializer;
                import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
                import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
                import net.minecraft.block.Block;
                import net.minecraft.item.Item;
                import net.minecraft.registry.Registries;
                import net.minecraft.registry.Registry;
                import net.minecraft.util.Identifier;

                public class EmeraldVeinMinerMod implements ModInitializer {
                    public static final String MOD_ID = "emerald_veinminer";

                    public static final Item EMERALD_PICK = Registry.register(
                        Registries.ITEM,
                        Identifier.of(MOD_ID, "emerald_pickaxe"),
                        new Item(new Item.Settings().maxCount(1))
                    );

                    public static final Block COMPACT_EMERALD = Registry.register(
                        Registries.BLOCK,
                        Identifier.of(MOD_ID, "compact_emerald_ore"),
                        new Block(Block.Settings.create().strength(3.5f))
                    );

                    @Override
                    public void onInitialize() {
                        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
                            if (!world.isClient() && player.isSneaking()) {
                                // Recursively break up to 16 adjacent ore blocks
                                veinMineAdjacent(world, pos, state.getBlock(), 16);
                            }
                        });

                        ServerTickEvents.END_SERVER_TICK.register(server -> {
                            // Cooldown tick maintenance
                        });
                    }
                }
            """.trimIndent(),
            extraSampleFiles = mapOf(
                "data/emerald_veinminer/recipe/emerald_pickaxe.json" to """
                    {
                      "type": "minecraft:crafting_shaped",
                      "pattern": ["EEE", " S ", " S "],
                      "key": {
                        "E": "minecraft:emerald",
                        "S": "minecraft:stick"
                      },
                      "result": {
                        "id": "emerald_veinminer:emerald_pickaxe",
                        "count": 1
                      }
                    }
                """.trimIndent(),
                "assets/emerald_veinminer/lang/en_us.json" to """
                    {
                      "item.emerald_veinminer.emerald_pickaxe": "Emerald Vein Pickaxe",
                      "block.emerald_veinminer.compact_emerald_ore": "Compact Emerald Ore"
                    }
                """.trimIndent()
            )
        ),
        DefaultModTemplate(
            id = "tpl_java_forge_copper",
            title = "Java Forge / NeoForge 1.20.1 — Copper Automaton",
            subtitle = "@Mod + DeferredRegister + ServerTickEvent",
            edition = SourceEdition.JAVA_FORGE,
            modId = "copper_automaton",
            modName = "Copper Automaton",
            version = "2.0.1",
            author = "ForgePort",
            description = "Núcleo de cobre automatizado con registro de bloques, ítems y tick de servidor.",
            sourceFileName = "CopperAutomatonMod.java",
            primaryManifestText = """
                modLoader="javafml"
                loaderVersion="[47,)"
                license="Apache-2.0"

                [[mods]]
                modId="copper_automaton"
                version="2.0.1"
                displayName="Copper Automaton"
                authors="ForgePort"
                description='''Automated copper blocks and kinetic cores for Minecraft Forge.'''
            """.trimIndent(),
            primarySourceCode = """
                package com.example.copper;

                import net.minecraftforge.fml.common.Mod;
                import net.minecraftforge.event.TickEvent;
                import net.minecraftforge.eventbus.api.SubscribeEvent;
                import net.minecraftforge.registries.DeferredRegister;
                import net.minecraftforge.registries.ForgeRegistries;
                import net.minecraft.world.item.Item;
                import net.minecraft.world.level.block.Block;

                @Mod("copper_automaton")
                public class CopperAutomatonMod {
                    public static final String MOD_ID = "copper_automaton";
                    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
                    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

                    public static final Block KINETIC_BLOCK = BLOCKS.register("kinetic_copper_core",
                        () -> new Block(Block.Properties.of().strength(4.0f)));
                    public static final Item COPPER_WRENCH = ITEMS.register("copper_wrench",
                        () -> new Item(new Item.Properties().stacksTo(1)));

                    @SubscribeEvent
                    public void onServerTick(TickEvent.ServerTickEvent event) {
                        // Update kinetic copper networks every 20 ticks
                    }
                }
            """.trimIndent(),
            extraSampleFiles = mapOf(
                "data/copper_automaton/recipes/copper_wrench.json" to """
                    {
                      "type": "minecraft:crafting_shaped",
                      "pattern": ["C C", " I ", " I "],
                      "key": {
                        "C": { "item": "minecraft:copper_ingot" },
                        "I": { "item": "minecraft:iron_ingot" }
                      },
                      "result": {
                        "item": "copper_automaton:copper_wrench",
                        "count": 1
                      }
                    }
                """.trimIndent()
            )
        ),
        DefaultModTemplate(
            id = "tpl_bedrock_script_dash",
            title = "Bedrock Script API 1.21 — Starling Dash Add-on",
            subtitle = "manifest.json + @minecraft/server + itemUse & recipes",
            edition = SourceEdition.BEDROCK_SCRIPT,
            modId = "starling_dash",
            modName = "Starling Dash Add-on",
            version = "1.2.0",
            author = "BedrockDev",
            description = "Pluma de impulso aéreo usando @minecraft/server y paquete de comportamiento Bedrock.",
            sourceFileName = "scripts/main.js",
            primaryManifestText = """
                {
                  "format_version": 2,
                  "header": {
                    "name": "Starling Dash Add-on",
                    "description": "Bedrock behavior + script add-on for kinetic feather dash.",
                    "uuid": "9c3a7d10-4b1e-4d58-9210-1a2b3c4d5e6f",
                    "version": [1, 2, 0],
                    "min_engine_version": [1, 21, 0]
                  },
                  "modules": [
                    {
                      "type": "data",
                      "uuid": "2f9e1a00-1122-4334-8556-abcdef123456",
                      "version": [1, 2, 0]
                    },
                    {
                      "type": "script",
                      "language": "javascript",
                      "uuid": "4a8c2e11-5566-4778-9990-fedcba654321",
                      "version": [1, 2, 0],
                      "entry": "scripts/main.js"
                    }
                  ],
                  "dependencies": [
                    {
                      "module_name": "@minecraft/server",
                      "version": "1.14.0"
                    }
                  ]
                }
            """.trimIndent(),
            primarySourceCode = """
                import { world, system } from "@minecraft/server";

                const DASH_COOLDOWN_TICKS = 30;
                const cooldownMap = new Map();

                world.afterEvents.itemUse.subscribe((event) => {
                    const player = event.source;
                    const item = event.itemStack;
                    if (item?.typeId === "starling_dash:wind_feather") {
                        const dir = player.getViewDirection();
                        player.applyKnockback(dir.x, dir.z, 1.8, 0.55);
                        player.playSound("mob.enderdragon.flap");
                    }
                });

                world.afterEvents.playerBreakBlock.subscribe((event) => {
                    if (event.brokenBlockPermutation.type.id === "minecraft:amethyst_block") {
                        event.player.sendMessage("§bResonancia estelar activada");
                    }
                });

                system.runInterval(() => {
                    for (const [id, ticks] of cooldownMap.entries()) {
                        if (ticks <= 1) cooldownMap.delete(id);
                        else cooldownMap.set(id, ticks - 1);
                    }
                }, 1);
            """.trimIndent(),
            extraSampleFiles = mapOf(
                "items/wind_feather.json" to """
                    {
                      "format_version": "1.21.10",
                      "minecraft:item": {
                        "description": {
                          "identifier": "starling_dash:wind_feather",
                          "menu_category": { "category": "equipment" }
                        },
                        "components": {
                          "minecraft:max_stack_size": 1,
                          "minecraft:icon": "wind_feather",
                          "minecraft:display_name": { "value": "Pluma de Impulso Estelar" }
                        }
                      }
                    }
                """.trimIndent(),
                "blocks/starling_beacon.json" to """
                    {
                      "format_version": "1.21.10",
                      "minecraft:block": {
                        "description": {
                          "identifier": "starling_dash:starling_beacon"
                        },
                        "components": {
                          "minecraft:destructible_by_mining": { "seconds_to_destroy": 2.5 },
                          "minecraft:light_emission": 12
                        }
                      }
                    }
                """.trimIndent(),
                "recipes/wind_feather_recipe.json" to """
                    {
                      "format_version": "1.20.10",
                      "minecraft:recipe_shaped": {
                        "description": { "identifier": "starling_dash:wind_feather" },
                        "tags": ["crafting_table"],
                        "pattern": [" F ", " A ", " B "],
                        "key": {
                          "F": { "item": "minecraft:feather" },
                          "A": { "item": "minecraft:amethyst_shard" },
                          "B": { "item": "minecraft:blaze_rod" }
                        },
                        "result": { "item": "starling_dash:wind_feather", "count": 1 }
                      }
                    }
                """.trimIndent()
            )
        ),
        DefaultModTemplate(
            id = "tpl_starling_native_rust",
            title = "Starling Native Rust — horizon-mod-api Starter",
            subtitle = "Código fuente nativo predeterminado de Horizon / Starling",
            edition = SourceEdition.STARLING_RUST,
            modId = "starling_starter",
            modName = "Starling Native Starter",
            version = "0.3.0",
            author = "Horizon SDK",
            description = "Plantilla oficial de código fuente en Rust usando horizon-mod-api para Starling Android.",
            sourceFileName = "src/lib.rs",
            primaryManifestText = """
                id = "starling_starter"
                name = "Starling Native Starter"
                version = "0.3.0"
                kind = "native-mod"
                license = "MIT"
                authors = ["Horizon SDK"]
                description = "Mod nativo en Rust compilable para Starling Android."
                api_version = "0.4"
            """.trimIndent(),
            primarySourceCode = """
                use horizon_mod_api::prelude::*;

                #[horizon_mod(id = "starling_starter", version = "0.3.0")]
                pub struct StarlingStarterMod;

                impl HorizonMod for StarlingStarterMod {
                    fn on_init(&mut self, ctx: &mut ModContext) {
                        ctx.log_info("Starling Native Starter inicializado en motor Vulkan/Rust");

                        ctx.register_item(ItemDefinition::new("starling_starter:star_compass")
                            .display_name("Brújula Estelar")
                            .max_stack(1));

                        ctx.register_block(BlockDefinition::new("starling_starter:obsidian_lantern")
                            .hardness(3.0)
                            .light_level(15));
                    }

                    fn on_block_break(&mut self, ctx: &mut EventContext, event: &BlockBreakEvent) {
                        if event.block_id() == "minecraft:diamond_ore" {
                            ctx.notify_player(event.player_id(), "¡Mena de diamante detectada!");
                        }
                    }

                    fn on_tick(&mut self, _ctx: &mut TickContext) {
                        // Ciclo nativo de bajo consumo para Android ARM64
                    }
                }
            """.trimIndent(),
            extraSampleFiles = emptyMap()
        ),
        DefaultModTemplate(
            id = "tpl_universal_content",
            title = "Starling Universal Content — Obsidian Craft",
            subtitle = "Content Pack puro compatible con todas las versiones Android",
            edition = SourceEdition.UNIVERSAL_DATAPACK,
            modId = "obsidian_craft",
            modName = "Obsidian Craft Universal",
            version = "1.0.0",
            author = "Starling Community",
            description = "Paquete de datos y recetas universales sin dependencias nativas.",
            sourceFileName = "data/obsidian_craft/recipe/obsidian_ingot.json",
            primaryManifestText = """
                {
                  "pack": {
                    "pack_format": 48,
                    "description": "Obsidian Craft Universal Content Pack"
                  }
                }
            """.trimIndent(),
            primarySourceCode = """
                {
                  "type": "minecraft:crafting_shapeless",
                  "ingredients": [
                    "minecraft:obsidian",
                    "minecraft:iron_ingot",
                    "minecraft:blaze_powder"
                  ],
                  "result": {
                    "id": "obsidian_craft:obsidian_ingot",
                    "count": 2
                  }
                }
            """.trimIndent(),
            extraSampleFiles = mapOf(
                "assets/obsidian_craft/lang/es_es.json" to """
                    {
                      "item.obsidian_craft.obsidian_ingot": "Lingote de Obsidiana"
                    }
                """.trimIndent()
            )
        )
    )
}
