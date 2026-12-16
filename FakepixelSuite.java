package com.helox.fpmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.event.ClickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mod(modid = FakepixelSuite.MODID, name = FakepixelSuite.NAME, version = FakepixelSuite.VERSION, clientSideOnly = true)
public class FakepixelSuite {

    public static final String MODID = "fpmod";
    public static final String NAME = "Fakepixel All-in-One Suite";
    public static final String VERSION = "6.1.0";

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Random RANDOM = new Random();
    private static final Pattern NUMBER_PATTERN = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]+)?)([kmb])?\\b");
    private static final Pattern PROFIT_PATTERN = Pattern.compile("for ([0-9][0-9,]*(?:\\.[0-9]+)?)([kmb]?) coins");
    private static final int[] BAZAAR_CATEGORY_SLOTS = new int[] { 18, 9, 0, 27, 36 };
    private static final String[] RARITY_KEYWORDS = new String[] {
            "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON", "SPECIAL"
    };

    private static File configFile;
    public static Config config = new Config();

    // Keybinds
    private static KeyBinding keyAbcGui;
    private static KeyBinding keyAbcToggle;
    private static KeyBinding keyBazaar;
    private static KeyBinding keyAHSniper;
    private static KeyBinding keyFarming;
    private static KeyBinding keyMining;
    private static KeyBinding keyDungeon;
    private static KeyBinding keyHOTM;
    private static KeyBinding keyEmergencyStop;

    // =========================================================================
    // AUTO BAZAAR CRAFTER STATE
    // =========================================================================
    private enum AbcState {
        IDLE,
        OPEN_BAZAAR,
        BUY_MATERIAL,
        OPEN_CRAFT,
        QUICK_CRAFT,
        OPEN_SELL,
        SELL_TARGET,
        CHECK_STASH
    }

    private static AbcState abcState = AbcState.IDLE;
    private static int abcTickCooldown = 0;
    private static int abcStateTicks = 0;
    private static int abcEmptyRetries = 0;
    private static int abcCategoryIndex = 0;
    private static int abcConsecutiveTimeouts = 0;
    private static int abcCraftedCount = 0;
    private static double abcSessionProfit = 0.0;
    private static long abcStartTime = 0L;

    // =========================================================================
    // MODULE 1: BAZAAR & CRAFT FLIP SCANNER STATE
    // =========================================================================
    private static final Map<String, BazaarFlip> bazaarFlips = new HashMap<String, BazaarFlip>();
    private static final Set<Integer> profitableBazaarSlots = new HashSet<Integer>();
    private static boolean draggingHud = false;
    private static int dragOffsetX = 0;
    private static int dragOffsetY = 0;
    private static int guiScanTicker = 0;

    // =========================================================================
    // MODULE 2: AUCTION HOUSE (BIN) SNIPER STATE
    // =========================================================================
    private static final Map<String, List<Double>> ahPriceCache = new HashMap<String, List<Double>>();
    private static final Set<Integer> snipeSlots = new HashSet<Integer>();
    private static final Set<String> alertedAuctions = new HashSet<String>();

    // =========================================================================
    // MODULE 3: 24/7 FARMING MACRO STATE
    // =========================================================================
    private static boolean farmGoingRight = true;
    private static int farmStuckTicks = 0;
    private static int farmLaneTicks = 0;
    private static double lastFarmX = 0;
    private static double lastFarmZ = 0;
    private static boolean farmInitialized = false;

    // =========================================================================
    // MODULE 4: MINING ROUTE & ESP STATE
    // =========================================================================
    private static final List<BlockPos> cachedEspBlocks = new ArrayList<BlockPos>();
    private static int blockScanTicker = 0;
    private static boolean miningHoldingAttack = false;

    // =========================================================================
    // MODULE 6: AUTO HOTM & COMMISSION BOT STATE
    // =========================================================================
    private enum HotmState {
        IDLE,
        SCAN_COMMISSIONS,
        NAVIGATE_ZONE,
        EXECUTE_MINING,
        EXECUTE_COMBAT,
        CLAIM_COMMISSION,
        UNLOCK_HOTM_TREE
    }

    private static HotmState hotmState = HotmState.IDLE;
    private static String activeCommType = "";
    private static String activeCommZone = "";
    private static BlockPos hotmTargetBlock = null;
    private static EntityLivingBase hotmTargetMob = null;
    private static int hotmTickCooldown = 0;
    private static boolean pendingHotmUpgrade = false;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        configFile = new File(mc.mcDataDir, "config/fpmod.json");
        loadConfig();

        keyAbcGui = new KeyBinding("Open AutoBZ Config GUI", Keyboard.KEY_O, NAME);
        keyAbcToggle = new KeyBinding("Toggle AutoBZ Crafter", Keyboard.KEY_K, NAME);
        keyBazaar = new KeyBinding("Toggle Bazaar Scanner", Keyboard.KEY_F6, NAME);
        keyAHSniper = new KeyBinding("Toggle AH BIN Sniper", Keyboard.KEY_F7, NAME);
        keyFarming = new KeyBinding("Toggle Farming Macro", Keyboard.KEY_F8, NAME);
        keyHOTM = new KeyBinding("Toggle Auto HOTM Bot", Keyboard.KEY_F9, NAME);
        keyMining = new KeyBinding("Toggle Mining ESP/Route", Keyboard.KEY_NUMPAD1, NAME);
        keyDungeon = new KeyBinding("Toggle Dungeon/Slayer ESP", Keyboard.KEY_NUMPAD2, NAME);
        keyEmergencyStop = new KeyBinding("Emergency Stop All", Keyboard.KEY_DELETE, NAME);

        ClientRegistry.registerKeyBinding(keyAbcGui);
        ClientRegistry.registerKeyBinding(keyAbcToggle);
        ClientRegistry.registerKeyBinding(keyBazaar);
        ClientRegistry.registerKeyBinding(keyAHSniper);
        ClientRegistry.registerKeyBinding(keyFarming);
        ClientRegistry.registerKeyBinding(keyHOTM);
        ClientRegistry.registerKeyBinding(keyMining);
        ClientRegistry.registerKeyBinding(keyDungeon);
        ClientRegistry.registerKeyBinding(keyEmergencyStop);

        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new FpmodCommand());
        ClientCommandHandler.instance.registerCommand(new AbcCommand());
    }

    // =========================================================================
    // INPUT & EMERGENCY STOP (WORKS BOTH IN-GAME AND INSIDE GUIS)
    // =========================================================================
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (draggingHud) {
            draggingHud = false;
            saveConfig();
        }
    }

    @SubscribeEvent
    public void onGuiKeyInput(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (mc.thePlayer == null) return;
        if (!Keyboard.getEventKeyState() || Keyboard.isRepeatEvent()) return;
        int code = Keyboard.getEventKey();
        if (code == Keyboard.KEY_NONE) return;

        if (code == keyEmergencyStop.getKeyCode()) {
            emergencyStopAll("Emergency Stop key pressed inside GUI.");
            event.setCanceled(true);
        } else if (code == keyAbcToggle.getKeyCode() && mc.currentScreen instanceof GuiChest) {
            toggleAutoBZ();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (mc.thePlayer == null) return;

        if (keyEmergencyStop.isPressed()) {
            emergencyStopAll("Emergency Stop key pressed.");
            return;
        }
        if (keyAbcGui.isPressed()) {
            mc.displayGuiScreen(new AbcConfigGui());
            return;
        }
        if (keyAbcToggle.isPressed()) {
            toggleAutoBZ();
            return;
        }
        if (keyBazaar.isPressed()) {
            config.bazaarEnabled = !config.bazaarEnabled;
            saveConfig();
            sendMsg("Bazaar Flip Scanner: " + statusText(config.bazaarEnabled));
        }
        if (keyAHSniper.isPressed()) {
            config.ahSniperEnabled = !config.ahSniperEnabled;
            saveConfig();
            sendMsg("AH BIN Sniper: " + statusText(config.ahSniperEnabled));
        }
        if (keyFarming.isPressed()) {
            config.farmingEnabled = !config.farmingEnabled;
            if (!config.farmingEnabled) releaseMovementKeys();
            else resetFarmState();
            saveConfig();
            sendMsg("24/7 Farming Macro: " + statusText(config.farmingEnabled));
        }
        if (keyMining.isPressed()) {
            config.miningEnabled = !config.miningEnabled;
            if (!config.miningEnabled && miningHoldingAttack) {
                releaseMovementKeys();
                miningHoldingAttack = false;
            }
            saveConfig();
            sendMsg("Mining Route & ESP: " + statusText(config.miningEnabled));
        }
        if (keyDungeon.isPressed()) {
            config.dungeonEnabled = !config.dungeonEnabled;
            saveConfig();
            sendMsg("Dungeons & Slayers ESP: " + statusText(config.dungeonEnabled));
        }
        if (keyHOTM.isPressed()) {
            config.hotmEnabled = !config.hotmEnabled;
            if (config.hotmEnabled) {
                hotmState = HotmState.SCAN_COMMISSIONS;
                activeCommType = "";
                activeCommZone = "";
            } else {
                hotmState = HotmState.IDLE;
                releaseMovementKeys();
            }
            saveConfig();
            sendMsg("Auto HOTM & Commission Bot: " + statusText(config.hotmEnabled));
        }
    }

    private static void setAutoBZ(boolean enable) {
        config.abcEnabled = enable;
        abcStateTicks = 0;
        abcEmptyRetries = 0;
        abcCategoryIndex = 0;
        abcConsecutiveTimeouts = 0;
        if (enable) {
            abcState = AbcState.OPEN_BAZAAR;
            if (abcStartTime == 0L) abcStartTime = System.currentTimeMillis();
            abcTickCooldown = 4;
        } else {
            abcState = AbcState.IDLE;
        }
        saveConfig();
        sendMsg("AutoBazaarCrafter: " + statusText(config.abcEnabled)
                + EnumChatFormatting.GRAY + " (" + config.abcBuyItem + " -> " + config.abcCraftItem + ")");
    }

    private static void toggleAutoBZ() {
        setAutoBZ(!config.abcEnabled);
    }

    private static void emergencyStopAll(String reason) {
        config.abcEnabled = false;
        config.farmingEnabled = false;
        config.hotmEnabled = false;
        config.miningAutoMine = false;
        abcState = AbcState.IDLE;
        hotmState = HotmState.IDLE;
        miningHoldingAttack = false;
        releaseMovementKeys();
        saveConfig();
        sendMsg(EnumChatFormatting.RED + "[STOP] " + reason);
    }

    private static void releaseMovementKeys() {
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), false);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (config.abcEnabled || config.farmingEnabled || config.hotmEnabled || miningHoldingAttack) {
            config.abcEnabled = false;
            config.farmingEnabled = false;
            config.hotmEnabled = false;
            abcState = AbcState.IDLE;
            hotmState = HotmState.IDLE;
            miningHoldingAttack = false;
            releaseMovementKeys();
        }
        farmInitialized = false;
        cachedEspBlocks.clear();
        alertedAuctions.clear();
        profitableBazaarSlots.clear();
        snipeSlots.clear();
        bazaarFlips.clear();
    }

    // =========================================================================
    // MAIN CLIENT TICK LOOP
    // =========================================================================
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (mc.thePlayer == null || mc.theWorld == null) return;

        // AutoBazaarCrafter Loop
        if (config.abcEnabled) {
            tickAutoBazaarCrafter();
        }

        // Throttled Bazaar & AH GUI scanner (every 5 ticks)
        if (mc.currentScreen instanceof GuiChest) {
            guiScanTicker++;
            if (guiScanTicker >= 5) {
                guiScanTicker = 0;
                scanOpenChestGui((GuiChest) mc.currentScreen);
            }
        } else {
            profitableBazaarSlots.clear();
            snipeSlots.clear();
            guiScanTicker = 5;
        }

        // Module 3: 24/7 Farming Macro
        if (config.farmingEnabled) {
            tickFarmingMacro();
        }

        // Module 4: Mining ESP Scanner & Optional Auto-Mine
        if (config.miningEnabled) {
            tickMiningHelper();
        } else if (miningHoldingAttack) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
            miningHoldingAttack = false;
        }

        // Module 6: Auto HOTM & Commission Bot
        if (config.hotmEnabled) {
            tickAutoHOTM();
        }
    }

    // =========================================================================
    // AUTO BAZAAR CRAFTER STATE MACHINE (FAKEPIXEL-SAFE NAVIGATION)
    // =========================================================================
    private void transitionAbcState(AbcState next, int cooldown) {
        abcState = next;
        abcStateTicks = 0;
        abcEmptyRetries = 0;
        abcTickCooldown = cooldown;
    }

    private void tickAutoBazaarCrafter() {
        abcStateTicks++;
        if (abcStateTicks > 180) {
            abcConsecutiveTimeouts++;
            if (mc.currentScreen != null) mc.thePlayer.closeScreen();
            if (abcConsecutiveTimeouts >= 3) {
                emergencyStopAll("AutoBZ timed out 3 times in state " + abcState.name()
                        + ". Check item names with 'O' or increase delay (/abc delay 12).");
                return;
            }
            sendMsg(EnumChatFormatting.YELLOW + "[AutoBZ] Timed out in " + abcState.name()
                    + ", retrying (" + abcConsecutiveTimeouts + "/3)...");
            abcCategoryIndex = 0;
            transitionAbcState(AbcState.OPEN_BAZAAR, 15);
            return;
        }

        if (abcTickCooldown > 0) {
            abcTickCooldown--;
            return;
        }
        int delay = Math.max(2, config.abcDelayTicks)
                + (config.abcJitterTicks > 0 ? RANDOM.nextInt(config.abcJitterTicks + 1) : 0);

        switch (abcState) {
            case OPEN_BAZAAR:
                if (mc.thePlayer.inventory.getFirstEmptyStack() == -1
                        && countItemInInventory(config.abcBuyItem) > 0) {
                    if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                    transitionAbcState(AbcState.OPEN_CRAFT, delay + 4);
                    return;
                }
                if (mc.currentScreen == null) {
                    abcCategoryIndex = 0;
                    mc.thePlayer.sendChatMessage("/bz " + config.abcBuyItem);
                    transitionAbcState(AbcState.BUY_MATERIAL, delay + 12);
                } else if (mc.currentScreen instanceof GuiChest) {
                    transitionAbcState(AbcState.BUY_MATERIAL, delay);
                }
                break;

            case BUY_MATERIAL:
                if (mc.thePlayer.inventory.getFirstEmptyStack() == -1) {
                    if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                    abcConsecutiveTimeouts = 0;
                    abcCategoryIndex = 0;
                    transitionAbcState(AbcState.OPEN_CRAFT, delay + 6);
                    return;
                }
                if (!(mc.currentScreen instanceof GuiChest)) {
                    transitionAbcState(AbcState.OPEN_BAZAAR, delay + 4);
                    return;
                }

                GuiChest buyGui = (GuiChest) mc.currentScreen;
                if (!hasLoadedItems(buyGui)) {
                    abcTickCooldown = 4;
                    return;
                }

                String buyTitle = getChestTitle(buyGui).toLowerCase(Locale.ROOT);

                // 1. Confirmation screen if present
                if (clickSlotMatching(buyGui, "click to confirm", false)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                // 2. Bulk buy buttons on Instant Buy screen
                if (clickSlotMatching(buyGui, "fill my inventory", false)) {
                    abcStateTicks = 0;
                    abcConsecutiveTimeouts = 0;
                    abcTickCooldown = delay + 6;
                    return;
                }
                if (buyTitle.contains("instant buy") || buyTitle.contains("buy instantly")) {
                    if (clickSlotMatching(buyGui, "buy a stack", false)
                            || clickSlotMatching(buyGui, "buy 64", false)) {
                        abcStateTicks = 0;
                        abcConsecutiveTimeouts = 0;
                        abcTickCooldown = delay + 4;
                        return;
                    }
                }
                // 3. Product screen -> click Buy Instantly
                if (clickSlotMatching(buyGui, "buy instantly", false)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                // 4. Exact target buy item (e.g., Enchanted Blaze Powder)
                if (clickSlotMatching(buyGui, config.abcBuyItem, true)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                // 5. Base product group fallback (e.g., "Blaze Rod" group on Combat tab)
                String baseKey = extractBaseItemKeyword(config.abcBuyItem);
                if (!baseKey.isEmpty() && clickSlotMatching(buyGui, baseKey, true)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                // 6. Fakepixel fallback: cycle Bazaar sidebar tabs (Combat, Mining, Farming, Woods, Oddities)
                if (buyTitle.contains("bazaar") && abcCategoryIndex < BAZAAR_CATEGORY_SLOTS.length) {
                    int tabSlot = BAZAAR_CATEGORY_SLOTS[abcCategoryIndex++];
                    ContainerChest c = (ContainerChest) buyGui.inventorySlots;
                    if (tabSlot < c.getLowerChestInventory().getSizeInventory()
                            && c.getLowerChestInventory().getStackInSlot(tabSlot) != null) {
                        mc.playerController.windowClick(c.windowId, tabSlot, 0, 0, mc.thePlayer);
                        abcStateTicks = 0;
                        abcTickCooldown = delay + 6;
                        return;
                    }
                }
                // Wait a bit before retrying
                abcTickCooldown = delay;
                break;

            case OPEN_CRAFT:
                if (mc.currentScreen == null) {
                    mc.thePlayer.sendChatMessage("/craft");
                    transitionAbcState(AbcState.QUICK_CRAFT, delay + 12);
                } else if (mc.currentScreen instanceof GuiChest) {
                    transitionAbcState(AbcState.QUICK_CRAFT, delay);
                } else {
                    mc.thePlayer.closeScreen();
                    abcTickCooldown = delay;
                }
                break;

            case QUICK_CRAFT:
                if (!(mc.currentScreen instanceof GuiChest)) {
                    transitionAbcState(AbcState.OPEN_CRAFT, delay + 4);
                    return;
                }
                GuiChest craftGui = (GuiChest) mc.currentScreen;
                if (!hasLoadedItems(craftGui)) {
                    abcTickCooldown = 4;
                    return;
                }
                if (clickSlotMatching(craftGui, config.abcCraftItem, false)) {
                    abcCraftedCount++;
                    abcStateTicks = 0;
                    abcEmptyRetries = 0;
                    abcConsecutiveTimeouts = 0;
                    abcTickCooldown = delay;
                    return;
                }
                // Allow a few ticks for quick-craft slots to refresh before finishing
                abcEmptyRetries++;
                if (abcEmptyRetries < 3) {
                    abcTickCooldown = 4;
                    return;
                }
                mc.thePlayer.closeScreen();
                if (config.abcAutoSell && countItemInInventory(config.abcCraftItem) > 0) {
                    transitionAbcState(AbcState.OPEN_SELL, delay + 6);
                } else if (config.abcAutoStash) {
                    transitionAbcState(AbcState.CHECK_STASH, delay + 6);
                } else {
                    transitionAbcState(AbcState.OPEN_BAZAAR, delay + 6);
                }
                break;

            case OPEN_SELL:
                if (countItemInInventory(config.abcCraftItem) == 0) {
                    transitionAbcState(config.abcAutoStash ? AbcState.CHECK_STASH : AbcState.OPEN_BAZAAR, delay + 4);
                    return;
                }
                if (mc.currentScreen == null) {
                    mc.thePlayer.sendChatMessage("/bz");
                    transitionAbcState(AbcState.SELL_TARGET, delay + 12);
                } else if (mc.currentScreen instanceof GuiChest) {
                    transitionAbcState(AbcState.SELL_TARGET, delay);
                } else {
                    mc.thePlayer.closeScreen();
                    abcTickCooldown = delay;
                }
                break;

            case SELL_TARGET:
                if (countItemInInventory(config.abcCraftItem) == 0) {
                    if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                    abcConsecutiveTimeouts = 0;
                    transitionAbcState(config.abcAutoStash ? AbcState.CHECK_STASH : AbcState.OPEN_BAZAAR, delay + 6);
                    return;
                }
                if (!(mc.currentScreen instanceof GuiChest)) {
                    transitionAbcState(AbcState.OPEN_SELL, delay + 4);
                    return;
                }
                GuiChest sellGui = (GuiChest) mc.currentScreen;
                if (!hasLoadedItems(sellGui)) {
                    abcTickCooldown = 4;
                    return;
                }
                if (clickSlotMatching(sellGui, "selling whole inventory", false)
                        || clickSlotMatching(sellGui, "click to confirm", false)
                        || clickSlotMatching(sellGui, "sell inventory now", false)) {
                    abcStateTicks = 0;
                    abcEmptyRetries = 0;
                    abcConsecutiveTimeouts = 0;
                    abcTickCooldown = delay + 6;
                    return;
                }
                abcEmptyRetries++;
                if (abcEmptyRetries < 3) {
                    abcTickCooldown = 5;
                    return;
                }
                mc.thePlayer.closeScreen();
                transitionAbcState(config.abcAutoStash ? AbcState.CHECK_STASH : AbcState.OPEN_BAZAAR, delay + 6);
                break;

            case CHECK_STASH:
                if (mc.currentScreen == null) {
                    mc.thePlayer.sendChatMessage("/pickupstash");
                    transitionAbcState(AbcState.OPEN_BAZAAR, delay + 12);
                } else {
                    mc.thePlayer.closeScreen();
                    abcTickCooldown = delay;
                }
                break;

            default:
                break;
        }
    }

    private boolean hasLoadedItems(GuiChest gui) {
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            if (inv.getStackInSlot(i) != null) return true;
        }
        return false;
    }

    private boolean clickSlotMatching(GuiChest gui, String keyword, boolean skipBazaarSidebar) {
        if (keyword == null || keyword.trim().isEmpty()) return false;
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        String lowerKey = keyword.toLowerCase(Locale.ROOT).trim();
        Item glassPane = Item.getItemFromBlock(Blocks.stained_glass_pane);

        for (int i = 0; i < inv.getSizeInventory(); i++) {
            if (skipBazaarSidebar && (i % 9 == 0)) continue;
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null || stack.getItem() == glassPane) continue;
            String name = strip(stack.getDisplayName()).toLowerCase(Locale.ROOT);
            if (name.contains(lowerKey)) {
                mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                return true;
            }
        }
        return false;
    }

    private String extractBaseItemKeyword(String fullName) {
        if (fullName == null) return "";
        String s = fullName.toLowerCase(Locale.ROOT).trim();
        s = s.replace("enchanted ", "")
             .replace("compressed ", "")
             .replace("refined ", "")
             .replace(" powder", "")
             .replace(" block", "")
             .replace(" ingot", "")
             .replace(" nugget", "")
             .replace(" crystal", "")
             .trim();
        String[] parts = s.split("\\s+");
        return parts.length > 0 ? parts[0] : "";
    }

    private int countItemInInventory(String keyword) {
        if (mc.thePlayer == null || keyword == null || keyword.trim().isEmpty()) return 0;
        String lower = keyword.toLowerCase(Locale.ROOT).trim();
        int total = 0;
        for (ItemStack stack : mc.thePlayer.inventory.mainInventory) {
            if (stack == null) continue;
            if (strip(stack.getDisplayName()).toLowerCase(Locale.ROOT).contains(lower)) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    // =========================================================================
    // MODULE 1 & 2: CHEST GUI SCANNER & GREEN BORDER HIGHLIGHTER
    // =========================================================================
    private void scanOpenChestGui(GuiChest gui) {
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        String title = strip(inv.getDisplayName().getUnformattedText()).toLowerCase(Locale.ROOT);

        if (config.bazaarEnabled && title.contains("bazaar")) {
            profitableBazaarSlots.clear();
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                Slot slot = container.getSlot(i);
                if (slot != null && slot.getHasStack()) {
                    ItemStack stack = slot.getStack();
                    List<String> lore = stack.getTooltip(mc.thePlayer, false);
                    parseBazaarItem(stack.getDisplayName(), lore);
                    String cleanName = strip(stack.getDisplayName()).trim();
                    BazaarFlip flip = bazaarFlips.get(cleanName);
                    if (flip != null && flip.roi >= config.bazaarMinRoi) {
                        profitableBazaarSlots.add(i);
                    }
                }
            }
        }

        if (config.ahSniperEnabled && (title.contains("auction") || title.contains("bin"))) {
            scanAuctionHouse(container, inv);
        }
    }

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        if (!config.bazaarEnabled || !(mc.currentScreen instanceof GuiChest)) return;
        String title = getChestTitle((GuiChest) mc.currentScreen);
        if (!title.toLowerCase(Locale.ROOT).contains("bazaar")) return;
        if (event.itemStack == null || event.toolTip == null) return;

        parseBazaarItem(event.itemStack.getDisplayName(), event.toolTip);
    }

    private void parseBazaarItem(String rawName, List<String> lore) {
        String name = strip(rawName).trim();
        if (name.isEmpty()) return;

        double buyPrice = -1;
        double sellPrice = -1;
        double volume = 0;

        for (String line : lore) {
            String clean = strip(line).toLowerCase(Locale.ROOT);
            if (clean.contains("buy price:") || clean.contains("buy order:")) {
                buyPrice = extractAfterColon(clean);
            } else if (clean.contains("sell price:") || clean.contains("sell offer:")) {
                sellPrice = extractAfterColon(clean);
            } else if (clean.contains("7d") || clean.contains("volume") || clean.contains("moving week")) {
                double v = extractAfterColon(clean);
                if (v > volume) volume = v;
            }
        }

        if (buyPrice > 0 && sellPrice > 0) {
            double taxMult = 1.0 - (config.bazaarTaxPercent / 100.0);
            double netProfit = (buyPrice * taxMult) - sellPrice;
            double roi = (netProfit / sellPrice) * 100.0;

            if (netProfit > 0) {
                bazaarFlips.put(name, new BazaarFlip(name, sellPrice, buyPrice, netProfit, roi, volume));
            } else {
                bazaarFlips.remove(name);
            }
        }
    }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui instanceof GuiChest) {
            GuiChest gui = (GuiChest) event.gui;
            ContainerChest container = (ContainerChest) gui.inventorySlots;
            IInventory inv = container.getLowerChestInventory();
            int rows = inv.getSizeInventory() / 9;
            int guiLeft = (gui.width - 176) / 2;
            int guiTop = (gui.height - (114 + rows * 18)) / 2;

            if (config.bazaarEnabled && !profitableBazaarSlots.isEmpty()) {
                for (Integer idx : profitableBazaarSlots) {
                    if (idx < container.inventorySlots.size()) {
                        Slot slot = container.getSlot(idx);
                        if (slot != null) {
                            drawSlotBorder(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 0xCC00FF00);
                        }
                    }
                }
            }

            if (config.ahSniperEnabled && !snipeSlots.isEmpty()) {
                for (Integer idx : snipeSlots) {
                    if (idx < container.inventorySlots.size()) {
                        Slot slot = container.getSlot(idx);
                        if (slot != null) {
                            drawSlotBorder(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 0xCC00FF88);
                        }
                    }
                }
            }
        }

        // Only allow HUD dragging while Chat is open so clicks in Bazaar/AH never move the HUD
        if (config.hudVisible && event.gui instanceof GuiChat) {
            if (Mouse.isButtonDown(0)) {
                int mx = event.mouseX;
                int my = event.mouseY;
                if (!draggingHud && mx >= config.hudX - 4 && mx <= config.hudX + 200
                        && my >= config.hudY - 4 && my <= config.hudY + 60) {
                    draggingHud = true;
                    dragOffsetX = mx - config.hudX;
                    dragOffsetY = my - config.hudY;
                } else if (draggingHud) {
                    config.hudX = Math.max(4, Math.min(event.gui.width - 80, mx - dragOffsetX));
                    config.hudY = Math.max(4, Math.min(event.gui.height - 30, my - dragOffsetY));
                }
            } else if (draggingHud) {
                draggingHud = false;
                saveConfig();
            }
        } else if (draggingHud) {
            draggingHud = false;
            saveConfig();
        }
    }

    private void scanAuctionHouse(ContainerChest container, IInventory inv) {
        snipeSlots.clear();
        ahPriceCache.clear();
        if (alertedAuctions.size() > 500) alertedAuctions.clear();

        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                Slot slot = container.getSlot(i);
                if (slot == null || !slot.getHasStack()) continue;
                ItemStack stack = slot.getStack();
                List<String> lore = stack.getTooltip(mc.thePlayer, false);

                double binPrice = -1;
                for (String line : lore) {
                    String lower = strip(line).toLowerCase(Locale.ROOT);
                    if (lower.contains("buy it now:")) {
                        binPrice = extractAfterColon(lower);
                        break;
                    }
                }
                if (binPrice <= 0) continue;

                String rarity = detectRarity(lore);
                String key = strip(stack.getDisplayName()).trim() + "|" + rarity;

                List<Double> prices = ahPriceCache.get(key);
                if (prices == null) {
                    prices = new ArrayList<Double>();
                    ahPriceCache.put(key, prices);
                }
                if (pass == 0) {
                    prices.add(binPrice);
                } else if (prices.size() >= 2) {
                    double secondLowest = prices.get(1);
                    double taxMult = 1.0 - (config.ahTaxPercent / 100.0);
                    double netResell = secondLowest * taxMult;
                    double discountPct = ((netResell - binPrice) / secondLowest) * 100.0;

                    if (discountPct >= config.ahSnipeThresholdPercent) {
                        snipeSlots.add(i);
                        String alertKey = key + "@" + (long) binPrice;
                        if (!alertedAuctions.contains(alertKey)) {
                            alertedAuctions.add(alertKey);
                            mc.thePlayer.playSound("note.pling", 1.0F, 2.0F);
                            ChatComponentText msg = new ChatComponentText(
                                    EnumChatFormatting.GREEN + "[AH SNIPE] " + EnumChatFormatting.YELLOW + strip(stack.getDisplayName())
                                            + EnumChatFormatting.WHITE + " | BIN: " + formatCoins(binPrice)
                                            + " | 2nd LBIN: " + formatCoins(secondLowest)
                                            + EnumChatFormatting.AQUA + String.format(" (%.1f%% margin)", discountPct)
                            );
                            ChatStyle style = new ChatStyle();
                            style.setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ah"));
                            msg.setChatStyle(style);
                            mc.thePlayer.addChatMessage(msg);
                        }
                    }
                }
            }
            if (pass == 0) {
                for (List<Double> list : ahPriceCache.values()) {
                    Collections.sort(list);
                }
            }
        }
    }

    private String detectRarity(List<String> lore) {
        // Scan bottom-up so the SkyBlock rarity footer line takes priority over lore text
        for (int i = lore.size() - 1; i >= 0; i--) {
            String clean = strip(lore.get(i)).trim();
            if (clean.isEmpty()) continue;
            for (String r : RARITY_KEYWORDS) {
                if (clean.startsWith(r) || clean.contains(" " + r + " ") || clean.endsWith(" " + r)) {
                    return r;
                }
            }
        }
        return "COMMON";
    }

    private void drawSlotBorder(int x, int y, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        Gui.drawRect(x, y, x + 16, y + 1, color);
        Gui.drawRect(x, y + 15, x + 16, y + 16, color);
        Gui.drawRect(x, y, x + 1, y + 16, color);
        Gui.drawRect(x + 15, y, x + 16, y + 16, color);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    // =========================================================================
    // MODULE 3: 24/7 FARMING MACRO LOGIC
    // =========================================================================
    private static void resetFarmState() {
        farmStuckTicks = 0;
        farmLaneTicks = 0;
        if (mc.thePlayer != null) {
            lastFarmX = mc.thePlayer.posX;
            lastFarmZ = mc.thePlayer.posZ;
            farmInitialized = true;
        }
    }

    private void tickFarmingMacro() {
        if (mc.currentScreen != null) {
            config.farmingEnabled = false;
            releaseMovementKeys();
            sendMsg(EnumChatFormatting.YELLOW + "Farming Macro paused (GUI opened).");
            return;
        }

        if (!farmInitialized) {
            resetFarmState();
        }

        double dx = mc.thePlayer.posX - lastFarmX;
        double dz = mc.thePlayer.posZ - lastFarmZ;
        double moved = Math.sqrt(dx * dx + dz * dz);
        if (moved > 8.0) {
            config.farmingEnabled = false;
            releaseMovementKeys();
            sendMsg(EnumChatFormatting.RED + "Farming Macro paused (teleport detected).");
            return;
        }

        mc.thePlayer.rotationYaw = config.farmYaw;
        mc.thePlayer.rotationPitch = config.farmPitch;
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), true);

        if (moved < 0.02) {
            farmStuckTicks++;
        } else {
            farmStuckTicks = 0;
        }
        farmLaneTicks++;

        if (farmStuckTicks >= config.farmStuckThresholdTicks || farmLaneTicks >= config.farmLaneMaxTicks) {
            farmGoingRight = !farmGoingRight;
            farmStuckTicks = 0;
            farmLaneTicks = 0;
        }

        if (config.farmUseWS) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), farmGoingRight);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), !farmGoingRight);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), false);
        } else {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), farmGoingRight);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), !farmGoingRight);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), false);
        }

        lastFarmX = mc.thePlayer.posX;
        lastFarmZ = mc.thePlayer.posZ;
    }

    // =========================================================================
    // MODULE 4: MINING ROUTE & ESP HELPER
    // =========================================================================
    private void tickMiningHelper() {
        blockScanTicker++;
        if (blockScanTicker >= 20) {
            blockScanTicker = 0;
            cachedEspBlocks.clear();
            int px = (int) Math.floor(mc.thePlayer.posX);
            int py = (int) Math.floor(mc.thePlayer.posY);
            int pz = (int) Math.floor(mc.thePlayer.posZ);
            int r = Math.max(4, Math.min(18, config.miningEspRadius));
            for (int x = -r; x <= r; x++) {
                for (int y = -5; y <= 6; y++) {
                    for (int z = -r; z <= r; z++) {
                        BlockPos pos = new BlockPos(px + x, py + y, pz + z);
                        if (!mc.theWorld.isBlockLoaded(pos)) continue;
                        IBlockState state = mc.theWorld.getBlockState(pos);
                        if (isTargetMiningBlock(state, "ALL")) {
                            cachedEspBlocks.add(pos);
                        }
                    }
                }
            }
        }

        if (config.miningAutoMine) {
            boolean shouldMine = false;
            if (mc.currentScreen == null && mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                IBlockState looked = mc.theWorld.getBlockState(mc.objectMouseOver.getBlockPos());
                shouldMine = isTargetMiningBlock(looked, "ALL");
            }
            if (shouldMine || miningHoldingAttack) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), shouldMine);
                miningHoldingAttack = shouldMine;
            }
        } else if (miningHoldingAttack) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
            miningHoldingAttack = false;
        }
    }

    private boolean isTargetMiningBlock(IBlockState state, String filter) {
        Block b = state.getBlock();
        boolean isGemstone = (b == Blocks.stained_glass || b == Blocks.stained_glass_pane);
        boolean isMithril = (b == Blocks.prismarine || b == Blocks.wool || b == Blocks.stained_hardened_clay);
        boolean isTitanium = (b == Blocks.stone && state.getValue(BlockStone.VARIANT) == BlockStone.EnumType.DIORITE_SMOOTH);

        if ("GEMSTONE".equals(filter)) return isGemstone;
        if ("MITHRIL".equals(filter)) return isMithril;
        if ("TITANIUM".equals(filter)) return isTitanium;
        return isGemstone || isMithril || isTitanium;
    }

    // =========================================================================
    // CHAT EVENTS (SIGN SPAM FILTER + PROFIT TRACKER + AUTO HOTM)
    // =========================================================================
    @SubscribeEvent
    public void onChatReceived(ClientChatReceivedEvent event) {
        if (event.message == null) return;
        String clean = strip(event.message.getUnformattedText()).toLowerCase(Locale.ROOT);

        // Hide vanilla 1.8.9 lobby sign spam
        if (config.hideSignSpam && clean.startsWith("unable to locate sign at")) {
            event.setCanceled(true);
            return;
        }

        // AutoBazaarCrafter chat listeners
        if (config.abcEnabled) {
            if (clean.contains("bazaar!") && clean.contains("sold") && clean.contains("coins")) {
                Matcher m = PROFIT_PATTERN.matcher(clean);
                if (m.find()) {
                    double val = parseMatchedNumber(m.group(1), m.group(2));
                    if (val > 0) abcSessionProfit += val;
                }
            } else if (clean.contains("don't have enough coins") || clean.contains("not enough coins")) {
                emergencyStopAll("AutoBZ stopped (not enough coins).");
                return;
            }
        }

        if (!config.hotmEnabled) return;

        if (clean.contains("commission complete") || (clean.contains("completed your") && clean.contains("commission"))) {
            sendMsg(EnumChatFormatting.GREEN + "[AutoHOTM] Commission complete detected! Claiming...");
            hotmState = HotmState.CLAIM_COMMISSION;
            releaseMovementKeys();
        } else if (clean.contains("heart of the mountain") && (clean.contains("tier") || clean.contains("level up"))) {
            sendMsg(EnumChatFormatting.LIGHT_PURPLE + "[AutoHOTM] HOTM Level-Up detected! Scheduling /hotm unlock...");
            pendingHotmUpgrade = true;
        } else if (clean.contains("you died") || clean.contains("warped to the hub")) {
            emergencyStopAll("AutoHOTM paused (death or warp to hub detected).");
        }
    }

    // =========================================================================
    // MODULE 6: AUTO HOTM & COMMISSION BOT
    // =========================================================================
    private void tickAutoHOTM() {
        if (hotmTickCooldown > 0) {
            hotmTickCooldown--;
            return;
        }

        if (mc.thePlayer.inventory.getFirstEmptyStack() == -1 && hotmState != HotmState.CLAIM_COMMISSION) {
            emergencyStopAll("AutoHOTM paused (inventory full).");
            return;
        }

        if (pendingHotmUpgrade && mc.currentScreen == null) {
            hotmState = HotmState.UNLOCK_HOTM_TREE;
            mc.thePlayer.sendChatMessage("/hotm");
            pendingHotmUpgrade = false;
            hotmTickCooldown = 25;
            return;
        }

        switch (hotmState) {
            case SCAN_COMMISSIONS:
                if (mc.currentScreen instanceof GuiChest) {
                    parseCommissionFromGui((GuiChest) mc.currentScreen);
                    if (!activeCommType.isEmpty()) {
                        mc.thePlayer.closeScreen();
                        hotmState = HotmState.NAVIGATE_ZONE;
                        hotmTickCooldown = 10;
                        return;
                    }
                }
                parseActiveCommission();
                if (activeCommType.isEmpty()) {
                    if (!useRoyalPigeon()) {
                        emergencyStopAll("AutoHOTM paused (no active commission detected and no Royal Pigeon in hotbar).");
                        return;
                    }
                    hotmTickCooldown = 30;
                } else {
                    hotmState = HotmState.NAVIGATE_ZONE;
                }
                break;

            case NAVIGATE_ZONE:
                Waypoint zoneWp = config.zoneWaypoints.get(activeCommZone);
                if (zoneWp != null) {
                    double dist = mc.thePlayer.getDistance(zoneWp.x, zoneWp.y, zoneWp.z);
                    if (dist > 6.0) {
                        smoothLookAt(zoneWp.x + 0.5, zoneWp.y + 1.0, zoneWp.z + 0.5);
                        KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), true);
                        return;
                    }
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
                }
                if ("GOBLIN".equals(activeCommType) || "ICE_WALKER".equals(activeCommType) || "AUTOMATON".equals(activeCommType)) {
                    hotmState = HotmState.EXECUTE_COMBAT;
                } else {
                    hotmState = HotmState.EXECUTE_MINING;
                }
                break;

            case EXECUTE_MINING:
                if (mc.currentScreen != null) {
                    releaseMovementKeys();
                    return;
                }
                if (hotmTargetBlock == null
                        || !isTargetMiningBlock(mc.theWorld.getBlockState(hotmTargetBlock), activeCommType)
                        || !isBlockExposed(hotmTargetBlock)
                        || mc.thePlayer.getDistanceSq(hotmTargetBlock) > 20.0) {
                    hotmTargetBlock = findNearestMiningBlock(activeCommType, 4);
                }
                if (hotmTargetBlock != null) {
                    smoothLookAt(hotmTargetBlock.getX() + 0.5, hotmTargetBlock.getY() + 0.5, hotmTargetBlock.getZ() + 0.5);
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), true);
                } else {
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
                }
                break;

            case EXECUTE_COMBAT:
                if (mc.currentScreen != null) {
                    releaseMovementKeys();
                    return;
                }
                hotmTargetMob = findNearestTargetMob(activeCommType, 16.0);
                if (hotmTargetMob != null && hotmTargetMob.isEntityAlive()) {
                    smoothLookAt(hotmTargetMob.posX, hotmTargetMob.posY + hotmTargetMob.getEyeHeight() * 0.6, hotmTargetMob.posZ);
                    double dist = mc.thePlayer.getDistanceToEntity(hotmTargetMob);
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), dist > 3.2);
                    if (dist <= 3.8) {
                        mc.thePlayer.swingItem();
                        mc.playerController.attackEntity(mc.thePlayer, hotmTargetMob);
                        hotmTickCooldown = 4;
                    }
                } else {
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
                }
                break;

            case CLAIM_COMMISSION:
                if (mc.currentScreen instanceof GuiChest) {
                    handleCommissionGui((GuiChest) mc.currentScreen);
                    hotmTickCooldown = 15;
                } else {
                    if (!useRoyalPigeon()) {
                        emergencyStopAll("AutoHOTM paused (put Royal Pigeon in hotbar 1-9 to auto-claim).");
                        return;
                    }
                    hotmTickCooldown = 25;
                }
                break;

            case UNLOCK_HOTM_TREE:
                if (mc.currentScreen instanceof GuiChest) {
                    handleHotmTreeGui((GuiChest) mc.currentScreen);
                    hotmTickCooldown = 15;
                } else {
                    hotmState = HotmState.SCAN_COMMISSIONS;
                }
                break;

            default:
                break;
        }
    }

    private void parseCommissionFromGui(GuiChest gui) {
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null) continue;
            List<String> lore = stack.getTooltip(mc.thePlayer, false);
            for (String line : lore) {
                extractCommissionLine(strip(line));
            }
        }
    }

    private void parseActiveCommission() {
        if (mc.getNetHandler() != null) {
            Collection<NetworkPlayerInfo> infos = mc.getNetHandler().getPlayerInfoMap();
            for (NetworkPlayerInfo info : infos) {
                if (info.getDisplayName() != null) {
                    extractCommissionLine(strip(info.getDisplayName().getUnformattedText()));
                }
            }
        }
        Scoreboard sb = mc.theWorld.getScoreboard();
        ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
        if (obj != null) {
            for (Score score : sb.getSortedScores(obj)) {
                ScorePlayerTeam team = sb.getPlayersTeam(score.getPlayerName());
                String line = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
                extractCommissionLine(strip(line));
            }
        }
    }

    private void extractCommissionLine(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("powder") || lower.contains("done") || lower.contains("100%")) return;

        if (lower.contains("titanium")) activeCommType = "TITANIUM";
        else if (lower.contains("mithril")) activeCommType = "MITHRIL";
        else if (lower.contains("gemstone") || lower.contains("ruby") || lower.contains("jade") || lower.contains("amber")) activeCommType = "GEMSTONE";
        else if (lower.contains("goblin")) activeCommType = "GOBLIN";
        else if (lower.contains("ice walker")) activeCommType = "ICE_WALKER";
        else if (lower.contains("automaton")) activeCommType = "AUTOMATON";

        if (lower.contains("royal mines")) activeCommZone = "Royal Mines";
        else if (lower.contains("cliffside")) activeCommZone = "Cliffside Veins";
        else if (lower.contains("goblin burrows")) activeCommZone = "Goblin Burrows";
        else if (lower.contains("ice wall")) activeCommZone = "Great Ice Wall";
    }

    private boolean useRoyalPigeon() {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (s != null && strip(s.getDisplayName()).toLowerCase(Locale.ROOT).contains("royal pigeon")) {
                mc.thePlayer.inventory.currentItem = i;
                mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, s);
                return true;
            }
        }
        return false;
    }

    private void handleCommissionGui(GuiChest gui) {
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null) continue;
            List<String> lore = stack.getTooltip(mc.thePlayer, false);
            for (String line : lore) {
                if (strip(line).toLowerCase(Locale.ROOT).contains("click to claim")) {
                    mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                    mc.thePlayer.closeScreen();
                    activeCommType = "";
                    hotmState = HotmState.SCAN_COMMISSIONS;
                    return;
                }
            }
        }
        mc.thePlayer.closeScreen();
        activeCommType = "";
        hotmState = HotmState.SCAN_COMMISSIONS;
    }

    private void handleHotmTreeGui(GuiChest gui) {
        ContainerChest container = (ContainerChest) gui.inventorySlots;
        IInventory inv = container.getLowerChestInventory();
        for (String priorityPerk : config.hotmPerkPriority) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (stack == null) continue;
                String name = strip(stack.getDisplayName()).toLowerCase(Locale.ROOT);
                if (name.contains(priorityPerk.toLowerCase(Locale.ROOT))) {
                    List<String> lore = stack.getTooltip(mc.thePlayer, false);
                    for (String line : lore) {
                        if (strip(line).toLowerCase(Locale.ROOT).contains("click to unlock")) {
                            mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                            sendMsg(EnumChatFormatting.GREEN + "[AutoHOTM] Unlocked perk: " + priorityPerk);
                            mc.thePlayer.closeScreen();
                            hotmState = HotmState.SCAN_COMMISSIONS;
                            return;
                        }
                    }
                }
            }
        }
        mc.thePlayer.closeScreen();
        hotmState = HotmState.SCAN_COMMISSIONS;
    }

    private boolean isBlockExposed(BlockPos pos) {
        return mc.theWorld.isAirBlock(pos.up())
                || mc.theWorld.isAirBlock(pos.down())
                || mc.theWorld.isAirBlock(pos.north())
                || mc.theWorld.isAirBlock(pos.south())
                || mc.theWorld.isAirBlock(pos.east())
                || mc.theWorld.isAirBlock(pos.west());
    }

    private BlockPos findNearestMiningBlock(String type, int radius) {
        BlockPos playerPos = mc.thePlayer.getPosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (isTargetMiningBlock(mc.theWorld.getBlockState(pos), type) && isBlockExposed(pos)) {
                        double d = mc.thePlayer.getDistanceSq(pos);
                        if (d < bestDist) {
                            bestDist = d;
                            best = pos;
                        }
                    }
                }
            }
        }
        return best;
    }

    private EntityLivingBase findNearestTargetMob(String type, double maxDist) {
        EntityLivingBase best = null;
        double bestDist = maxDist;
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (!(e instanceof EntityLivingBase) || e == mc.thePlayer || e instanceof EntityArmorStand) continue;
            EntityLivingBase living = (EntityLivingBase) e;
            if (!living.isEntityAlive()) continue;

            double d = mc.thePlayer.getDistanceToEntity(living);
            if (d >= bestDist) continue;

            if (matchesMobType(strip(living.getDisplayName().getUnformattedText()), type)
                    || hasMatchingArmorStandTag(living, type)) {
                bestDist = d;
                best = living;
            }
        }
        return best;
    }

    private boolean hasMatchingArmorStandTag(EntityLivingBase mob, String type) {
        AxisAlignedBB box = new AxisAlignedBB(
                mob.posX - 1.2, mob.posY, mob.posZ - 1.2,
                mob.posX + 1.2, mob.posY + 3.0, mob.posZ + 1.2
        );
        List<EntityArmorStand> stands = mc.theWorld.getEntitiesWithinAABB(EntityArmorStand.class, box);
        for (EntityArmorStand stand : stands) {
            if (matchesMobType(strip(stand.getDisplayName().getUnformattedText()), type)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesMobType(String cleanName, String type) {
        String name = cleanName.toLowerCase(Locale.ROOT);
        return ("GOBLIN".equals(type) && name.contains("goblin"))
                || ("ICE_WALKER".equals(type) && name.contains("ice walker"))
                || ("AUTOMATON".equals(type) && name.contains("automaton"));
    }

    private void smoothLookAt(double tx, double ty, double tz) {
        double dx = tx - mc.thePlayer.posX;
        double dy = ty - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
        double dz = tz - mc.thePlayer.posZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float targetPitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));

        float yawDiff = wrapAngle(targetYaw - mc.thePlayer.rotationYaw);
        float pitchDiff = targetPitch - mc.thePlayer.rotationPitch;

        mc.thePlayer.rotationYaw += yawDiff * 0.25F;
        mc.thePlayer.rotationPitch = Math.max(-90.0F, Math.min(90.0F, mc.thePlayer.rotationPitch + pitchDiff * 0.25F));
    }

    private float wrapAngle(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    // =========================================================================
    // 3D WORLD RENDERING (MODULES 4 & 5)
    // =========================================================================
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (!config.miningEnabled && !config.dungeonEnabled) return;

        double viewerX = mc.getRenderManager().viewerPosX;
        double viewerY = mc.getRenderManager().viewerPosY;
        double viewerZ = mc.getRenderManager().viewerPosZ;

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(2.0F);

        if (config.miningEnabled) {
            for (int i = 0; i < config.miningWaypoints.size(); i++) {
                Waypoint wp = config.miningWaypoints.get(i);
                drawBox(wp.x - viewerX, wp.y - viewerY, wp.z - viewerZ, 1.0, 255.0, 0.0F, 1.0F, 1.0F, 0.6F);
                if (i + 1 < config.miningWaypoints.size()) {
                    Waypoint next = config.miningWaypoints.get(i + 1);
                    drawLine(wp.x + 0.5 - viewerX, wp.y + 0.5 - viewerY, wp.z + 0.5 - viewerZ,
                            next.x + 0.5 - viewerX, next.y + 0.5 - viewerY, next.z + 0.5 - viewerZ,
                            0.0F, 1.0F, 1.0F, 0.8F);
                }
            }
            for (BlockPos pos : cachedEspBlocks) {
                drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 1.0F, 0.3F, 0.8F, 0.7F);
            }
        }

        if (config.dungeonEnabled) {
            for (Entity e : mc.theWorld.loadedEntityList) {
                if (e instanceof EntityArmorStand) {
                    String name = strip(e.getDisplayName().getUnformattedText());
                    if (name.contains("✯") || name.contains("Slayer") || name.contains("Shadow Assassin")
                            || name.contains("Lost Adventurer") || name.contains("Revenant")
                            || name.contains("Tarantula") || name.contains("Sven") || name.contains("Voidgloom")) {
                        double ex = e.lastTickPosX + (e.posX - e.lastTickPosX) * event.partialTicks;
                        double ey = e.lastTickPosY + (e.posY - e.lastTickPosY) * event.partialTicks;
                        double ez = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * event.partialTicks;
                        drawBox(ex - viewerX - 0.5, ey - viewerY - 1.8, ez - viewerZ - 0.5,
                                1.0, 2.0, 1.0F, 0.1F, 0.1F, 0.9F);
                    }
                }
            }
            if (config.dungeonChestEsp) {
                for (TileEntity te : mc.theWorld.loadedTileEntityList) {
                    if (te instanceof TileEntityChest) {
                        BlockPos pos = te.getPos();
                        drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 1.0F, 0.85F, 0.0F, 0.85F);
                    } else if (te instanceof TileEntitySkull) {
                        BlockPos pos = te.getPos();
                        drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 0.7F, 0.0F, 1.0F, 0.85F);
                    }
                }
            }
        }

        GL11.glLineWidth(1.0F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private void drawBox(double x, double y, double z, double w, double h, float r, float g, float b, float a) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        GlStateManager.color(r, g, b, a);
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION);

        double x2 = x + w, y2 = y + h, z2 = z + w;
        wr.pos(x, y, z).endVertex(); wr.pos(x2, y, z).endVertex();
        wr.pos(x2, y, z).endVertex(); wr.pos(x2, y, z2).endVertex();
        wr.pos(x2, y, z2).endVertex(); wr.pos(x, y, z2).endVertex();
        wr.pos(x, y, z2).endVertex(); wr.pos(x, y, z).endVertex();

        wr.pos(x, y2, z).endVertex(); wr.pos(x2, y2, z).endVertex();
        wr.pos(x2, y2, z).endVertex(); wr.pos(x2, y2, z2).endVertex();
        wr.pos(x2, y2, z2).endVertex(); wr.pos(x, y2, z2).endVertex();
        wr.pos(x, y2, z2).endVertex(); wr.pos(x, y2, z).endVertex();

        wr.pos(x, y, z).endVertex(); wr.pos(x, y2, z).endVertex();
        wr.pos(x2, y, z).endVertex(); wr.pos(x2, y2, z).endVertex();
        wr.pos(x2, y, z2).endVertex(); wr.pos(x2, y2, z2).endVertex();
        wr.pos(x, y, z2).endVertex(); wr.pos(x, y2, z2).endVertex();

        tess.draw();
    }

    private void drawLine(double x1, double y1, double z1, double x2, double y2, double z2, float r, float g, float b, float a) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        GlStateManager.color(r, g, b, a);
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION);
        wr.pos(x1, y1, z1).endVertex();
        wr.pos(x2, y2, z2).endVertex();
        tess.draw();
    }

    // =========================================================================
    // HUD OVERLAY (READABLE BACKDROP + LIVE STATE + TOP 5 FLIPS)
    // =========================================================================
    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Text event) {
        if (!config.hudVisible || mc.gameSettings.showDebugInfo || mc.thePlayer == null) return;

        List<String> lines = new ArrayList<String>();
        String abcBadge = config.abcEnabled
                ? (EnumChatFormatting.GREEN + "[AutoBZ ON | " + abcState.name() + "]")
                : (EnumChatFormatting.RED + "[AutoBZ OFF]");
        lines.add(EnumChatFormatting.GOLD + "" + EnumChatFormatting.BOLD + "Fakepixel Suite v" + VERSION + " " + abcBadge);
        lines.add(EnumChatFormatting.WHITE + "Buy: " + EnumChatFormatting.AQUA + config.abcBuyItem
                + EnumChatFormatting.WHITE + " -> " + EnumChatFormatting.GOLD + config.abcCraftItem);

        double hrs = abcStartTime > 0 ? Math.max((System.currentTimeMillis() - abcStartTime) / 3600000.0, 0.001) : 1.0;
        lines.add(EnumChatFormatting.GRAY + "Crafted: " + abcCraftedCount
                + " | Profit: " + formatCoins(abcSessionProfit) + " (" + formatCoins(abcSessionProfit / hrs) + "/hr)");

        StringBuilder active = new StringBuilder();
        if (config.bazaarEnabled) active.append(EnumChatFormatting.GREEN).append("[BZ] ");
        if (config.ahSniperEnabled) active.append(EnumChatFormatting.AQUA).append("[AH] ");
        if (config.farmingEnabled) active.append(EnumChatFormatting.YELLOW).append("[FARM] ");
        if (config.miningEnabled) active.append(EnumChatFormatting.LIGHT_PURPLE).append("[MINE] ");
        if (config.dungeonEnabled) active.append(EnumChatFormatting.RED).append("[DUNG] ");
        if (config.hotmEnabled) active.append(EnumChatFormatting.BLUE).append("[HOTM:").append(hotmState.name()).append("] ");
        lines.add(active.length() > 0 ? active.toString() : EnumChatFormatting.GRAY + "Suite modules OFF");

        if (config.bazaarEnabled && !bazaarFlips.isEmpty()) {
            lines.add(EnumChatFormatting.YELLOW + "Top 5 Bazaar Flips (Tax " + config.bazaarTaxPercent + "%):");
            List<BazaarFlip> sorted = new ArrayList<BazaarFlip>(bazaarFlips.values());
            Collections.sort(sorted, new Comparator<BazaarFlip>() {
                @Override
                public int compare(BazaarFlip a, BazaarFlip b) {
                    return Double.compare(b.netProfit, a.netProfit);
                }
            });
            int count = Math.min(5, sorted.size());
            for (int i = 0; i < count; i++) {
                BazaarFlip f = sorted.get(i);
                lines.add(EnumChatFormatting.GREEN + String.format("%d. %s: +%s (%.1f%% ROI)", i + 1, f.name, formatCoins(f.netProfit), f.roi));
            }
        }

        int x = config.hudX;
        int y = config.hudY;
        int maxW = 0;
        for (String line : lines) {
            int w = mc.fontRendererObj.getStringWidth(line);
            if (w > maxW) maxW = w;
        }
        int totalH = lines.size() * 10;

        Gui.drawRect(x - 3, y - 3, x + maxW + 4, y + totalH + 2, 0x80000000);
        int curY = y;
        for (String line : lines) {
            mc.fontRendererObj.drawStringWithShadow(line, x, curY, 0xFFFFFF);
            curY += 10;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // =========================================================================
    // CLICKABLE CONFIG GUI (PRESS 'O')
    // =========================================================================
    public static class AbcConfigGui extends GuiScreen {
        private GuiTextField buyField;
        private GuiTextField craftField;
        private GuiButton btnToggle;
        private GuiButton btnAutoSell;
        private GuiButton btnAutoStash;
        private GuiButton btnDelay;
        private GuiButton btnHud;

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            int cx = this.width / 2;
            int cy = this.height / 2;

            buyField = new GuiTextField(0, this.fontRendererObj, cx - 100, cy - 80, 200, 18);
            buyField.setMaxStringLength(64);
            buyField.setText(config.abcBuyItem);

            craftField = new GuiTextField(1, this.fontRendererObj, cx - 100, cy - 48, 200, 18);
            craftField.setMaxStringLength(64);
            craftField.setText(config.abcCraftItem);

            this.buttonList.clear();
            btnToggle = new GuiButton(10, cx - 100, cy - 22, 200, 20, "AutoCrafter: " + (config.abcEnabled ? "ON" : "OFF"));
            btnAutoSell = new GuiButton(1, cx - 100, cy + 2, 98, 20, "Auto-Sell: " + (config.abcAutoSell ? "ON" : "OFF"));
            btnAutoStash = new GuiButton(2, cx + 2, cy + 2, 98, 20, "Auto-Stash: " + (config.abcAutoStash ? "ON" : "OFF"));
            btnDelay = new GuiButton(5, cx - 100, cy + 26, 98, 20, "Delay: " + config.abcDelayTicks + "t (+)");
            btnHud = new GuiButton(6, cx + 2, cy + 26, 98, 20, "HUD: " + (config.hudVisible ? "ON" : "OFF"));

            this.buttonList.add(btnToggle);
            this.buttonList.add(btnAutoSell);
            this.buttonList.add(btnAutoStash);
            this.buttonList.add(btnDelay);
            this.buttonList.add(btnHud);
            this.buttonList.add(new GuiButton(3, cx - 100, cy + 50, 98, 20, "Blaze Preset"));
            this.buttonList.add(new GuiButton(7, cx + 2, cy + 50, 98, 20, "Reset Stats"));
            this.buttonList.add(new GuiButton(4, cx - 100, cy + 74, 200, 20, "Save & Close"));
        }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
        }

        @Override
        public void updateScreen() {
            buyField.updateCursorCounter();
            craftField.updateCursorCounter();
        }

        @Override
        protected void actionPerformed(GuiButton button) {
            if (button.id == 10) {
                config.abcBuyItem = buyField.getText().trim();
                config.abcCraftItem = craftField.getText().trim();
                toggleAutoBZ();
                btnToggle.displayString = "AutoCrafter: " + (config.abcEnabled ? "ON" : "OFF");
            } else if (button.id == 1) {
                config.abcAutoSell = !config.abcAutoSell;
                btnAutoSell.displayString = "Auto-Sell: " + (config.abcAutoSell ? "ON" : "OFF");
            } else if (button.id == 2) {
                config.abcAutoStash = !config.abcAutoStash;
                btnAutoStash.displayString = "Auto-Stash: " + (config.abcAutoStash ? "ON" : "OFF");
            } else if (button.id == 5) {
                config.abcDelayTicks = (config.abcDelayTicks >= 20) ? 4 : config.abcDelayTicks + 2;
                btnDelay.displayString = "Delay: " + config.abcDelayTicks + "t (+)";
            } else if (button.id == 6) {
                config.hudVisible = !config.hudVisible;
                btnHud.displayString = "HUD: " + (config.hudVisible ? "ON" : "OFF");
            } else if (button.id == 3) {
                buyField.setText("Enchanted Blaze Powder");
                craftField.setText("Enchanted Blaze Rod");
                config.abcAutoSell = true;
                btnAutoSell.displayString = "Auto-Sell: ON";
            } else if (button.id == 7) {
                abcCraftedCount = 0;
                abcSessionProfit = 0.0;
                abcStartTime = System.currentTimeMillis();
                sendMsg("AutoBZ session stats reset.");
            } else if (button.id == 4) {
                if (!buyField.getText().trim().isEmpty()) config.abcBuyItem = buyField.getText().trim();
                if (!craftField.getText().trim().isEmpty()) config.abcCraftItem = craftField.getText().trim();
                saveConfig();
                mc.displayGuiScreen(null);
            }
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                mc.displayGuiScreen(null);
                return;
            }
            if (keyCode == Keyboard.KEY_TAB) {
                boolean buyFocused = buyField.isFocused();
                buyField.setFocused(!buyFocused);
                craftField.setFocused(buyFocused);
                return;
            }
            buyField.textboxKeyTyped(typedChar, keyCode);
            craftField.textboxKeyTyped(typedChar, keyCode);
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            buyField.mouseClicked(mouseX, mouseY, mouseButton);
            craftField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            int cx = this.width / 2;
            int cy = this.height / 2;
            drawCenteredString(this.fontRendererObj, EnumChatFormatting.GOLD + "AutoBazaarCrafter Config (v" + VERSION + ")", cx, cy - 105, 0xFFFFFF);
            drawString(this.fontRendererObj, "Buy Material:", cx - 100, cy - 91, 0xAAAAAA);
            drawString(this.fontRendererObj, "Craft Target:", cx - 100, cy - 59, 0xAAAAAA);
            buyField.drawTextBox();
            craftField.drawTextBox();
            super.drawScreen(mouseX, mouseY, partialTicks);
        }
    }

    // =========================================================================
    // CLIENT COMMAND 1: /abc (AUTO BAZAAR CRAFTER)
    // =========================================================================
    public static class AbcCommand extends CommandBase {
        @Override
        public String getCommandName() {
            return "abc";
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/abc <start|stop|gui|status|buy|craft|sell|stash|delay|jitter|preset|presets|save|load|scan|hud|reset>";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean canCommandSenderUseCommand(ICommandSender sender) {
            return true;
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length == 0) {
                sendMsg(EnumChatFormatting.GOLD + "Usage: " + getCommandUsage(sender));
                return;
            }
            String sub = args[0].toLowerCase(Locale.ROOT);
            try {
                if ("start".equals(sub)) {
                    setAutoBZ(true);
                } else if ("stop".equals(sub)) {
                    setAutoBZ(false);
                } else if ("gui".equals(sub)) {
                    mc.displayGuiScreen(new AbcConfigGui());
                } else if ("reset".equals(sub)) {
                    abcCraftedCount = 0;
                    abcSessionProfit = 0.0;
                    abcStartTime = System.currentTimeMillis();
                    sendMsg("AutoBZ stats reset.");
                } else if ("buy".equals(sub) && args.length >= 2) {
                    config.abcBuyItem = joinArgs(args, 1);
                    saveConfig();
                    sendMsg("Buy item set to: " + EnumChatFormatting.AQUA + config.abcBuyItem);
                } else if ("craft".equals(sub) && args.length >= 2) {
                    config.abcCraftItem = joinArgs(args, 1);
                    saveConfig();
                    sendMsg("Craft item set to: " + EnumChatFormatting.GOLD + config.abcCraftItem);
                } else if ("sell".equals(sub) && args.length >= 2) {
                    config.abcAutoSell = "on".equalsIgnoreCase(args[1]);
                    saveConfig();
                    sendMsg("Auto-Sell: " + statusText(config.abcAutoSell));
                } else if ("status".equals(sub)) {
                    sendMsg("AutoBZ: " + statusText(config.abcEnabled) + " [" + abcState.name() + "] | "
                            + config.abcBuyItem + " -> " + config.abcCraftItem
                            + " | Crafted: " + abcCraftedCount + " | Profit: " + formatCoins(abcSessionProfit));
                } else if ("scan".equals(sub)) {
                    config.bazaarEnabled = true;
                    saveConfig();
                    sendMsg("Bazaar Flip Scanner is ON. Open Bazaar to populate Top 5 flips.");
                } else if ("presets".equals(sub)) {
                    sendMsg("Saved Presets: " + config.abcPresets.keySet());
                } else if ("save".equals(sub) && args.length >= 2) {
                    String name = args[1].toLowerCase(Locale.ROOT);
                    config.abcPresets.put(name, new Preset(config.abcBuyItem, config.abcCraftItem));
                    saveConfig();
                    sendMsg("Saved preset '" + name + "' (" + config.abcBuyItem + " -> " + config.abcCraftItem + ")");
                } else if ("load".equals(sub) && args.length >= 2) {
                    loadPreset(args[1].toLowerCase(Locale.ROOT));
                } else if ("preset".equals(sub) && args.length >= 3 && "load".equalsIgnoreCase(args[1])) {
                    loadPreset(args[2].toLowerCase(Locale.ROOT));
                } else if ("stash".equals(sub) && args.length >= 2) {
                    config.abcAutoStash = "on".equalsIgnoreCase(args[1]);
                    saveConfig();
                    sendMsg("Auto-Stash: " + statusText(config.abcAutoStash));
                } else if ("delay".equals(sub) && args.length >= 2) {
                    config.abcDelayTicks = Math.max(2, Integer.parseInt(args[1]));
                    saveConfig();
                    sendMsg("Click delay set to " + config.abcDelayTicks + " ticks.");
                } else if ("jitter".equals(sub) && args.length >= 2) {
                    config.abcJitterTicks = Math.max(0, Integer.parseInt(args[1]));
                    saveConfig();
                    sendMsg("Click jitter set to " + config.abcJitterTicks + " ticks.");
                } else if ("hud".equals(sub) && args.length >= 2) {
                    if ("toggle".equalsIgnoreCase(args[1])) {
                        config.hudVisible = !config.hudVisible;
                        saveConfig();
                        sendMsg("HUD: " + statusText(config.hudVisible));
                    } else if (args.length >= 3) {
                        config.hudX = Math.max(0, Integer.parseInt(args[1]));
                        config.hudY = Math.max(0, Integer.parseInt(args[2]));
                        saveConfig();
                        sendMsg("HUD moved to " + config.hudX + ", " + config.hudY);
                    }
                } else {
                    sendMsg(EnumChatFormatting.RED + "Usage: " + getCommandUsage(sender));
                }
            } catch (NumberFormatException e) {
                sendMsg(EnumChatFormatting.RED + "Invalid number format.");
            }
        }

        private String joinArgs(String[] args, int start) {
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < args.length; i++) {
                if (i > start) sb.append(" ");
                sb.append(args[i]);
            }
            return sb.toString().trim();
        }

        private void loadPreset(String name) {
            Preset p = config.abcPresets.get(name);
            if (p != null) {
                config.abcBuyItem = p.buyItem;
                config.abcCraftItem = p.craftItem;
                saveConfig();
                sendMsg("Loaded preset '" + name + "': " + p.buyItem + " -> " + p.craftItem);
            } else {
                sendMsg(EnumChatFormatting.RED + "Preset not found: " + name);
            }
        }
    }

    // =========================================================================
    // CLIENT COMMAND 2: /fpmod (6 PROGRESSION MODULES)
    // =========================================================================
    public static class FpmodCommand extends CommandBase {
        @Override
        public String getCommandName() {
            return "fpmod";
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/fpmod <bz|ah|farm|mining|dungeon|hotm|wp|hud|signfilter|stop> [args]";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean canCommandSenderUseCommand(ICommandSender sender) {
            return true;
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length == 0) {
                sendMsg(EnumChatFormatting.GOLD + "Usage: " + getCommandUsage(sender));
                return;
            }
            String sub = args[0].toLowerCase(Locale.ROOT);

            try {
                if ("stop".equals(sub)) {
                    emergencyStopAll("Stopped via /fpmod stop.");
                    return;
                }
                if ("signfilter".equals(sub)) {
                    config.hideSignSpam = parseToggle(args, config.hideSignSpam);
                    saveConfig();
                    sendMsg("Hide Sign Spam Filter: " + statusText(config.hideSignSpam));
                    return;
                }
                if ("bz".equals(sub)) {
                    if (args.length >= 3 && "tax".equalsIgnoreCase(args[1])) {
                        config.bazaarTaxPercent = Double.parseDouble(args[2]);
                        saveConfig();
                        sendMsg("Bazaar tax set to " + config.bazaarTaxPercent + "%");
                    } else {
                        config.bazaarEnabled = parseToggle(args, config.bazaarEnabled);
                        saveConfig();
                        sendMsg("Bazaar Scanner: " + statusText(config.bazaarEnabled));
                    }
                    return;
                }
                if ("ah".equals(sub)) {
                    if (args.length >= 3 && "threshold".equalsIgnoreCase(args[1])) {
                        config.ahSnipeThresholdPercent = Double.parseDouble(args[2]);
                        saveConfig();
                        sendMsg("AH Snipe threshold set to " + config.ahSnipeThresholdPercent + "%");
                    } else {
                        config.ahSniperEnabled = parseToggle(args, config.ahSniperEnabled);
                        saveConfig();
                        sendMsg("AH BIN Sniper: " + statusText(config.ahSniperEnabled));
                    }
                    return;
                }
                if ("farm".equals(sub)) {
                    if (args.length >= 4 && "config".equalsIgnoreCase(args[1])) {
                        config.farmYaw = Float.parseFloat(args[2]);
                        config.farmPitch = Float.parseFloat(args[3]);
                        saveConfig();
                        sendMsg("Farm angles set to Yaw=" + config.farmYaw + ", Pitch=" + config.farmPitch);
                    } else if (args.length >= 3 && "mode".equalsIgnoreCase(args[1])) {
                        config.farmUseWS = "ws".equalsIgnoreCase(args[2]);
                        saveConfig();
                        sendMsg("Farm movement mode: " + (config.farmUseWS ? "W/S" : "A/D"));
                    } else {
                        config.farmingEnabled = parseToggle(args, config.farmingEnabled);
                        if (config.farmingEnabled) resetFarmState();
                        else releaseMovementKeys();
                        saveConfig();
                        sendMsg("Farming Macro: " + statusText(config.farmingEnabled));
                    }
                    return;
                }
                if ("mining".equals(sub)) {
                    if (args.length >= 2 && "automine".equalsIgnoreCase(args[1])) {
                        config.miningAutoMine = !config.miningAutoMine;
                        if (!config.miningAutoMine && miningHoldingAttack) {
                            releaseMovementKeys();
                            miningHoldingAttack = false;
                        }
                        saveConfig();
                        sendMsg("Mining Auto-Mine: " + statusText(config.miningAutoMine));
                    } else {
                        config.miningEnabled = parseToggle(args, config.miningEnabled);
                        if (!config.miningEnabled && miningHoldingAttack) {
                            releaseMovementKeys();
                            miningHoldingAttack = false;
                        }
                        saveConfig();
                        sendMsg("Mining Route & ESP: " + statusText(config.miningEnabled));
                    }
                    return;
                }
                if ("dungeon".equals(sub)) {
                    config.dungeonEnabled = parseToggle(args, config.dungeonEnabled);
                    saveConfig();
                    sendMsg("Dungeons & Slayers ESP: " + statusText(config.dungeonEnabled));
                    return;
                }
                if ("hotm".equals(sub)) {
                    config.hotmEnabled = parseToggle(args, config.hotmEnabled);
                    hotmState = config.hotmEnabled ? HotmState.SCAN_COMMISSIONS : HotmState.IDLE;
                    if (!config.hotmEnabled) releaseMovementKeys();
                    else {
                        activeCommType = "";
                        activeCommZone = "";
                    }
                    saveConfig();
                    sendMsg("Auto HOTM Bot: " + statusText(config.hotmEnabled));
                    return;
                }
                if ("wp".equals(sub) && args.length >= 2) {
                    String action = args[1].toLowerCase(Locale.ROOT);
                    if ("add".equals(action)) {
                        BlockPos p = mc.thePlayer.getPosition();
                        config.miningWaypoints.add(new Waypoint("WP" + (config.miningWaypoints.size() + 1), p.getX(), p.getY(), p.getZ()));
                        saveConfig();
                        sendMsg("Added mining waypoint at " + p.getX() + ", " + p.getY() + ", " + p.getZ());
                    } else if ("clear".equals(action)) {
                        config.miningWaypoints.clear();
                        saveConfig();
                        sendMsg("Cleared all mining waypoints.");
                    } else if ("list".equals(action)) {
                        sendMsg("Mining Waypoints (" + config.miningWaypoints.size() + "):");
                        for (Waypoint w : config.miningWaypoints) {
                            sendMsg(" - " + w.name + ": " + w.x + ", " + w.y + ", " + w.z);
                        }
                    }
                    return;
                }
                if ("hud".equals(sub) && args.length >= 3) {
                    config.hudX = Math.max(0, Integer.parseInt(args[1]));
                    config.hudY = Math.max(0, Integer.parseInt(args[2]));
                    saveConfig();
                    sendMsg("HUD moved to " + config.hudX + ", " + config.hudY);
                    return;
                }
                sendMsg(EnumChatFormatting.RED + "Unknown subcommand. Usage: " + getCommandUsage(sender));
            } catch (NumberFormatException e) {
                sendMsg(EnumChatFormatting.RED + "Invalid number format.");
            }
        }

        private boolean parseToggle(String[] args, boolean current) {
            if (args.length < 2) return !current;
            if ("on".equalsIgnoreCase(args[1])) return true;
            if ("off".equalsIgnoreCase(args[1])) return false;
            return !current;
        }
    }

    // =========================================================================
    // HELPERS & JSON CONFIG
    // =========================================================================
    private static String strip(String s) {
        return s == null ? "" : EnumChatFormatting.getTextWithoutFormattingCodes(s);
    }

    private static String getChestTitle(GuiChest gui) {
        ContainerChest c = (ContainerChest) gui.inventorySlots;
        return strip(c.getLowerChestInventory().getDisplayName().getUnformattedText());
    }

    private static double extractAfterColon(String text) {
        if (text == null) return -1;
        int colon = text.indexOf(':');
        String slice = (colon >= 0 && colon + 1 < text.length()) ? text.substring(colon + 1) : text;
        return extractFirstNumber(slice);
    }

    private static double extractFirstNumber(String text) {
        if (text == null) return -1;
        Matcher m = NUMBER_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        if (m.find()) {
            return parseMatchedNumber(m.group(1), m.group(2));
        }
        return -1;
    }

    private static double parseMatchedNumber(String numPart, String suffix) {
        try {
            double val = Double.parseDouble(numPart.replace(",", ""));
            if ("k".equals(suffix)) val *= 1_000.0;
            else if ("m".equals(suffix)) val *= 1_000_000.0;
            else if ("b".equals(suffix)) val *= 1_000_000_000.0;
            return val;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static String formatCoins(double val) {
        if (val >= 1_000_000) return String.format("%.2fM", val / 1_000_000.0);
        if (val >= 1_000) return String.format("%.1fK", val / 1_000.0);
        return String.format("%.1f", val);
    }

    private static String statusText(boolean on) {
        return on ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF";
    }

    private static void sendMsg(String msg) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText(EnumChatFormatting.GOLD + "[FPMod] " + EnumChatFormatting.RESET + msg));
        }
    }

    private static void loadConfig() {
        try {
            if (configFile.exists()) {
                FileReader reader = new FileReader(configFile);
                Config loaded = GSON.fromJson(reader, Config.class);
                reader.close();
                if (loaded != null) config = loaded;
            } else {
                saveConfig();
            }
        } catch (Exception e) {
            config = new Config();
        }
        config.ensureDefaults();
    }

    private static void saveConfig() {
        try {
            if (!configFile.getParentFile().exists()) configFile.getParentFile().mkdirs();
            FileWriter writer = new FileWriter(configFile);
            GSON.toJson(config, writer);
            writer.close();
        } catch (Exception ignored) {}
    }

    public static class Preset {
        public String buyItem;
        public String craftItem;

        public Preset(String buyItem, String craftItem) {
            this.buyItem = buyItem;
            this.craftItem = craftItem;
        }
    }

    public static class BazaarFlip {
        public String name;
        public double sellOffer;
        public double buyOrder;
        public double netProfit;
        public double roi;
        public double volume;

        public BazaarFlip(String name, double sellOffer, double buyOrder, double netProfit, double roi, double volume) {
            this.name = name;
            this.sellOffer = sellOffer;
            this.buyOrder = buyOrder;
            this.netProfit = netProfit;
            this.roi = roi;
            this.volume = volume;
        }
    }

    public static class Waypoint {
        public String name;
        public int x, y, z;

        public Waypoint(String name, int x, int y, int z) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static class Config {
        public int hudX = 10;
        public int hudY = 10;
        public boolean hudVisible = true;
        public boolean hideSignSpam = true;

        // AutoBazaarCrafter config
        public boolean abcEnabled = false;
        public String abcBuyItem = "Enchanted Blaze Powder";
        public String abcCraftItem = "Enchanted Blaze Rod";
        public boolean abcAutoSell = true;
        public boolean abcAutoStash = false;
        public int abcDelayTicks = 8;
        public int abcJitterTicks = 3;
        public Map<String, Preset> abcPresets = new HashMap<String, Preset>();

        // 6 Suite Module toggles
        public boolean bazaarEnabled = true;
        public boolean ahSniperEnabled = true;
        public boolean farmingEnabled = false;
        public boolean miningEnabled = false;
        public boolean dungeonEnabled = false;
        public boolean hotmEnabled = false;

        // Bazaar config
        public double bazaarTaxPercent = 1.25;
        public double bazaarMinRoi = 5.0;

        // AH config
        public double ahTaxPercent = 2.0;
        public double ahSnipeThresholdPercent = 15.0;

        // Farming config
        public float farmYaw = 90.0F;
        public float farmPitch = 0.0F;
        public boolean farmUseWS = false;
        public int farmStuckThresholdTicks = 15;
        public int farmLaneMaxTicks = 400;

        // Mining config
        public int miningEspRadius = 14;
        public boolean miningAutoMine = false;
        public List<Waypoint> miningWaypoints = new ArrayList<Waypoint>();

        // Dungeon config
        public boolean dungeonChestEsp = true;

        // HOTM config
        public List<String> hotmPerkPriority = new ArrayList<String>(Arrays.asList(
                "Mining Speed", "Mining Fortune", "Titanium Insanium", "Daily Powder", "Mole", "Peak of the Mountain"
        ));
        public Map<String, Waypoint> zoneWaypoints = new HashMap<String, Waypoint>();

        public Config() {
            ensureDefaults();
        }

        public void ensureDefaults() {
            // Always start with active automation safely OFF on client launch
            abcEnabled = false;
            farmingEnabled = false;
            hotmEnabled = false;
            miningAutoMine = false;

            if (abcBuyItem == null || abcBuyItem.trim().isEmpty()) abcBuyItem = "Enchanted Blaze Powder";
            if (abcCraftItem == null || abcCraftItem.trim().isEmpty()) abcCraftItem = "Enchanted Blaze Rod";
            if (abcDelayTicks < 2) abcDelayTicks = 8;
            if (abcJitterTicks < 0) abcJitterTicks = 3;
            if (miningEspRadius < 4 || miningEspRadius > 24) miningEspRadius = 14;

            if (abcPresets == null) abcPresets = new HashMap<String, Preset>();
            if (!abcPresets.containsKey("blaze")) {
                abcPresets.put("blaze", new Preset("Enchanted Blaze Powder", "Enchanted Blaze Rod"));
            }
            if (miningWaypoints == null) miningWaypoints = new ArrayList<Waypoint>();
            if (hotmPerkPriority == null) {
                hotmPerkPriority = new ArrayList<String>(Arrays.asList(
                        "Mining Speed", "Mining Fortune", "Titanium Insanium", "Daily Powder", "Mole", "Peak of the Mountain"
                ));
            }
            if (zoneWaypoints == null) zoneWaypoints = new HashMap<String, Waypoint>();
            if (zoneWaypoints.isEmpty()) {
                zoneWaypoints.put("Royal Mines", new Waypoint("Royal Mines", 130, 154, 30));
                zoneWaypoints.put("Cliffside Veins", new Waypoint("Cliffside Veins", 40, 128, 40));
                zoneWaypoints.put("Goblin Burrows", new Waypoint("Goblin Burrows", -130, 144, 140));
                zoneWaypoints.put("Great Ice Wall", new Waypoint("Great Ice Wall", 0, 128, 160));
            }
        }
    }
}
