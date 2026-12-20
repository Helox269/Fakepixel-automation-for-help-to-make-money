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
import net.minecraft.client.gui.ScaledResolution;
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
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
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
import java.util.Iterator;
import java.util.LinkedHashMap;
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
    public static final String VERSION = "6.4.0";

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Random RANDOM = new Random();
    private static final Pattern NUMBER_PATTERN = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]+)?)([kmb])?\\b");
    private static final Pattern PROFIT_PATTERN = Pattern.compile("for ([0-9][0-9,]*(?:\\.[0-9]+)?)([kmb]?) coins");
    private static final Pattern PERCENT_PATTERN = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)%");
    private static final Pattern POWDER_PATTERN = Pattern.compile("\\+?([0-9][0-9,]*)\\s*(mithril|gemstone|glacite)?\\s*powder");
    private static final Pattern FUEL_PATTERN = Pattern.compile("fuel:\\s*([0-9][0-9,]*)\\s*/\\s*([0-9][0-9,]*)");
    private static final Pattern PERK_LEVEL_PATTERN = Pattern.compile("^level\\s+([0-9]+)");
    private static final int[] BAZAAR_CATEGORY_SLOTS = new int[] { 18, 9, 0, 27, 36 };
    private static final String[] RARITY_KEYWORDS = new String[] {
            "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON", "SPECIAL"
    };
    private static final String[] EMISSARY_NAMES = new String[] {
            "emissary", "king", "ceanna", "carlton", "braum", "eliza", "fraiser", "sisko", "wilson", "lilith"
    };

    private static final byte ESP_MITHRIL = 0;
    private static final byte ESP_GEMSTONE = 1;
    private static final byte ESP_TITANIUM = 2;

    private static File configFile;
    public static Config config = new Config();
    private static GuiScreen pendingGuiScreen = null;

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
    private static class EspBlock {
        final BlockPos pos;
        final byte kind;

        EspBlock(BlockPos pos, byte kind) {
            this.pos = pos;
            this.kind = kind;
        }
    }

    private static final List<EspBlock> cachedEspBlocks = new ArrayList<EspBlock>();
    private static int blockScanTicker = 0;
    private static boolean miningHoldingAttack = false;
    private static long lastTitaniumPingMs = 0L;

    // =========================================================================
    // MODULE 6: AUTO HOTM & COMMISSION BOT STATE (v6.4.0)
    // =========================================================================
    private enum HotmState {
        IDLE,
        SCAN_COMMISSIONS,
        NAVIGATE_ZONE,
        SEEK_VEIN,
        EXECUTE_MINING,
        EXECUTE_COMBAT,
        POWDER_GRIND,
        LOOT_CHEST,
        CLAIM_COMMISSION,
        NAVIGATE_EMISSARY,
        UNLOCK_HOTM_TREE
    }

    private static class CommissionTask {
        String rawLine;
        String type;
        String zone;
        double progressPct;
        boolean complete;

        CommissionTask(String rawLine, String type, String zone, double progressPct, boolean complete) {
            this.rawLine = rawLine;
            this.type = type;
            this.zone = zone;
            this.progressPct = progressPct;
            this.complete = complete;
        }
    }

    private static HotmState hotmState = HotmState.IDLE;
    private static final List<CommissionTask> trackedCommissions = new ArrayList<CommissionTask>();
    private static final Map<BlockPos, Long> blacklistedBlocks = new HashMap<BlockPos, Long>();
    private static CommissionTask activeComm = null;
    private static String activeCommType = "";
    private static String activeCommZone = "";
    private static int activeRouteNodeIndex = 0;
    private static BlockPos hotmTargetBlock = null;
    private static BlockPos hotmSeekBlock = null;
    private static BlockPos hotmTargetChest = null;
    private static EntityLivingBase hotmTargetMob = null;
    private static int hotmTickCooldown = 0;
    private static int hotmStuckTicks = 0;
    private static int hotmMiningTicks = 0;
    private static int hotmChestTicks = 0;
    private static int hotmChestStuckTicks = 0;
    private static int hotmCombatIdleTicks = 0;
    private static int hotmScanRetries = 0;
    private static int hotmGuiClicks = 0;
    private static int hotmGuiWaitTicks = 0;
    private static boolean hotmTreeScrolled = false;
    private static int hotmHudRefreshTicks = 0;
    private static int hotmCommsCompleted = 0;
    private static int hotmCommsSinceUpgrade = 0;
    private static long hotmStartTimeMs = 0L;
    private static long hotmSessionPowder = 0L;
    private static double lastHotmX = 0.0;
    private static double lastHotmZ = 0.0;
    private static boolean pendingHotmUpgrade = false;
    private static boolean oneShotHotmUpgrade = false;
    private static int oneShotUpgradeTicks = 0;
    private static int oneShotUpgradeCooldown = 0;
    private static boolean pickaxeAbilityReady = true;
    private static long lastPickaxeAbilityMs = 0L;
    private static long pickaxeAbilityCooldownMs = 122000L;
    private static long lastWarpMs = 0L;
    private static int lastFuelPct = -1;
    private static boolean warnedLowFuel = false;
    private static String activeDwarvenEvent = "";
    private static String activeWindDirection = "";
    private static long dwarvenEventExpireMs = 0L;
    private static final Set<BlockPos> lootedChests = new HashSet<BlockPos>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        configFile = new File(mc.mcDataDir, "config/fpmod.json");
        loadConfig();

        keyAbcGui = new KeyBinding("Open Suite Config GUI", Keyboard.KEY_O, NAME);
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
    // INPUT, MUTUAL-EXCLUSION & EMERGENCY STOP
    // =========================================================================
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (draggingHud) {
            draggingHud = false;
            saveConfig();
        }
        if (event.gui != null && (config.farmingEnabled || config.hotmEnabled || miningHoldingAttack)) {
            releaseMovementKeys();
            miningHoldingAttack = false;
        }
    }

    @SubscribeEvent
    public void onGuiKeyInput(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (!Keyboard.getEventKeyState() || Keyboard.isRepeatEvent()) return;
        int code = Keyboard.getEventKey();
        if (code == Keyboard.KEY_NONE) return;

        if (keyEmergencyStop != null && code == keyEmergencyStop.getKeyCode()) {
            emergencyStopAll("Emergency Stop key pressed inside GUI.");
            event.setCanceled(true);
        } else if (keyAbcToggle != null && code == keyAbcToggle.getKeyCode() && mc.currentScreen instanceof GuiChest) {
            toggleAutoBZ();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;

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
            setFarmingEnabled(!config.farmingEnabled);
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
            toggleAutoHOTM(!config.hotmEnabled);
        }
    }

    private static void stopConflictingAutomation(String keepModule) {
        if (!"abc".equals(keepModule) && config.abcEnabled) {
            config.abcEnabled = false;
            abcState = AbcState.IDLE;
        }
        if (!"farm".equals(keepModule) && config.farmingEnabled) {
            config.farmingEnabled = false;
        }
        if (!"hotm".equals(keepModule) && config.hotmEnabled) {
            config.hotmEnabled = false;
            hotmState = HotmState.IDLE;
            hotmTargetBlock = null;
            hotmSeekBlock = null;
            hotmTargetChest = null;
            hotmTargetMob = null;
        }
        if (miningHoldingAttack) {
            miningHoldingAttack = false;
        }
        releaseMovementKeys();
    }

    private static void setFarmingEnabled(boolean enable) {
        if (enable) {
            stopConflictingAutomation("farm");
            config.farmingEnabled = true;
            resetFarmState();
        } else {
            config.farmingEnabled = false;
            releaseMovementKeys();
        }
        saveConfig();
        sendMsg("24/7 Farming Macro: " + statusText(config.farmingEnabled));
    }

    private static void toggleAutoHOTM(boolean enable) {
        if (enable) {
            stopConflictingAutomation("hotm");
            config.hotmEnabled = true;
            if (hotmStartTimeMs == 0L) hotmStartTimeMs = System.currentTimeMillis();
            activeComm = null;
            activeCommType = "";
            activeCommZone = "";
            hotmTargetBlock = null;
            hotmSeekBlock = null;
            hotmTargetChest = null;
            hotmTargetMob = null;
            hotmStuckTicks = 0;
            hotmMiningTicks = 0;
            hotmChestTicks = 0;
            hotmChestStuckTicks = 0;
            hotmCombatIdleTicks = 0;
            hotmScanRetries = 0;
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            hotmTreeScrolled = false;
            hotmHudRefreshTicks = 0;
            activeRouteNodeIndex = 0;
            warnedLowFuel = false;
            blacklistedBlocks.clear();
            if (mc.thePlayer != null) {
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
            }
            hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
        } else {
            config.hotmEnabled = false;
            hotmState = HotmState.IDLE;
            hotmTargetBlock = null;
            hotmSeekBlock = null;
            hotmTargetChest = null;
            hotmTargetMob = null;
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            hotmTreeScrolled = false;
            releaseMovementKeys();
        }
        saveConfig();
        sendMsg("Auto HOTM & Commission Bot: " + statusText(config.hotmEnabled)
                + (config.hotmEnabled && config.hotmPowderGrindMode ? EnumChatFormatting.AQUA + " (Powder Grind Mode)" : ""));
    }

    private static void setAutoBZ(boolean enable) {
        if (enable) {
            if (config.abcBuyItem == null || config.abcBuyItem.trim().isEmpty()
                    || config.abcCraftItem == null || config.abcCraftItem.trim().isEmpty()) {
                sendMsg(EnumChatFormatting.RED + "[AutoBZ] Buy/Craft item names cannot be empty. Press 'O' to configure.");
                return;
            }
            stopConflictingAutomation("abc");
            config.abcEnabled = true;
            abcState = AbcState.OPEN_BAZAAR;
            if (abcStartTime == 0L) abcStartTime = System.currentTimeMillis();
            abcTickCooldown = 4;
        } else {
            config.abcEnabled = false;
            abcState = AbcState.IDLE;
        }
        abcStateTicks = 0;
        abcEmptyRetries = 0;
        abcCategoryIndex = 0;
        abcConsecutiveTimeouts = 0;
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
        hotmTargetBlock = null;
        hotmSeekBlock = null;
        hotmTargetChest = null;
        hotmTargetMob = null;
        pendingHotmUpgrade = false;
        oneShotHotmUpgrade = false;
        hotmGuiClicks = 0;
        hotmGuiWaitTicks = 0;
        hotmTreeScrolled = false;
        miningHoldingAttack = false;
        releaseMovementKeys();
        saveConfig();
        sendMsg(EnumChatFormatting.RED + "[STOP] " + reason);
    }

    private static void releaseMovementKeys() {
        if (mc == null || mc.gameSettings == null) return;
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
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
        pendingGuiScreen = null;
        pendingHotmUpgrade = false;
        oneShotHotmUpgrade = false;
        hotmGuiClicks = 0;
        hotmGuiWaitTicks = 0;
        hotmTreeScrolled = false;
        activeDwarvenEvent = "";
        activeWindDirection = "";
        dwarvenEventExpireMs = 0L;
        lastFuelPct = -1;
        cachedEspBlocks.clear();
        alertedAuctions.clear();
        profitableBazaarSlots.clear();
        snipeSlots.clear();
        bazaarFlips.clear();
        lootedChests.clear();
        blacklistedBlocks.clear();
        trackedCommissions.clear();
        hotmTargetBlock = null;
        hotmSeekBlock = null;
        hotmTargetChest = null;
        hotmTargetMob = null;
    }

    // =========================================================================
    // MAIN CLIENT TICK LOOP
    // =========================================================================
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (mc.thePlayer == null || mc.theWorld == null || mc.playerController == null) return;

        // Deferred GUI open so client commands run from GuiChat are never immediately closed
        if (pendingGuiScreen != null) {
            GuiScreen toOpen = pendingGuiScreen;
            pendingGuiScreen = null;
            mc.displayGuiScreen(toOpen);
            return;
        }

        // One-shot /fpmod hotm upgrade when HOTM automation is OFF
        if (oneShotHotmUpgrade && !config.hotmEnabled) {
            tickOneShotHotmUpgrade();
        }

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

    private void tickOneShotHotmUpgrade() {
        oneShotUpgradeTicks++;
        if (oneShotUpgradeTicks > 180) {
            oneShotHotmUpgrade = false;
            hotmGuiClicks = 0;
            hotmTreeScrolled = false;
            if (mc.currentScreen instanceof GuiChest) {
                mc.thePlayer.closeScreen();
            }
            return;
        }
        if (oneShotUpgradeCooldown > 0) {
            oneShotUpgradeCooldown--;
            return;
        }
        if (mc.currentScreen instanceof GuiChest) {
            boolean done = handleHotmTreeGui((GuiChest) mc.currentScreen);
            if (done) {
                oneShotHotmUpgrade = false;
                hotmGuiClicks = 0;
                hotmTreeScrolled = false;
            } else {
                oneShotUpgradeCooldown = 12;
            }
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
                } else {
                    mc.thePlayer.closeScreen();
                    abcTickCooldown = delay;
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

                if (clickSlotMatching(buyGui, "click to confirm", false)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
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
                if (clickSlotMatching(buyGui, "buy instantly", false)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                if (clickSlotMatching(buyGui, config.abcBuyItem, true)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                String baseKey = extractBaseItemKeyword(config.abcBuyItem);
                if (!baseKey.isEmpty() && !buyTitle.contains("confirm") && clickSlotMatching(buyGui, baseKey, true)) {
                    abcStateTicks = 0;
                    abcTickCooldown = delay + 4;
                    return;
                }
                if (buyTitle.contains("bazaar") && abcCategoryIndex < BAZAAR_CATEGORY_SLOTS.length) {
                    int tabSlot = BAZAAR_CATEGORY_SLOTS[abcCategoryIndex++];
                    ContainerChest c = getChestContainer(buyGui);
                    if (c != null) {
                        IInventory inv = c.getLowerChestInventory();
                        if (inv != null && tabSlot >= 0 && tabSlot < inv.getSizeInventory()
                                && inv.getStackInSlot(tabSlot) != null) {
                            mc.playerController.windowClick(c.windowId, tabSlot, 0, 0, mc.thePlayer);
                            abcStateTicks = 0;
                            abcTickCooldown = delay + 6;
                            return;
                        }
                    }
                }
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
        ContainerChest container = getChestContainer(gui);
        if (container == null) return false;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return false;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            if (inv.getStackInSlot(i) != null) return true;
        }
        return false;
    }

    private boolean clickSlotMatching(GuiChest gui, String keyword, boolean skipBazaarSidebar) {
        if (keyword == null || keyword.trim().isEmpty() || mc.playerController == null) return false;
        ContainerChest container = getChestContainer(gui);
        if (container == null) return false;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return false;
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
        if (mc.thePlayer == null || mc.thePlayer.inventory == null || keyword == null || keyword.trim().isEmpty()) return 0;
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
        ContainerChest container = getChestContainer(gui);
        if (container == null) return;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return;
        String title = getChestTitle(gui).toLowerCase(Locale.ROOT);

        if (config.bazaarEnabled && title.contains("bazaar")) {
            profitableBazaarSlots.clear();
            int limit = Math.min(inv.getSizeInventory(), container.inventorySlots.size());
            for (int i = 0; i < limit; i++) {
                Slot slot = container.getSlot(i);
                if (slot != null && slot.getHasStack()) {
                    ItemStack stack = slot.getStack();
                    if (stack == null) continue;
                    List<String> lore = safeGetTooltip(stack);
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
        if (lore == null) return;
        String name = strip(rawName).trim();
        if (name.isEmpty()) return;

        double buyPrice = -1;
        double sellPrice = -1;
        double volume = 0;

        for (String line : lore) {
            if (line == null) continue;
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
                if (bazaarFlips.size() > 300) bazaarFlips.clear();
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
            ContainerChest container = getChestContainer(gui);
            if (container != null) {
                IInventory inv = container.getLowerChestInventory();
                if (inv != null) {
                    int rows = inv.getSizeInventory() / 9;
                    int guiLeft = (gui.width - 176) / 2;
                    int guiTop = (gui.height - (114 + rows * 18)) / 2;

                    if (config.bazaarEnabled && !profitableBazaarSlots.isEmpty()) {
                        for (Integer idx : profitableBazaarSlots) {
                            if (idx != null && idx >= 0 && idx < container.inventorySlots.size()) {
                                Slot slot = container.getSlot(idx);
                                if (slot != null) {
                                    drawSlotBorder(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 0xCC00FF00);
                                }
                            }
                        }
                    }

                    if (config.ahSniperEnabled && !snipeSlots.isEmpty()) {
                        for (Integer idx : snipeSlots) {
                            if (idx != null && idx >= 0 && idx < container.inventorySlots.size()) {
                                Slot slot = container.getSlot(idx);
                                if (slot != null) {
                                    drawSlotBorder(guiLeft + slot.xDisplayPosition, guiTop + slot.yDisplayPosition, 0xCC00FF88);
                                }
                            }
                        }
                    }
                }
            }
        }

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
                    config.hudX = Math.max(4, Math.min(Math.max(4, event.gui.width - 80), mx - dragOffsetX));
                    config.hudY = Math.max(4, Math.min(Math.max(4, event.gui.height - 30), my - dragOffsetY));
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

        int limit = Math.min(inv.getSizeInventory(), container.inventorySlots.size());
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < limit; i++) {
                Slot slot = container.getSlot(i);
                if (slot == null || !slot.getHasStack()) continue;
                ItemStack stack = slot.getStack();
                if (stack == null) continue;
                List<String> lore = safeGetTooltip(stack);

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
                } else if (prices.size() >= 2 && binPrice <= prices.get(0) + 0.001) {
                    double secondLowest = prices.get(1);
                    double taxMult = 1.0 - (config.ahTaxPercent / 100.0);
                    double netResell = secondLowest * taxMult;
                    double profitCoins = netResell - binPrice;
                    double discountPct = (profitCoins / secondLowest) * 100.0;

                    if (profitCoins > 0 && discountPct >= config.ahSnipeThresholdPercent) {
                        snipeSlots.add(i);
                        String alertKey = key + "@" + (long) binPrice;
                        if (!alertedAuctions.contains(alertKey)) {
                            alertedAuctions.add(alertKey);
                            mc.thePlayer.playSound("note.pling", 1.0F, 2.0F);
                            ChatComponentText msg = new ChatComponentText(
                                    EnumChatFormatting.GREEN + "[AH SNIPE] " + EnumChatFormatting.YELLOW + strip(stack.getDisplayName())
                                            + EnumChatFormatting.WHITE + " | BIN: " + formatCoins(binPrice)
                                            + " | 2nd: " + formatCoins(secondLowest)
                                            + EnumChatFormatting.GREEN + " (+" + formatCoins(profitCoins)
                                            + EnumChatFormatting.AQUA + String.format(Locale.US, " / %.1f%%)", discountPct)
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
        if (lore == null) return "COMMON";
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

        if (mc.thePlayer.posY < 1.0) {
            config.farmingEnabled = false;
            releaseMovementKeys();
            sendMsg(EnumChatFormatting.RED + "Farming Macro paused (void fall detected).");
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
        mc.thePlayer.rotationPitch = Math.max(-90.0F, Math.min(90.0F, config.farmPitch));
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
            boolean foundCloseTitanium = false;

            for (int x = -r; x <= r; x++) {
                for (int y = -5; y <= 6; y++) {
                    for (int z = -r; z <= r; z++) {
                        BlockPos pos = new BlockPos(px + x, py + y, pz + z);
                        if (!mc.theWorld.isBlockLoaded(pos)) continue;
                        IBlockState state = mc.theWorld.getBlockState(pos);
                        if (isTargetMiningBlock(state, "TITANIUM")) {
                            cachedEspBlocks.add(new EspBlock(pos, ESP_TITANIUM));
                            if (x * x + y * y + z * z <= 49) foundCloseTitanium = true;
                        } else if (isTargetMiningBlock(state, "GEMSTONE")) {
                            cachedEspBlocks.add(new EspBlock(pos, ESP_GEMSTONE));
                        } else if (isTargetMiningBlock(state, "MITHRIL")) {
                            cachedEspBlocks.add(new EspBlock(pos, ESP_MITHRIL));
                        }
                    }
                }
            }

            if (foundCloseTitanium && config.hotmTitaniumAlertSound
                    && System.currentTimeMillis() - lastTitaniumPingMs > 8000L) {
                lastTitaniumPingMs = System.currentTimeMillis();
                mc.thePlayer.playSound("random.orb", 0.6F, 1.35F);
            }
        }

        if (config.miningAutoMine && !config.hotmEnabled && !config.farmingEnabled) {
            boolean shouldMine = false;
            if (mc.currentScreen == null && mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                    && mc.objectMouseOver.getBlockPos() != null
                    && mc.theWorld.isBlockLoaded(mc.objectMouseOver.getBlockPos())) {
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
        if (state == null) return false;
        Block b = state.getBlock();
        int meta = b.getMetaFromState(state);
        boolean isGemBlock = (b == Blocks.stained_glass || b == Blocks.stained_glass_pane);
        boolean isMithril = (b == Blocks.prismarine)
                || (b == Blocks.wool && (meta == 3 || meta == 7))
                || (b == Blocks.stained_hardened_clay && meta == 9);
        boolean isTitanium = (b == Blocks.stone && state.getValue(BlockStone.VARIANT) == BlockStone.EnumType.DIORITE_SMOOTH);
        boolean isHardStone = (b == Blocks.stone && state.getValue(BlockStone.VARIANT) == BlockStone.EnumType.STONE);

        if ("GEM_RUBY".equals(filter)) return isGemBlock && meta == 14;
        if ("GEM_AMBER".equals(filter)) return isGemBlock && meta == 1;
        if ("GEM_SAPPHIRE".equals(filter)) return isGemBlock && meta == 3;
        if ("GEM_JADE".equals(filter)) return isGemBlock && meta == 5;
        if ("GEM_AMETHYST".equals(filter)) return isGemBlock && meta == 10;
        if ("GEM_TOPAZ".equals(filter)) return isGemBlock && meta == 4;
        if ("GEM_JASPER".equals(filter)) return isGemBlock && meta == 2;
        if ("GEMSTONE".equals(filter)) return isGemBlock;
        if ("MITHRIL".equals(filter)) return isMithril;
        if ("TITANIUM".equals(filter)) return isTitanium;
        if ("HARD_STONE".equals(filter)) return isHardStone;
        return isGemBlock || isMithril || isTitanium;
    }

    private boolean isValidMiningTargetForComm(IBlockState state, String commType) {
        if (isTargetMiningBlock(state, commType)) return true;
        if ("TITANIUM".equals(commType) && isTargetMiningBlock(state, "MITHRIL")) return true;
        if ("MITHRIL".equals(commType) && config.hotmPrioritizeTitanium && isTargetMiningBlock(state, "TITANIUM")) return true;
        return false;
    }

    private double getMithrilWeight(IBlockState state) {
        if (state == null) return 0.0;
        Block b = state.getBlock();
        if (b == Blocks.stone && state.getValue(BlockStone.VARIANT) == BlockStone.EnumType.DIORITE_SMOOTH) {
            return -10.0;
        }
        int meta = b.getMetaFromState(state);
        boolean isLightBlueWool = (b == Blocks.wool && meta == 3);
        boolean isPrismarine = (b == Blocks.prismarine);
        boolean isFastMithril = (b == Blocks.wool && meta == 7) || (b == Blocks.stained_hardened_clay && meta == 9);

        String mode = config.hotmMithrilMode == null ? "fast" : config.hotmMithrilMode.toLowerCase(Locale.ROOT);
        if ("xp".equals(mode)) {
            if (isLightBlueWool) return -3.0;
            if (isPrismarine) return -1.5;
            if (isFastMithril) return 0.5;
        } else if ("fast".equals(mode)) {
            if (isFastMithril) return -2.5;
            if (isPrismarine) return -1.0;
            if (isLightBlueWool) return 1.5;
        } else {
            if (isLightBlueWool) return -1.2;
            if (isPrismarine) return -0.6;
        }
        return 0.0;
    }

    // =========================================================================
    // CHAT EVENTS (SIGN SPAM FILTER + PROFIT TRACKER + AUTO HOTM + EVENTS)
    // =========================================================================
    @SubscribeEvent
    public void onChatReceived(ClientChatReceivedEvent event) {
        if (event.message == null) return;
        String clean = strip(event.message.getUnformattedText()).toLowerCase(Locale.ROOT);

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
            } else if (clean.contains("don't have enough coins")
                    || clean.contains("not enough coins")
                    || clean.contains("cannot afford")) {
                emergencyStopAll("AutoBZ stopped (not enough coins).");
                return;
            } else if (clean.contains("don't have enough space") || clean.contains("inventory is full")) {
                if (abcState == AbcState.BUY_MATERIAL) {
                    if (mc.currentScreen != null && mc.thePlayer != null) mc.thePlayer.closeScreen();
                    transitionAbcState(AbcState.OPEN_CRAFT, 8);
                }
            } else if (clean.contains("escrow refunded")) {
                abcStateTicks = 0;
                abcTickCooldown = 15;
            }
        }

        // Dwarven Events, Sky Mall Buffs, Powder & Ability Tracking
        if (config.hotmEnabled || config.miningEnabled) {
            if (clean.contains("2x powder") && (clean.contains("started") || clean.contains("event"))) {
                activeDwarvenEvent = "2x Powder";
                activeWindDirection = "";
                dwarvenEventExpireMs = System.currentTimeMillis() + 900000L;
                sendMsg(EnumChatFormatting.AQUA + "[HOTM Event] 2x Powder is ACTIVE!");
            } else if (clean.contains("gone with the wind") && (clean.contains("started") || clean.contains("wind"))) {
                activeDwarvenEvent = "Gone with the Wind";
                dwarvenEventExpireMs = System.currentTimeMillis() + 900000L;
            } else if (clean.contains("goblin raid") && clean.contains("started")) {
                activeDwarvenEvent = "Goblin Raid";
                activeWindDirection = "";
                dwarvenEventExpireMs = System.currentTimeMillis() + 300000L;
            } else if (clean.contains("raffle") && clean.contains("started")) {
                activeDwarvenEvent = "Raffle";
                activeWindDirection = "";
                dwarvenEventExpireMs = System.currentTimeMillis() + 300000L;
            } else if (clean.contains("event has ended") || clean.contains("2x powder has ended")) {
                activeDwarvenEvent = "";
                activeWindDirection = "";
                dwarvenEventExpireMs = 0L;
            }

            if (clean.contains("the wind has changed direction")) {
                activeDwarvenEvent = "Gone with the Wind";
                dwarvenEventExpireMs = System.currentTimeMillis() + 300000L;
            }

            if (clean.contains("new day") && clean.contains("sky mall")) {
                if (clean.contains("-20%") && clean.contains("cooldown")) {
                    pickaxeAbilityCooldownMs = 98000L;
                } else {
                    pickaxeAbilityCooldownMs = 122000L;
                }
            }

            if (clean.contains("powder") && !clean.contains("2x powder")) {
                Matcher pm = POWDER_PATTERN.matcher(clean);
                if (pm.find()) {
                    try {
                        long amt = Long.parseLong(pm.group(1).replace(",", ""));
                        if (amt > 0 && amt < 500000L) hotmSessionPowder += amt;
                    } catch (NumberFormatException ignored) {}
                }
            }

            if (clean.contains("is now available!")
                    && (clean.contains("mining speed") || clean.contains("pickobulus")
                    || clean.contains("vein seeker") || clean.contains("maniac miner")
                    || clean.contains("sheer force") || clean.contains("gemstone infusion"))) {
                pickaxeAbilityReady = true;
            } else if (clean.contains("used your")
                    && (clean.contains("mining speed") || clean.contains("pickobulus")
                    || clean.contains("vein seeker") || clean.contains("maniac miner")
                    || clean.contains("sheer force") || clean.contains("gemstone infusion"))) {
                pickaxeAbilityReady = false;
                lastPickaxeAbilityMs = System.currentTimeMillis();
            }
        }

        if (!config.hotmEnabled || mc.thePlayer == null || mc.theWorld == null) return;

        // Treasure chest uncovered during Powder Grinding or Chest Looter commission
        boolean chestHunting = config.hotmPowderGrindMode || "CHEST_LOOTER".equals(activeCommType);
        if (chestHunting && clean.contains("you uncovered a treasure chest")) {
            BlockPos chest = findNearestTreasureChest(8);
            if (chest != null) {
                hotmTargetChest = chest;
                hotmChestTicks = 0;
                hotmChestStuckTicks = 0;
                hotmState = HotmState.LOOT_CHEST;
                releaseMovementKeys();
                sendMsg(EnumChatFormatting.GOLD + "[HOTM] Treasure chest detected! Looting...");
                return;
            }
        } else if (hotmState == HotmState.LOOT_CHEST
                && (clean.contains("successfully picked the lock") || clean.contains("you have already looted")
                || clean.contains("chest disappeared"))) {
            if (hotmTargetChest != null) addLootedChest(hotmTargetChest);
            hotmTargetChest = null;
            hotmChestStuckTicks = 0;
            releaseMovementKeys();
            hotmState = HotmState.POWDER_GRIND;
            return;
        }

        // Commission completion & HOTM level up
        if (clean.contains("commission complete") || (clean.contains("completed your") && clean.contains("commission"))) {
            hotmCommsCompleted++;
            hotmCommsSinceUpgrade++;
            sendMsg(EnumChatFormatting.GREEN + "[AutoHOTM] Commission #" + hotmCommsCompleted + " complete! Claiming...");
            if (config.hotmAutoSpendPowder && hotmCommsSinceUpgrade >= Math.max(1, config.hotmUpgradeEveryNComms)) {
                pendingHotmUpgrade = true;
                hotmCommsSinceUpgrade = 0;
            }
            hotmState = HotmState.CLAIM_COMMISSION;
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            hotmTargetBlock = null;
            hotmSeekBlock = null;
            releaseMovementKeys();
        } else if (clean.contains("heart of the mountain") && (clean.contains("tier") || clean.contains("level up"))) {
            sendMsg(EnumChatFormatting.LIGHT_PURPLE + "[AutoHOTM] HOTM Level-Up detected! Scheduling /hotm unlock...");
            pendingHotmUpgrade = true;
        } else if (clean.contains("you died") || clean.contains("warped to the hub")) {
            emergencyStopAll("AutoHOTM paused (death or warp to hub detected).");
        }
    }

    // =========================================================================
    // MODULE 6: AUTO HOTM & COMMISSION BOT (v6.4.0)
    // =========================================================================
    private void tickAutoHOTM() {
        if (hotmStartTimeMs == 0L) hotmStartTimeMs = System.currentTimeMillis();

        if (dwarvenEventExpireMs > 0L && System.currentTimeMillis() > dwarvenEventExpireMs) {
            activeDwarvenEvent = "";
            activeWindDirection = "";
            dwarvenEventExpireMs = 0L;
        }

        // Periodically refresh live commission progress & Gone with the Wind direction (every 20 ticks)
        if (hotmState == HotmState.EXECUTE_MINING || hotmState == HotmState.EXECUTE_COMBAT
                || hotmState == HotmState.SEEK_VEIN || hotmState == HotmState.NAVIGATE_ZONE
                || hotmState == HotmState.POWDER_GRIND) {
            hotmHudRefreshTicks++;
            if (hotmHudRefreshTicks >= 20) {
                hotmHudRefreshTicks = 0;
                purgeExpiredBlacklistedBlocks();
                parseWindDirectionFromScoreboard();
                if (!config.hotmPowderGrindMode) {
                    refreshActiveCommissionProgress();
                }
            }
        }

        if (hotmTickCooldown > 0) {
            hotmTickCooldown--;
            return;
        }

        // Smart Full-Inventory Handling
        if (mc.thePlayer.inventory.getFirstEmptyStack() == -1
                && hotmState != HotmState.CLAIM_COMMISSION
                && hotmState != HotmState.NAVIGATE_EMISSARY
                && hotmState != HotmState.UNLOCK_HOTM_TREE) {
            if (config.hotmDropJunk && mc.currentScreen == null && dropOneJunkStack()) {
                hotmTickCooldown = 4;
                return;
            }
            if (!config.hotmIgnoreFullInv) {
                emergencyStopAll("AutoHOTM paused (inventory full). Use /fpmod hotm ignorefull on or dropjunk on.");
                return;
            }
        }

        // Scheduled /hotm unlock or powder spending
        if (pendingHotmUpgrade && mc.currentScreen == null
                && hotmState != HotmState.CLAIM_COMMISSION
                && hotmState != HotmState.NAVIGATE_EMISSARY
                && hotmState != HotmState.UNLOCK_HOTM_TREE) {
            hotmState = HotmState.UNLOCK_HOTM_TREE;
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            hotmTreeScrolled = false;
            releaseMovementKeys();
            mc.thePlayer.sendChatMessage("/hotm");
            pendingHotmUpgrade = false;
            hotmTickCooldown = 25;
            return;
        }

        switch (hotmState) {
            case SCAN_COMMISSIONS:
                handleScanCommissionsState();
                break;

            case NAVIGATE_ZONE:
                handleNavigateZoneState();
                break;

            case SEEK_VEIN:
                handleSeekVeinState();
                break;

            case EXECUTE_MINING:
                handleExecuteMiningState();
                break;

            case EXECUTE_COMBAT:
                handleExecuteCombatState();
                break;

            case POWDER_GRIND:
                handlePowderGrindState();
                break;

            case LOOT_CHEST:
                handleLootChestState();
                break;

            case CLAIM_COMMISSION:
                handleClaimCommissionState();
                break;

            case NAVIGATE_EMISSARY:
                handleNavigateEmissaryState();
                break;

            case UNLOCK_HOTM_TREE:
                hotmGuiWaitTicks++;
                if (hotmGuiWaitTicks > 140) {
                    if (mc.currentScreen instanceof GuiChest) mc.thePlayer.closeScreen();
                    hotmGuiClicks = 0;
                    hotmGuiWaitTicks = 0;
                    hotmTreeScrolled = false;
                    hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
                } else if (mc.currentScreen instanceof GuiChest) {
                    boolean finished = handleHotmTreeGui((GuiChest) mc.currentScreen);
                    if (finished) {
                        hotmGuiClicks = 0;
                        hotmGuiWaitTicks = 0;
                        hotmTreeScrolled = false;
                        hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
                        hotmTickCooldown = 10;
                    } else {
                        hotmTickCooldown = 12;
                    }
                } else if (hotmGuiWaitTicks > 35) {
                    hotmGuiClicks = 0;
                    hotmGuiWaitTicks = 0;
                    hotmTreeScrolled = false;
                    hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
                }
                break;

            default:
                break;
        }
    }

    private void blacklistBlock(BlockPos pos, long durationMs) {
        if (pos == null) return;
        if (blacklistedBlocks.size() > 128) purgeExpiredBlacklistedBlocks();
        if (blacklistedBlocks.size() > 128) blacklistedBlocks.clear();
        blacklistedBlocks.put(pos, Long.valueOf(System.currentTimeMillis() + durationMs));
    }

    private boolean isBlockBlacklisted(BlockPos pos) {
        if (pos == null) return false;
        Long until = blacklistedBlocks.get(pos);
        if (until == null) return false;
        if (System.currentTimeMillis() > until.longValue()) {
            blacklistedBlocks.remove(pos);
            return false;
        }
        return true;
    }

    private void purgeExpiredBlacklistedBlocks() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, Long>> it = blacklistedBlocks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Long> e = it.next();
            if (e.getValue() == null || now > e.getValue().longValue()) {
                it.remove();
            }
        }
    }

    private void parseWindDirectionFromScoreboard() {
        if (mc.theWorld == null) return;
        Scoreboard sb = mc.theWorld.getScoreboard();
        if (sb == null) return;
        ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
        if (obj == null) return;
        Collection<Score> scores = new ArrayList<Score>(sb.getSortedScores(obj));
        for (Score score : scores) {
            if (score == null) continue;
            ScorePlayerTeam team = sb.getPlayersTeam(score.getPlayerName());
            String clean = strip(ScorePlayerTeam.formatPlayerName(team, score.getPlayerName())).trim();
            String lower = clean.toLowerCase(Locale.ROOT);
            if (lower.contains("wind is") || lower.contains("wind:")) {
                activeDwarvenEvent = "Gone with the Wind";
                activeWindDirection = clean;
                dwarvenEventExpireMs = System.currentTimeMillis() + 60000L;
                return;
            }
        }
    }

    private void refreshActiveCommissionProgress() {
        List<CommissionTask> fresh = new ArrayList<CommissionTask>();
        parseActiveCommissionsFromHudInto(fresh);
        if (fresh.isEmpty()) return;

        trackedCommissions.clear();
        trackedCommissions.addAll(fresh);

        for (CommissionTask t : fresh) {
            if (t.type.equals(activeCommType) && t.zone.equals(activeCommZone)) {
                activeComm = t;
                if (t.complete) {
                    sendMsg(EnumChatFormatting.GREEN + "[AutoHOTM] Active commission reached 100%! Claiming...");
                    hotmState = HotmState.CLAIM_COMMISSION;
                    hotmGuiClicks = 0;
                    hotmGuiWaitTicks = 0;
                    hotmTargetBlock = null;
                    hotmSeekBlock = null;
                    releaseMovementKeys();
                }
                return;
            }
        }
    }

    private void handleScanCommissionsState() {
        trackedCommissions.clear();
        if (mc.currentScreen instanceof GuiChest) {
            GuiChest openGui = (GuiChest) mc.currentScreen;
            if (!hasLoadedItems(openGui)) {
                hotmTickCooldown = 5;
                return;
            }
            String title = getChestTitle(openGui).toLowerCase(Locale.ROOT);
            if (title.contains("commission") || title.contains("emissary") || title.contains("king")) {
                parseCommissionFromGui(openGui, trackedCommissions);
            } else {
                mc.thePlayer.closeScreen();
                hotmTickCooldown = 6;
                return;
            }
        }
        parseActiveCommissionsFromHudInto(trackedCommissions);

        for (CommissionTask task : trackedCommissions) {
            if (task.complete) {
                if (mc.currentScreen instanceof GuiChest) {
                    String title = getChestTitle((GuiChest) mc.currentScreen).toLowerCase(Locale.ROOT);
                    if (title.contains("commission") || title.contains("emissary") || title.contains("king")) {
                        handleCommissionGui((GuiChest) mc.currentScreen);
                        hotmTickCooldown = 10;
                        return;
                    }
                }
                if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                hotmGuiClicks = 0;
                hotmGuiWaitTicks = 0;
                hotmState = HotmState.CLAIM_COMMISSION;
                hotmTickCooldown = 10;
                return;
            }
        }

        CommissionTask best = selectBestCommission();
        if (best != null) {
            activeComm = best;
            activeCommType = best.type;
            activeCommZone = best.zone;
            activeRouteNodeIndex = 0;
            hotmScanRetries = 0;
            hotmStuckTicks = 0;
            hotmCombatIdleTicks = 0;
            lastHotmX = mc.thePlayer.posX;
            lastHotmZ = mc.thePlayer.posZ;
            if (mc.currentScreen != null) mc.thePlayer.closeScreen();
            sendMsg(EnumChatFormatting.AQUA + "[AutoHOTM] Target: " + activeCommType
                    + (activeCommZone.isEmpty() ? "" : " @ " + activeCommZone)
                    + String.format(Locale.US, " (%.0f%%)", best.progressPct));
            hotmState = HotmState.NAVIGATE_ZONE;
            hotmTickCooldown = 8;
            return;
        }

        if (mc.currentScreen != null) {
            mc.thePlayer.closeScreen();
            hotmTickCooldown = 6;
            return;
        }

        hotmScanRetries++;
        if (hotmScanRetries <= 2 && useRoyalPigeon()) {
            hotmTickCooldown = 25;
        } else if (config.hotmEmissaryFallback) {
            hotmScanRetries = 0;
            hotmStuckTicks = 0;
            lastHotmX = mc.thePlayer.posX;
            lastHotmZ = mc.thePlayer.posZ;
            hotmState = HotmState.NAVIGATE_EMISSARY;
            hotmTickCooldown = 10;
        } else {
            emergencyStopAll("AutoHOTM paused (no active commission detected and no Royal Pigeon in hotbar).");
        }
    }

    private CommissionTask selectBestCommission() {
        if (trackedCommissions.isEmpty()) return null;
        CommissionTask best = null;
        double bestScore = -1e9;
        for (CommissionTask task : trackedCommissions) {
            if (task == null || task.type == null || task.type.isEmpty()) continue;
            double score = task.progressPct * 1.5;

            if (!isCombatType(task.type)) score += 15.0;
            if ("GOLDEN_GOBLIN".equals(task.type) || "CORLEONE".equals(task.type)) score -= 25.0;

            if (task.zone == null || task.zone.isEmpty()) {
                score += 20.0;
            } else {
                Waypoint wp = getFinalDestinationForZone(task.zone);
                if (wp != null) {
                    double dist = mc.thePlayer.getDistance(wp.x + 0.5, wp.y, wp.z + 0.5);
                    if (dist < 25.0) score += 35.0;
                    else score -= Math.min(30.0, dist * 0.15);
                }
            }

            if (score > bestScore) {
                bestScore = score;
                best = task;
            }
        }
        return best;
    }

    private Waypoint getFinalDestinationForZone(String zone) {
        if (zone == null || zone.isEmpty()) return null;
        List<Waypoint> route = config.zoneRoutes.get(zone);
        if (route != null && !route.isEmpty()) {
            return route.get(route.size() - 1);
        }
        return config.zoneWaypoints.get(zone);
    }

    private void handleNavigateZoneState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            return;
        }

        Waypoint targetWp = null;
        List<Waypoint> route = config.zoneRoutes.get(activeCommZone);
        if (route != null && !route.isEmpty()) {
            if (activeRouteNodeIndex >= 0 && activeRouteNodeIndex < route.size()) {
                targetWp = route.get(activeRouteNodeIndex);
            }
        } else if (!activeCommZone.isEmpty()) {
            targetWp = config.zoneWaypoints.get(activeCommZone);
        }

        if (targetWp == null) {
            releaseMovementKeys();
            enterCommissionTaskState();
            return;
        }

        double dist = mc.thePlayer.getDistance(targetWp.x + 0.5, targetWp.y, targetWp.z + 0.5);
        double arrivalDist = (route != null && activeRouteNodeIndex < route.size() - 1) ? 3.5 : 5.5;
        if (dist <= arrivalDist) {
            if (route != null && activeRouteNodeIndex + 1 < route.size()) {
                activeRouteNodeIndex++;
                hotmStuckTicks = 0;
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                return;
            }
            releaseMovementKeys();
            hotmStuckTicks = 0;
            enterCommissionTaskState();
            return;
        }

        smoothLookAt(targetWp.x + 0.5, targetWp.y + 1.2, targetWp.z + 0.5);
        if (!isSafeAhead()) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
            hotmStuckTicks += 3;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), (hotmStuckTicks / 20) % 2 == 0);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), (hotmStuckTicks / 20) % 2 == 1);
        } else {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), true);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), mc.thePlayer.isCollidedHorizontally);
        }

        double moved = Math.hypot(mc.thePlayer.posX - lastHotmX, mc.thePlayer.posZ - lastHotmZ);
        lastHotmX = mc.thePlayer.posX;
        lastHotmZ = mc.thePlayer.posZ;
        if (moved < 0.03) {
            hotmStuckTicks++;
            if (hotmStuckTicks > 35) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), true);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), (hotmStuckTicks / 15) % 2 == 0);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), (hotmStuckTicks / 15) % 2 == 1);
            }
            if (hotmStuckTicks > 110) {
                releaseMovementKeys();
                hotmStuckTicks = 0;
                if (config.hotmAutoWarp && System.currentTimeMillis() - lastWarpMs > 20000L) {
                    lastWarpMs = System.currentTimeMillis();
                    activeRouteNodeIndex = 0;
                    String warpCmd = isCrystalHollowsZone(activeCommZone) ? "/warp nucleus" : "/warp forge";
                    sendMsg(EnumChatFormatting.YELLOW + "[AutoHOTM] Stuck navigating - using " + warpCmd + " to reset path.");
                    mc.thePlayer.sendChatMessage(warpCmd);
                    hotmTickCooldown = 40;
                } else {
                    sendMsg(EnumChatFormatting.YELLOW + "[AutoHOTM] Stuck navigating to " + activeCommZone + " - starting task here.");
                    enterCommissionTaskState();
                }
            }
        } else {
            hotmStuckTicks = 0;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), false);
        }
    }

    private void handleSeekVeinState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            return;
        }
        boolean powderLike = config.hotmPowderGrindMode || "CHEST_LOOTER".equals(activeCommType);
        String targetFilter = powderLike ? "HARD_STONE" : activeCommType;
        BlockPos immediate = findBestMiningBlock(targetFilter, 4);
        if (immediate == null && "TITANIUM".equals(targetFilter)) {
            immediate = findBestMiningBlock("MITHRIL", 4);
        }
        if (immediate != null) {
            releaseMovementKeys();
            hotmTargetBlock = immediate;
            hotmSeekBlock = null;
            hotmStuckTicks = 0;
            hotmState = powderLike ? HotmState.POWDER_GRIND : HotmState.EXECUTE_MINING;
            return;
        }

        boolean invalidSeek = (hotmSeekBlock == null)
                || isBlockBlacklisted(hotmSeekBlock)
                || !mc.theWorld.isBlockLoaded(hotmSeekBlock)
                || !isValidMiningTargetForComm(mc.theWorld.getBlockState(hotmSeekBlock), targetFilter)
                || !isBlockExposed(hotmSeekBlock)
                || mc.thePlayer.getDistanceSq(hotmSeekBlock) > 400.0;

        if (invalidSeek) {
            hotmSeekBlock = findNearestExposedVein(targetFilter, 18);
            if (hotmSeekBlock == null && "TITANIUM".equals(targetFilter)) {
                hotmSeekBlock = findNearestExposedVein("MITHRIL", 18);
            }
        }

        if (hotmSeekBlock == null) {
            releaseMovementKeys();
            hotmStuckTicks = 0;
            if (!powderLike && !activeCommZone.isEmpty() && getFinalDestinationForZone(activeCommZone) != null) {
                activeRouteNodeIndex = 0;
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                hotmState = HotmState.NAVIGATE_ZONE;
            } else {
                hotmState = powderLike ? HotmState.POWDER_GRIND : HotmState.EXECUTE_MINING;
            }
            hotmTickCooldown = 15;
            return;
        }

        smoothLookAt(hotmSeekBlock.getX() + 0.5, hotmSeekBlock.getY() + 0.5, hotmSeekBlock.getZ() + 0.5);
        if (!isSafeAhead()) {
            releaseMovementKeys();
            blacklistBlock(hotmSeekBlock, 20000L);
            hotmSeekBlock = null;
            hotmStuckTicks = 0;
            hotmTickCooldown = 8;
            return;
        }
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), true);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), mc.thePlayer.isCollidedHorizontally);

        double moved = Math.hypot(mc.thePlayer.posX - lastHotmX, mc.thePlayer.posZ - lastHotmZ);
        lastHotmX = mc.thePlayer.posX;
        lastHotmZ = mc.thePlayer.posZ;
        if (moved < 0.03) {
            hotmStuckTicks++;
            if (hotmStuckTicks > 45) {
                releaseMovementKeys();
                blacklistBlock(hotmSeekBlock, 20000L);
                hotmSeekBlock = null;
                hotmStuckTicks = 0;
                hotmTickCooldown = 8;
            }
        } else {
            hotmStuckTicks = 0;
        }
    }

    private void handleExecuteMiningState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            return;
        }
        equipBestMiningTool();
        tryTriggerPickaxeAbility();

        // Prioritize Titanium when spawned within reach during Titanium or Mithril commissions
        boolean wantTitanium = "TITANIUM".equals(activeCommType)
                || ("MITHRIL".equals(activeCommType) && config.hotmPrioritizeTitanium);
        if (wantTitanium) {
            BlockPos ti = findBestMiningBlock("TITANIUM", 5);
            if (ti != null && !ti.equals(hotmTargetBlock)) {
                hotmTargetBlock = ti;
                hotmMiningTicks = 0;
                if (config.hotmTitaniumAlertSound && System.currentTimeMillis() - lastTitaniumPingMs > 6000L) {
                    lastTitaniumPingMs = System.currentTimeMillis();
                    mc.thePlayer.playSound("random.orb", 0.6F, 1.35F);
                }
            }
        }

        if (hotmTargetBlock != null && hotmMiningTicks > 160) {
            // Blacklist stuck/unbreakable block so we don't immediately re-pick it
            blacklistBlock(hotmTargetBlock, 18000L);
            hotmTargetBlock = null;
            hotmMiningTicks = 0;
        }

        boolean invalidTarget = (hotmTargetBlock == null)
                || isBlockBlacklisted(hotmTargetBlock)
                || !mc.theWorld.isBlockLoaded(hotmTargetBlock)
                || !isValidMiningTargetForComm(mc.theWorld.getBlockState(hotmTargetBlock), activeCommType)
                || !hasLineOfSight(hotmTargetBlock)
                || eyeDistanceSqToBlock(hotmTargetBlock) > 20.25;

        if (invalidTarget) {
            hotmMiningTicks = 0;
            hotmTargetBlock = findBestMiningBlock(activeCommType, 5);
            if (hotmTargetBlock == null && "TITANIUM".equals(activeCommType)) {
                hotmTargetBlock = findBestMiningBlock("MITHRIL", 5);
            }
        }

        if (hotmTargetBlock != null) {
            hotmMiningTicks++;
            boolean aimed = smoothLookAt(hotmTargetBlock.getX() + 0.5, hotmTargetBlock.getY() + 0.5, hotmTargetBlock.getZ() + 0.5);
            boolean lookingAtTarget = mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                    && hotmTargetBlock.equals(mc.objectMouseOver.getBlockPos());
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), aimed || lookingAtTarget);
        } else {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
            BlockPos nextVein = findNearestExposedVein(activeCommType, 18);
            if (nextVein == null && "TITANIUM".equals(activeCommType)) {
                nextVein = findNearestExposedVein("MITHRIL", 18);
            }
            if (nextVein != null) {
                hotmSeekBlock = nextVein;
                hotmStuckTicks = 0;
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                hotmState = HotmState.SEEK_VEIN;
            } else {
                hotmTickCooldown = 10;
            }
        }
    }

    private void handleExecuteCombatState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            return;
        }
        equipBestWeapon();
        hotmTargetMob = findNearestTargetMob(activeCommType, 20.0);
        if (hotmTargetMob != null && hotmTargetMob.isEntityAlive()) {
            hotmCombatIdleTicks = 0;
            smoothLookAt(hotmTargetMob.posX, hotmTargetMob.posY + hotmTargetMob.getEyeHeight() * 0.6, hotmTargetMob.posZ);
            double dist = mc.thePlayer.getDistanceToEntity(hotmTargetMob);
            if (dist <= 3.8) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), false);
                mc.thePlayer.swingItem();
                mc.playerController.attackEntity(mc.thePlayer, hotmTargetMob);
                hotmTickCooldown = 4;
            } else {
                boolean shouldWalk = isSafeAhead();
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), shouldWalk);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), shouldWalk && mc.thePlayer.isCollidedHorizontally);
            }
        } else {
            releaseMovementKeys();
            hotmCombatIdleTicks++;
            if (hotmCombatIdleTicks > 80) {
                hotmCombatIdleTicks = 0;
                Waypoint wp = getFinalDestinationForZone(activeCommZone);
                if (wp != null && mc.thePlayer.getDistance(wp.x + 0.5, wp.y, wp.z + 0.5) > 8.0) {
                    activeRouteNodeIndex = 0;
                    lastHotmX = mc.thePlayer.posX;
                    lastHotmZ = mc.thePlayer.posZ;
                    hotmState = HotmState.NAVIGATE_ZONE;
                } else {
                    mc.thePlayer.rotationYaw = wrapAngle(mc.thePlayer.rotationYaw + 45.0F);
                }
            }
        }
    }

    private void handlePowderGrindState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            return;
        }
        BlockPos chest = findNearestTreasureChest(7);
        if (chest != null) {
            hotmTargetChest = chest;
            hotmChestTicks = 0;
            hotmChestStuckTicks = 0;
            lastHotmX = mc.thePlayer.posX;
            lastHotmZ = mc.thePlayer.posZ;
            releaseMovementKeys();
            hotmState = HotmState.LOOT_CHEST;
            return;
        }

        equipBestMiningTool();
        tryTriggerPickaxeAbility();

        if (hotmTargetBlock != null && hotmMiningTicks > 80) {
            blacklistBlock(hotmTargetBlock, 15000L);
            hotmTargetBlock = null;
            hotmMiningTicks = 0;
        }

        boolean invalidTarget = (hotmTargetBlock == null)
                || isBlockBlacklisted(hotmTargetBlock)
                || !mc.theWorld.isBlockLoaded(hotmTargetBlock)
                || !isTargetMiningBlock(mc.theWorld.getBlockState(hotmTargetBlock), "HARD_STONE")
                || !hasLineOfSight(hotmTargetBlock)
                || eyeDistanceSqToBlock(hotmTargetBlock) > 20.25;

        if (invalidTarget) {
            hotmMiningTicks = 0;
            hotmTargetBlock = findBestMiningBlock("HARD_STONE", 5);
        }

        if (hotmTargetBlock != null) {
            hotmMiningTicks++;
            boolean aimed = smoothLookAt(hotmTargetBlock.getX() + 0.5, hotmTargetBlock.getY() + 0.5, hotmTargetBlock.getZ() + 0.5);
            boolean lookingAtTarget = mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                    && hotmTargetBlock.equals(mc.objectMouseOver.getBlockPos());
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), aimed || lookingAtTarget);
        } else {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
            BlockPos nextVein = findNearestExposedVein("HARD_STONE", 16);
            if (nextVein != null) {
                hotmSeekBlock = nextVein;
                hotmStuckTicks = 0;
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                hotmState = HotmState.SEEK_VEIN;
            } else {
                hotmTickCooldown = 6;
            }
        }
    }

    private void handleLootChestState() {
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            mc.thePlayer.closeScreen();
            if (hotmTargetChest != null) addLootedChest(hotmTargetChest);
            hotmTargetChest = null;
            hotmChestStuckTicks = 0;
            hotmState = HotmState.POWDER_GRIND;
            hotmTickCooldown = 6;
            return;
        }

        if (hotmTargetChest == null || !mc.theWorld.isBlockLoaded(hotmTargetChest)
                || !(mc.theWorld.getTileEntity(hotmTargetChest) instanceof TileEntityChest)) {
            if (hotmTargetChest != null) addLootedChest(hotmTargetChest);
            hotmTargetChest = null;
            hotmChestStuckTicks = 0;
            releaseMovementKeys();
            hotmState = HotmState.POWDER_GRIND;
            return;
        }

        hotmChestTicks++;
        if (hotmChestTicks > 100) {
            addLootedChest(hotmTargetChest);
            hotmTargetChest = null;
            hotmChestStuckTicks = 0;
            releaseMovementKeys();
            hotmState = HotmState.POWDER_GRIND;
            return;
        }

        double eyeDistSq = eyeDistanceSqToBlock(hotmTargetChest);
        if (eyeDistSq > 14.44) {
            smoothLookAt(hotmTargetChest.getX() + 0.5, hotmTargetChest.getY() + 0.5, hotmTargetChest.getZ() + 0.5);
            boolean safe = isSafeAhead();
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), safe);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), safe && mc.thePlayer.isCollidedHorizontally);

            double moved = Math.hypot(mc.thePlayer.posX - lastHotmX, mc.thePlayer.posZ - lastHotmZ);
            lastHotmX = mc.thePlayer.posX;
            lastHotmZ = mc.thePlayer.posZ;
            if (!safe || moved < 0.03) {
                hotmChestStuckTicks++;
                if (hotmChestStuckTicks > 35) {
                    addLootedChest(hotmTargetChest);
                    hotmTargetChest = null;
                    hotmChestStuckTicks = 0;
                    releaseMovementKeys();
                    hotmState = HotmState.POWDER_GRIND;
                }
            } else {
                hotmChestStuckTicks = 0;
            }
            return;
        }

        releaseMovementKeys();
        hotmChestStuckTicks = 0;
        double sweepX = Math.sin(hotmChestTicks * 0.35) * 0.25;
        double sweepY = Math.cos(hotmChestTicks * 0.25) * 0.18;
        smoothLookAt(hotmTargetChest.getX() + 0.5 + sweepX, hotmTargetChest.getY() + 0.5 + sweepY, hotmTargetChest.getZ() + 0.5);

        if (hotmChestTicks % 10 == 1) {
            Vec3 worldHit = new Vec3(hotmTargetChest.getX() + 0.5, hotmTargetChest.getY() + 0.85, hotmTargetChest.getZ() + 0.5);
            mc.playerController.onPlayerRightClick(
                    mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(),
                    hotmTargetChest, EnumFacing.UP, worldHit
            );
            mc.thePlayer.swingItem();
        }
    }

    private void addLootedChest(BlockPos pos) {
        if (pos == null) return;
        if (lootedChests.size() > 200) lootedChests.clear();
        lootedChests.add(pos);
    }

    private void handleClaimCommissionState() {
        hotmGuiWaitTicks++;
        if (hotmGuiWaitTicks > 120) {
            if (mc.currentScreen != null) mc.thePlayer.closeScreen();
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            activeComm = null;
            activeCommType = "";
            activeCommZone = "";
            hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
            return;
        }

        if (mc.currentScreen instanceof GuiChest) {
            GuiChest gui = (GuiChest) mc.currentScreen;
            if (!hasLoadedItems(gui)) {
                hotmTickCooldown = 4;
                return;
            }
            handleCommissionGui(gui);
            hotmTickCooldown = 14;
        } else if (mc.currentScreen != null) {
            mc.thePlayer.closeScreen();
            hotmTickCooldown = 6;
        } else {
            if (useRoyalPigeon()) {
                hotmTickCooldown = 25;
            } else if (config.hotmEmissaryFallback) {
                hotmState = HotmState.NAVIGATE_EMISSARY;
                hotmStuckTicks = 0;
                hotmGuiWaitTicks = 0;
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                hotmTickCooldown = 8;
            } else {
                emergencyStopAll("AutoHOTM paused (put Royal Pigeon in hotbar 1-9 or enable Emissary fallback).");
            }
        }
    }

    private void handleNavigateEmissaryState() {
        if (mc.currentScreen instanceof GuiChest) {
            releaseMovementKeys();
            GuiChest gui = (GuiChest) mc.currentScreen;
            if (!hasLoadedItems(gui)) {
                hotmTickCooldown = 4;
                return;
            }
            handleCommissionGui(gui);
            hotmTickCooldown = 14;
            return;
        }
        if (mc.currentScreen != null) {
            releaseMovementKeys();
            mc.thePlayer.closeScreen();
            hotmTickCooldown = 6;
            return;
        }

        Entity emissary = findNearestEmissaryNpc(28.0);
        if (emissary != null) {
            double dist = mc.thePlayer.getDistanceToEntity(emissary);
            smoothLookAt(emissary.posX, emissary.posY + 1.4, emissary.posZ);
            if (dist > 3.5) {
                boolean safe = isSafeAhead();
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), safe);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), safe && mc.thePlayer.isCollidedHorizontally);

                double moved = Math.hypot(mc.thePlayer.posX - lastHotmX, mc.thePlayer.posZ - lastHotmZ);
                lastHotmX = mc.thePlayer.posX;
                lastHotmZ = mc.thePlayer.posZ;
                if (moved < 0.03) {
                    hotmStuckTicks++;
                    if (hotmStuckTicks > 80) {
                        releaseMovementKeys();
                        hotmStuckTicks = 0;
                        emergencyStopAll("AutoHOTM paused (stuck walking to Emissary NPC).");
                    }
                } else {
                    hotmStuckTicks = 0;
                }
                return;
            }
            releaseMovementKeys();
            hotmStuckTicks = 0;
            mc.playerController.interactWithEntitySendPacket(mc.thePlayer, emissary);
            hotmTickCooldown = 25;
            return;
        }

        if (config.hotmEmissaryWaypoint != null) {
            Waypoint ew = config.hotmEmissaryWaypoint;
            double dist = mc.thePlayer.getDistance(ew.x + 0.5, ew.y, ew.z + 0.5);
            if (dist > 5.0) {
                smoothLookAt(ew.x + 0.5, ew.y + 1.2, ew.z + 0.5);
                boolean safe = isSafeAhead();
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), safe);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), safe && mc.thePlayer.isCollidedHorizontally);
                hotmStuckTicks++;
                if (hotmStuckTicks < 100) return;
                hotmStuckTicks = 0;
                releaseMovementKeys();
            }
        }

        if (config.hotmAutoWarp && System.currentTimeMillis() - lastWarpMs > 18000L) {
            lastWarpMs = System.currentTimeMillis();
            releaseMovementKeys();
            sendMsg(EnumChatFormatting.YELLOW + "[AutoHOTM] No Royal Pigeon - warping to /warp forge to find Emissary.");
            mc.thePlayer.sendChatMessage("/warp forge");
            hotmTickCooldown = 45;
        } else {
            emergencyStopAll("AutoHOTM paused (no Royal Pigeon and no Emissary NPC nearby; set one with /fpmod hotm setemissary).");
        }
    }

    private void enterCommissionTaskState() {
        hotmMiningTicks = 0;
        hotmStuckTicks = 0;
        hotmCombatIdleTicks = 0;
        if ("CHEST_LOOTER".equals(activeCommType)) {
            hotmState = HotmState.POWDER_GRIND;
        } else if (isCombatType(activeCommType)) {
            hotmState = HotmState.EXECUTE_COMBAT;
        } else {
            hotmState = HotmState.EXECUTE_MINING;
        }
    }

    private boolean isCombatType(String type) {
        return "GOBLIN".equals(type) || "GOLDEN_GOBLIN".equals(type) || "ICE_WALKER".equals(type)
                || "AUTOMATON".equals(type) || "SLUDGE".equals(type) || "YOG".equals(type)
                || "TREASURE_HOARDER".equals(type) || "STAR_SENTRY".equals(type)
                || "TREASURITE".equals(type) || "THYST".equals(type) || "CORLEONE".equals(type);
    }

    private boolean isCrystalHollowsZone(String zone) {
        if (zone == null || zone.isEmpty()) return false;
        return "Crystal Nucleus".equals(zone) || "Jungle".equals(zone) || "Mithril Deposits".equals(zone)
                || "Precursor Remnants".equals(zone) || "Goblin Holdout".equals(zone) || "Magma Fields".equals(zone);
    }

    private boolean isSafeAhead() {
        double yawRad = Math.toRadians(mc.thePlayer.rotationYaw);
        double lookX = -Math.sin(yawRad);
        double lookZ = Math.cos(yawRad);
        int aheadX = (int) Math.floor(mc.thePlayer.posX + lookX * 1.15);
        int aheadZ = (int) Math.floor(mc.thePlayer.posZ + lookZ * 1.15);
        int feetY = (int) Math.floor(mc.thePlayer.posY);

        BlockPos baseCheck = new BlockPos(aheadX, feetY, aheadZ);
        if (!mc.theWorld.isBlockLoaded(baseCheck)) return false;

        for (int dy = -2; dy <= 1; dy++) {
            BlockPos p = new BlockPos(aheadX, feetY + dy, aheadZ);
            if (!mc.theWorld.isBlockLoaded(p)) continue;
            Block b = mc.theWorld.getBlockState(p).getBlock();
            if (b == Blocks.lava || b == Blocks.flowing_lava) return false;
        }

        boolean hasGround = false;
        for (int dy = -1; dy >= -4; dy--) {
            BlockPos check = new BlockPos(aheadX, feetY + dy, aheadZ);
            if (!mc.theWorld.isBlockLoaded(check)) continue;
            if (!mc.theWorld.isAirBlock(check)) {
                Block b = mc.theWorld.getBlockState(check).getBlock();
                if (b != Blocks.lava && b != Blocks.flowing_lava) {
                    hasGround = true;
                    break;
                }
            }
        }
        return hasGround;
    }

    private boolean dropOneJunkStack() {
        if (mc.thePlayer == null || mc.thePlayer.inventory == null || mc.playerController == null || mc.currentScreen != null) {
            return false;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (isRawJunkItem(s)) {
                int prev = mc.thePlayer.inventory.currentItem;
                mc.thePlayer.inventory.currentItem = i;
                mc.thePlayer.dropOneItem(true);
                mc.thePlayer.inventory.currentItem = prev;
                return true;
            }
        }
        if (mc.thePlayer.inventoryContainer != null) {
            for (int i = 9; i < 36; i++) {
                ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
                if (isRawJunkItem(s)) {
                    mc.playerController.windowClick(mc.thePlayer.inventoryContainer.windowId, i, 1, 4, mc.thePlayer);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isRawJunkItem(ItemStack s) {
        if (s == null) return false;
        String n = strip(s.getDisplayName()).toLowerCase(Locale.ROOT).trim();
        if (n.contains("enchanted") || n.contains("refined") || n.contains("compressed")) return false;
        return "cobblestone".equals(n) || "stone".equals(n) || "flint".equals(n) || "gravel".equals(n);
    }

    private void equipBestMiningTool() {
        int bestSlot = -1;
        int bestPriority = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (s == null) continue;
            String n = strip(s.getDisplayName()).toLowerCase(Locale.ROOT);
            int prio = -1;
            if (n.contains("drill")) {
                int fuelPct = readDrillFuelPercent(s);
                if (fuelPct >= 0 && fuelPct < config.hotmMinFuelPercent) {
                    if (!warnedLowFuel) {
                        warnedLowFuel = true;
                        sendMsg(EnumChatFormatting.RED + "[AutoHOTM] Drill fuel low (" + fuelPct + "%)! Looking for backup tool...");
                    }
                    prio = 1;
                } else {
                    prio = 4;
                    if (fuelPct >= 0) {
                        lastFuelPct = fuelPct;
                        warnedLowFuel = false;
                    }
                }
            } else if (n.contains("gauntlet")) {
                prio = 3;
            } else if (n.contains("pickonimbus") || n.contains("pickaxe")) {
                prio = 2;
            }

            if (prio > bestPriority) {
                bestPriority = prio;
                bestSlot = i;
            }
        }

        if (bestSlot != -1) {
            mc.thePlayer.inventory.currentItem = bestSlot;
        }
    }

    private int readDrillFuelPercent(ItemStack stack) {
        List<String> lore = safeGetTooltip(stack);
        for (String line : lore) {
            String clean = strip(line).toLowerCase(Locale.ROOT);
            Matcher m = FUEL_PATTERN.matcher(clean);
            if (m.find()) {
                try {
                    double cur = Double.parseDouble(m.group(1).replace(",", ""));
                    double max = Double.parseDouble(m.group(2).replace(",", ""));
                    if (max > 0) return (int) Math.round((cur / max) * 100.0);
                } catch (NumberFormatException ignored) {}
            }
        }
        return -1;
    }

    private void equipBestWeapon() {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (s == null) continue;
            String n = strip(s.getDisplayName()).toLowerCase(Locale.ROOT);
            if (n.contains("sword") || n.contains("blade") || n.contains("fury") || n.contains("dagger")
                    || n.contains("scythe") || n.contains("katana") || n.contains("hyperion")
                    || n.contains("claymore") || n.contains("livid") || n.contains("aotd")) {
                mc.thePlayer.inventory.currentItem = i;
                return;
            }
        }
    }

    private void tryTriggerPickaxeAbility() {
        if (mc.playerController == null) return;
        long now = System.currentTimeMillis();
        if (!pickaxeAbilityReady && (now - lastPickaxeAbilityMs) < pickaxeAbilityCooldownMs) return;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null) return;
        String n = strip(held.getDisplayName()).toLowerCase(Locale.ROOT);
        if (n.contains("drill") || n.contains("gauntlet") || n.contains("pickaxe") || n.contains("pickonimbus")) {
            mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, held);
            pickaxeAbilityReady = false;
            lastPickaxeAbilityMs = now;
        }
    }

    private double eyeDistanceSqToBlock(BlockPos pos) {
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        double dx = (pos.getX() + 0.5) - eye.xCoord;
        double dy = (pos.getY() + 0.5) - eye.yCoord;
        double dz = (pos.getZ() + 0.5) - eye.zCoord;
        return dx * dx + dy * dy + dz * dz;
    }

    private boolean hasLineOfSight(BlockPos pos) {
        if (pos == null || mc.thePlayer == null || mc.theWorld == null || !mc.theWorld.isBlockLoaded(pos)) return false;
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        MovingObjectPosition mop = mc.theWorld.rayTraceBlocks(eye, center, false, true, false);
        if (mop != null && mop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && pos.equals(mop.getBlockPos())) {
            return true;
        }
        Vec3 topPt = new Vec3(pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5);
        MovingObjectPosition mopTop = mc.theWorld.rayTraceBlocks(eye, topPt, false, true, false);
        return mopTop != null && mopTop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && pos.equals(mopTop.getBlockPos());
    }

    private boolean isBlockExposed(BlockPos pos) {
        if (pos == null || !mc.theWorld.isBlockLoaded(pos)) return false;
        return mc.theWorld.isAirBlock(pos.up())
                || mc.theWorld.isAirBlock(pos.down())
                || mc.theWorld.isAirBlock(pos.north())
                || mc.theWorld.isAirBlock(pos.south())
                || mc.theWorld.isAirBlock(pos.east())
                || mc.theWorld.isAirBlock(pos.west());
    }

    private BlockPos findBestMiningBlock(String type, int radius) {
        BlockPos playerPos = mc.thePlayer.getPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (isBlockBlacklisted(pos) || !mc.theWorld.isBlockLoaded(pos)) continue;
                    double eyeDistSq = eyeDistanceSqToBlock(pos);
                    if (eyeDistSq > 20.25) continue;
                    IBlockState state = mc.theWorld.getBlockState(pos);
                    if (isTargetMiningBlock(state, type) && hasLineOfSight(pos)) {
                        double dist = Math.sqrt(eyeDistSq);
                        double weight = "MITHRIL".equals(type) ? getMithrilWeight(state) : 0.0;
                        double score = dist + weight;
                        if (score < bestScore) {
                            bestScore = score;
                            best = pos;
                        }
                    }
                }
            }
        }
        return best;
    }

    private BlockPos findNearestExposedVein(String type, int radius) {
        BlockPos playerPos = mc.thePlayer.getPosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -4; y <= 5; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (isBlockBlacklisted(pos) || !mc.theWorld.isBlockLoaded(pos)) continue;
                    IBlockState state = mc.theWorld.getBlockState(pos);
                    if (isTargetMiningBlock(state, type) && isBlockExposed(pos)) {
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

    private BlockPos findNearestTreasureChest(int radius) {
        if (mc.thePlayer == null || mc.theWorld == null) return null;
        BlockPos best = null;
        double bestDist = radius * radius;
        List<TileEntity> tiles = new ArrayList<TileEntity>(mc.theWorld.loadedTileEntityList);
        for (TileEntity te : tiles) {
            if (!(te instanceof TileEntityChest)) continue;
            BlockPos pos = te.getPos();
            if (pos == null || lootedChests.contains(pos)) continue;
            double d = mc.thePlayer.getDistanceSq(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        return best;
    }

    private Entity findNearestEmissaryNpc(double maxDist) {
        Entity best = null;
        double bestDist = maxDist;
        List<Entity> entities = new ArrayList<Entity>(mc.theWorld.loadedEntityList);
        for (Entity e : entities) {
            if (e == null || e == mc.thePlayer || e instanceof EntityArmorStand || !(e instanceof EntityLivingBase)) continue;
            double d = mc.thePlayer.getDistanceToEntity(e);
            if (d >= bestDist) continue;

            String n = safeEntityName(e).toLowerCase(Locale.ROOT);
            boolean match = matchesEmissaryName(n);
            if (!match) {
                AxisAlignedBB box = new AxisAlignedBB(e.posX - 1.2, e.posY, e.posZ - 1.2, e.posX + 1.2, e.posY + 3.0, e.posZ + 1.2);
                List<EntityArmorStand> stands = mc.theWorld.getEntitiesWithinAABB(EntityArmorStand.class, box);
                for (EntityArmorStand stand : stands) {
                    if (matchesEmissaryName(safeEntityName(stand).toLowerCase(Locale.ROOT))) {
                        match = true;
                        break;
                    }
                }
            }
            if (match) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    private boolean matchesEmissaryName(String lowerName) {
        for (String key : EMISSARY_NAMES) {
            if (lowerName.contains(key)) return true;
        }
        return false;
    }

    private void parseCommissionFromGui(GuiChest gui, List<CommissionTask> outList) {
        ContainerChest container = getChestContainer(gui);
        if (container == null) return;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null) continue;
            String itemName = strip(stack.getDisplayName());
            List<String> lore = safeGetTooltip(stack);
            StringBuilder combined = new StringBuilder(itemName);
            double pct = 0.0;
            boolean done = false;
            boolean hasProgressIndicator = false;
            for (String line : lore) {
                String clean = strip(line);
                String lower = clean.toLowerCase(Locale.ROOT);
                combined.append(" ").append(clean);
                if (lower.contains("click to claim") || lower.contains("completed") || lower.contains("100%")) {
                    done = true;
                    hasProgressIndicator = true;
                    pct = 100.0;
                } else {
                    Matcher pm = PERCENT_PATTERN.matcher(clean);
                    if (pm.find()) {
                        hasProgressIndicator = true;
                        try {
                            pct = Double.parseDouble(pm.group(1));
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }
            if (hasProgressIndicator) {
                addParsedCommission(combined.toString(), pct, done, outList);
            }
        }
    }

    private void parseActiveCommissionsFromHudInto(List<CommissionTask> outList) {
        if (mc.getNetHandler() != null && mc.getNetHandler().getPlayerInfoMap() != null) {
            Collection<NetworkPlayerInfo> infos = new ArrayList<NetworkPlayerInfo>(mc.getNetHandler().getPlayerInfoMap());
            for (NetworkPlayerInfo info : infos) {
                if (info != null && info.getDisplayName() != null) {
                    parseCommissionLine(strip(info.getDisplayName().getUnformattedText()), outList);
                }
            }
        }
        Scoreboard sb = mc.theWorld.getScoreboard();
        if (sb != null) {
            ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
            if (obj != null) {
                Collection<Score> scores = new ArrayList<Score>(sb.getSortedScores(obj));
                for (Score score : scores) {
                    if (score == null) continue;
                    ScorePlayerTeam team = sb.getPlayersTeam(score.getPlayerName());
                    String line = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
                    parseCommissionLine(strip(line), outList);
                }
            }
        }
    }

    private void parseCommissionLine(String line, List<CommissionTask> outList) {
        if (line == null || line.isEmpty()) return;
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("powder") && !lower.contains("commission") && !lower.contains("2x mithril powder")) return;

        boolean done = lower.contains("done") || lower.contains("100%");
        double pct = done ? 100.0 : -1.0;
        if (!done) {
            Matcher pm = PERCENT_PATTERN.matcher(line);
            if (pm.find()) {
                try {
                    pct = Double.parseDouble(pm.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }
        if (pct < 0.0) return;

        addParsedCommission(line, pct, done, outList);
    }

    private void addParsedCommission(String text, double pct, boolean done, List<CommissionTask> outList) {
        String lower = text.toLowerCase(Locale.ROOT);
        String type = "";
        if (lower.contains("titanium")) type = "TITANIUM";
        else if (lower.contains("mithril")) type = "MITHRIL";
        else if (lower.contains("hard stone")) type = "HARD_STONE";
        else if (lower.contains("chest looter") || (lower.contains("open") && lower.contains("chest"))) type = "CHEST_LOOTER";
        else if (lower.contains("ruby") && !lower.contains("crystal")) type = "GEM_RUBY";
        else if (lower.contains("amber") && !lower.contains("crystal")) type = "GEM_AMBER";
        else if (lower.contains("sapphire") && !lower.contains("crystal")) type = "GEM_SAPPHIRE";
        else if (lower.contains("jade") && !lower.contains("crystal")) type = "GEM_JADE";
        else if (lower.contains("amethyst") && !lower.contains("crystal")) type = "GEM_AMETHYST";
        else if (lower.contains("topaz") && !lower.contains("crystal")) type = "GEM_TOPAZ";
        else if (lower.contains("jasper") && !lower.contains("crystal")) type = "GEM_JASPER";
        else if (lower.contains("gemstone")) type = "GEMSTONE";
        else if (lower.contains("golden goblin")) type = "GOLDEN_GOBLIN";
        else if (lower.contains("goblin") && (!lower.contains("raid") || "Goblin Raid".equals(activeDwarvenEvent))) type = "GOBLIN";
        else if (lower.contains("ice walker") || lower.contains("glacite walker")) type = "ICE_WALKER";
        else if (lower.contains("treasure hoarder")) type = "TREASURE_HOARDER";
        else if (lower.contains("star sentry")) type = "STAR_SENTRY";
        else if (lower.contains("treasurite")) type = "TREASURITE";
        else if (lower.contains("thyst")) type = "THYST";
        else if (lower.contains("corleone")) type = "CORLEONE";
        else if (lower.contains("automaton")) type = "AUTOMATON";
        else if (lower.contains("sludge")) type = "SLUDGE";
        else if (lower.contains("yog")) type = "YOG";

        if (type.isEmpty()) return;

        String zone = "";
        if (lower.contains("royal mines")) zone = "Royal Mines";
        else if (lower.contains("cliffside")) zone = "Cliffside Veins";
        else if (lower.contains("lava springs")) zone = "Lava Springs";
        else if (lower.contains("rampart")) zone = "Rampart's Quarry";
        else if (lower.contains("upper mines")) zone = "Upper Mines";
        else if (lower.contains("far reserve")) zone = "Far Reserve";
        else if (lower.contains("goblin burrows")) zone = "Goblin Burrows";
        else if (lower.contains("ice wall") || "ICE_WALKER".equals(type)) zone = "Great Ice Wall";
        else if (lower.contains("jungle") || "SLUDGE".equals(type) || "GEM_AMETHYST".equals(type)) zone = "Jungle";
        else if (lower.contains("mithril deposits") || "GEM_JADE".equals(type) || "TREASURITE".equals(type)) zone = "Mithril Deposits";
        else if (lower.contains("precursor") || "AUTOMATON".equals(type) || "GEM_SAPPHIRE".equals(type)) zone = "Precursor Remnants";
        else if (lower.contains("goblin holdout") || "GEM_AMBER".equals(type)) zone = "Goblin Holdout";
        else if (lower.contains("magma fields") || "YOG".equals(type) || "GEM_TOPAZ".equals(type)) zone = "Magma Fields";
        else if (lower.contains("crystal nucleus")) zone = "Crystal Nucleus";

        for (CommissionTask existing : outList) {
            if (existing.type.equals(type) && existing.zone.equals(zone)) {
                if (pct > existing.progressPct) existing.progressPct = pct;
                if (done) existing.complete = true;
                return;
            }
        }
        outList.add(new CommissionTask(text.trim(), type, zone, pct, done));
    }

    private boolean useRoyalPigeon() {
        if (mc.currentScreen != null || mc.playerController == null) return false;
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
        if (mc.playerController == null) return;
        ContainerChest container = getChestContainer(gui);
        if (container == null) return;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return;

        String title = getChestTitle(gui).toLowerCase(Locale.ROOT);
        if (!title.contains("commission") && !title.contains("emissary") && !title.contains("king")) {
            mc.thePlayer.closeScreen();
            hotmGuiClicks = 0;
            hotmGuiWaitTicks = 0;
            hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
            return;
        }

        if (hotmGuiClicks < 6) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (stack == null) continue;
                List<String> lore = safeGetTooltip(stack);
                for (String line : lore) {
                    if (strip(line).toLowerCase(Locale.ROOT).contains("click to claim")) {
                        mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                        hotmGuiClicks++;
                        return;
                    }
                }
            }
        }

        trackedCommissions.clear();
        parseCommissionFromGui(gui, trackedCommissions);
        mc.thePlayer.closeScreen();
        hotmGuiClicks = 0;
        hotmGuiWaitTicks = 0;
        activeComm = null;
        activeCommType = "";
        activeCommZone = "";
        hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
    }

    private boolean matchesHotmPerkName(String slotDisplayName, String targetPerk) {
        if (slotDisplayName == null || targetPerk == null) return false;
        String cleanSlot = strip(slotDisplayName).trim().toLowerCase(Locale.ROOT);
        String cleanTarget = targetPerk.trim().toLowerCase(Locale.ROOT);
        if (cleanSlot.equals(cleanTarget)) return true;
        // Prevent "Mining Speed" from falsely matching "Mining Speed Boost" or "Mining Speed II"
        if (cleanSlot.startsWith(cleanTarget)) {
            if (cleanSlot.length() == cleanTarget.length()) return true;
            char next = cleanSlot.charAt(cleanTarget.length());
            if (next == ' ' && cleanSlot.substring(cleanTarget.length()).trim().startsWith("(")) return true;
        }
        return false;
    }

    // Returns true when finished with the /hotm GUI, false if another click/scroll cycle is needed
    private boolean handleHotmTreeGui(GuiChest gui) {
        if (mc.playerController == null) return true;
        ContainerChest container = getChestContainer(gui);
        if (container == null) return true;
        IInventory inv = container.getLowerChestInventory();
        if (inv == null) return true;
        if (!hasLoadedItems(gui)) return false;

        String title = getChestTitle(gui).toLowerCase(Locale.ROOT);
        if (!title.contains("heart of the mountain")) {
            return false;
        }

        if (hotmGuiClicks >= 12) {
            mc.thePlayer.closeScreen();
            return true;
        }

        // Pass 1: Unlock any priority perks with Token of the Mountain
        for (String priorityPerk : config.hotmPerkPriority) {
            if (priorityPerk == null || priorityPerk.trim().isEmpty()) continue;
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (stack == null) continue;
                if (matchesHotmPerkName(stack.getDisplayName(), priorityPerk)) {
                    List<String> lore = safeGetTooltip(stack);
                    for (String line : lore) {
                        if (strip(line).toLowerCase(Locale.ROOT).contains("click to unlock")) {
                            mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                            hotmGuiClicks++;
                            sendMsg(EnumChatFormatting.GREEN + "[AutoHOTM] Unlocked perk: " + priorityPerk);
                            return false;
                        }
                    }
                }
            }
        }

        // Pass 2: Auto-spend Mithril/Gemstone/Glacite powder on priority perks up to configured target levels
        if (config.hotmAutoSpendPowder) {
            for (Map.Entry<String, Integer> entry : config.hotmPerkTargetLevels.entrySet()) {
                String perkName = entry.getKey();
                Integer targetObj = entry.getValue();
                if (perkName == null || targetObj == null) continue;
                int targetLvl = targetObj.intValue();
                for (int i = 0; i < inv.getSizeInventory(); i++) {
                    ItemStack stack = inv.getStackInSlot(i);
                    if (stack == null) continue;
                    if (!matchesHotmPerkName(stack.getDisplayName(), perkName)) continue;

                    List<String> lore = safeGetTooltip(stack);
                    int curLvl = 0;
                    boolean foundLevel = false;
                    boolean canLeftUpgrade = false;
                    boolean canRightUpgrade = false;
                    boolean blocked = false;
                    for (String line : lore) {
                        String clean = strip(line).trim().toLowerCase(Locale.ROOT);
                        if (!foundLevel) {
                            Matcher lm = PERK_LEVEL_PATTERN.matcher(clean);
                            if (lm.find()) {
                                try {
                                    curLvl = Integer.parseInt(lm.group(1));
                                    foundLevel = true;
                                } catch (NumberFormatException ignored) {}
                            }
                        }
                        if (clean.contains("right-click to upgrade")) {
                            canRightUpgrade = true;
                        } else if (clean.contains("click to upgrade")) {
                            canLeftUpgrade = true;
                        }
                        if (clean.contains("not enough") || clean.contains("maxed") || clean.contains("locked")) {
                            blocked = true;
                        }
                    }

                    if ((canLeftUpgrade || canRightUpgrade) && !blocked && curLvl < targetLvl) {
                        int mouseBtn = (!canLeftUpgrade && canRightUpgrade) ? 1 : 0;
                        mc.playerController.windowClick(container.windowId, i, mouseBtn, 0, mc.thePlayer);
                        hotmGuiClicks++;
                        sendMsg(EnumChatFormatting.LIGHT_PURPLE + "[AutoHOTM] Upgraded " + perkName + " (" + (curLvl + 1) + "/" + targetLvl + ")");
                        return false;
                    }
                }
            }
        }

        // Pass 3: Scroll up once to inspect Tiers 6-10 if a scroll/page button exists
        if (!hotmTreeScrolled && (clickSlotMatching(gui, "scroll up", false) || clickSlotMatching(gui, "next page", false))) {
            hotmTreeScrolled = true;
            return false;
        }

        mc.thePlayer.closeScreen();
        return true;
    }

    private EntityLivingBase findNearestTargetMob(String type, double maxDist) {
        EntityLivingBase best = null;
        double bestDist = maxDist;
        List<Entity> entities = new ArrayList<Entity>(mc.theWorld.loadedEntityList);
        for (Entity e : entities) {
            if (!(e instanceof EntityLivingBase) || e == mc.thePlayer || e instanceof EntityArmorStand) continue;
            EntityLivingBase living = (EntityLivingBase) e;
            if (!living.isEntityAlive()) continue;

            double d = mc.thePlayer.getDistanceToEntity(living);
            if (d >= bestDist) continue;

            if (matchesMobType(safeEntityName(living), type) || hasMatchingArmorStandTag(living, type)) {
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
            if (matchesMobType(safeEntityName(stand), type)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesMobType(String cleanName, String type) {
        String name = cleanName.toLowerCase(Locale.ROOT);
        return ("GOBLIN".equals(type) && name.contains("goblin"))
                || ("GOLDEN_GOBLIN".equals(type) && name.contains("golden goblin"))
                || ("ICE_WALKER".equals(type) && (name.contains("ice walker") || name.contains("glacite walker")))
                || ("TREASURE_HOARDER".equals(type) && name.contains("treasure hoarder"))
                || ("STAR_SENTRY".equals(type) && name.contains("star sentry"))
                || ("TREASURITE".equals(type) && (name.contains("treasurite") || name.contains("grunt") || name.contains("viper") || name.contains("wendy") || name.contains("sebastian")))
                || ("THYST".equals(type) && name.contains("thyst"))
                || ("CORLEONE".equals(type) && name.contains("corleone"))
                || ("AUTOMATON".equals(type) && name.contains("automaton"))
                || ("SLUDGE".equals(type) && name.contains("sludge"))
                || ("YOG".equals(type) && name.contains("yog"));
    }

    // Smoothly rotates toward target; returns true when crosshair is within 14 degrees of target
    private boolean smoothLookAt(double tx, double ty, double tz) {
        double dx = tx - mc.thePlayer.posX;
        double dy = ty - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
        double dz = tz - mc.thePlayer.posZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float targetPitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));

        float yawDiff = wrapAngle(targetYaw - mc.thePlayer.rotationYaw);
        float pitchDiff = targetPitch - mc.thePlayer.rotationPitch;

        mc.thePlayer.rotationYaw += yawDiff * 0.28F;
        mc.thePlayer.rotationPitch = Math.max(-90.0F, Math.min(90.0F, mc.thePlayer.rotationPitch + pitchDiff * 0.28F));

        return Math.abs(yawDiff) < 14.0F && Math.abs(pitchDiff) < 14.0F;
    }

    private float wrapAngle(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    // =========================================================================
    // 3D WORLD RENDERING (ZERO-LOOKUP CACHED COLOR-CODED ESP)
    // =========================================================================
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (mc.thePlayer == null || mc.theWorld == null || mc.getRenderManager() == null) return;
        if (!config.miningEnabled && !config.dungeonEnabled && !config.hotmEnabled) return;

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
                if (wp == null) continue;
                drawBox(wp.x - viewerX, wp.y - viewerY, wp.z - viewerZ, 1.0, 255.0, 0.0F, 1.0F, 1.0F, 0.6F);
                if (i + 1 < config.miningWaypoints.size()) {
                    Waypoint next = config.miningWaypoints.get(i + 1);
                    if (next != null) {
                        drawLine(wp.x + 0.5 - viewerX, wp.y + 0.5 - viewerY, wp.z + 0.5 - viewerZ,
                                next.x + 0.5 - viewerX, next.y + 0.5 - viewerY, next.z + 0.5 - viewerZ,
                                0.0F, 1.0F, 1.0F, 0.8F);
                    }
                }
            }
            for (EspBlock eb : cachedEspBlocks) {
                if (eb == null || eb.pos == null) continue;
                BlockPos pos = eb.pos;
                if (eb.kind == ESP_TITANIUM) {
                    drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 1.0F, 1.0F, 1.0F, 0.95F);
                } else if (eb.kind == ESP_GEMSTONE) {
                    drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 1.0F, 0.25F, 0.85F, 0.8F);
                } else {
                    drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 0.1F, 0.9F, 0.8F, 0.6F);
                }
            }
        }

        if (config.hotmEnabled) {
            if (hotmTargetBlock != null) {
                drawBox(hotmTargetBlock.getX() - viewerX, hotmTargetBlock.getY() - viewerY, hotmTargetBlock.getZ() - viewerZ,
                        1.0, 1.0, 0.1F, 1.0F, 0.2F, 0.95F);
            }
            if (hotmSeekBlock != null) {
                drawBox(hotmSeekBlock.getX() - viewerX, hotmSeekBlock.getY() - viewerY, hotmSeekBlock.getZ() - viewerZ,
                        1.0, 1.0, 0.0F, 0.8F, 1.0F, 0.85F);
            }
            if (hotmTargetChest != null) {
                drawBox(hotmTargetChest.getX() - viewerX, hotmTargetChest.getY() - viewerY, hotmTargetChest.getZ() - viewerZ,
                        1.0, 1.0, 1.0F, 0.85F, 0.0F, 0.95F);
            }
            List<Waypoint> activeRoute = config.zoneRoutes.get(activeCommZone);
            if (activeRoute != null && !activeRoute.isEmpty()) {
                for (int i = 0; i < activeRoute.size(); i++) {
                    Waypoint wp = activeRoute.get(i);
                    if (wp == null) continue;
                    drawBox(wp.x - viewerX, wp.y - viewerY, wp.z - viewerZ, 1.0, 2.0, 0.2F, 0.9F, 1.0F, 0.75F);
                    if (i + 1 < activeRoute.size()) {
                        Waypoint next = activeRoute.get(i + 1);
                        if (next != null) {
                            drawLine(wp.x + 0.5 - viewerX, wp.y + 1.0 - viewerY, wp.z + 0.5 - viewerZ,
                                    next.x + 0.5 - viewerX, next.y + 1.0 - viewerY, next.z + 0.5 - viewerZ,
                                    0.2F, 0.9F, 1.0F, 0.85F);
                        }
                    }
                }
            }
        }

        if (config.dungeonEnabled) {
            List<Entity> entities = new ArrayList<Entity>(mc.theWorld.loadedEntityList);
            for (Entity e : entities) {
                if (e instanceof EntityArmorStand) {
                    String name = safeEntityName(e);
                    if (name.contains("\u272F") || name.contains("Slayer") || name.contains("Shadow Assassin")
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
                List<TileEntity> tiles = new ArrayList<TileEntity>(mc.theWorld.loadedTileEntityList);
                for (TileEntity te : tiles) {
                    if (te instanceof TileEntityChest) {
                        BlockPos pos = te.getPos();
                        if (pos != null) {
                            drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 1.0F, 0.85F, 0.0F, 0.85F);
                        }
                    } else if (te instanceof TileEntitySkull) {
                        BlockPos pos = te.getPos();
                        if (pos != null) {
                            drawBox(pos.getX() - viewerX, pos.getY() - viewerY, pos.getZ() - viewerZ, 1.0, 1.0, 0.7F, 0.0F, 1.0F, 0.85F);
                        }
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
    // HUD OVERLAY (READABLE BACKDROP + LIVE STATE + HOTM PANEL + TOP 5 FLIPS)
    // =========================================================================
    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Text event) {
        if (!config.hudVisible || mc.gameSettings.showDebugInfo || mc.thePlayer == null || mc.fontRendererObj == null) return;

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

        if (config.hotmEnabled) {
            if (config.hotmPowderGrindMode) {
                lines.add(EnumChatFormatting.AQUA + "HOTM Mode: Powder Grind (Hard Stone + Chests)");
            } else {
                String commLabel = activeCommType.isEmpty() ? "Scanning..." : activeCommType
                        + (activeCommZone.isEmpty() ? "" : " @ " + activeCommZone)
                        + (activeComm != null ? String.format(Locale.US, " (%.0f%%)", activeComm.progressPct) : "");
                lines.add(EnumChatFormatting.AQUA + "HOTM Comm: " + EnumChatFormatting.WHITE + commLabel
                        + EnumChatFormatting.GRAY + " [" + trackedCommissions.size() + " tracked]");
            }

            double hotmHrs = hotmStartTimeMs > 0L ? Math.max((System.currentTimeMillis() - hotmStartTimeMs) / 3600000.0, 0.001) : 1.0;
            long cdRemSec = pickaxeAbilityReady ? 0L : Math.max(0L, (pickaxeAbilityCooldownMs - (System.currentTimeMillis() - lastPickaxeAbilityMs)) / 1000L);
            String abilityStr = (pickaxeAbilityReady || cdRemSec == 0L)
                    ? (EnumChatFormatting.GREEN + "READY")
                    : (EnumChatFormatting.YELLOW + "" + cdRemSec + "s");
            lines.add(EnumChatFormatting.GRAY + String.format(Locale.US, "Comms: %d (%.1f/hr) | Powder: +%s | Ability: ",
                    hotmCommsCompleted, hotmCommsCompleted / hotmHrs, formatCoins(hotmSessionPowder)) + abilityStr);

            if (!activeDwarvenEvent.isEmpty() || lastFuelPct >= 0) {
                StringBuilder extra = new StringBuilder();
                if (!activeDwarvenEvent.isEmpty()) {
                    extra.append(EnumChatFormatting.LIGHT_PURPLE).append("Event: ").append(activeDwarvenEvent);
                    if (!activeWindDirection.isEmpty()) {
                        extra.append(" (").append(activeWindDirection).append(")");
                    }
                    extra.append("  ");
                }
                if (lastFuelPct >= 0) {
                    extra.append(lastFuelPct < config.hotmMinFuelPercent ? EnumChatFormatting.RED : EnumChatFormatting.GREEN)
                         .append("Fuel: ").append(lastFuelPct).append("%");
                }
                lines.add(extra.toString().trim());
            }
        }

        if (config.bazaarEnabled && !bazaarFlips.isEmpty()) {
            List<BazaarFlip> sorted = new ArrayList<BazaarFlip>();
            for (BazaarFlip f : bazaarFlips.values()) {
                if (f != null && f.roi >= config.bazaarMinRoi) sorted.add(f);
            }
            if (sorted.isEmpty()) {
                sorted.addAll(bazaarFlips.values());
            }
            Collections.sort(sorted, new Comparator<BazaarFlip>() {
                @Override
                public int compare(BazaarFlip a, BazaarFlip b) {
                    return Double.compare(b.netProfit, a.netProfit);
                }
            });
            lines.add(EnumChatFormatting.YELLOW + "Top 5 Bazaar Flips (Tax " + config.bazaarTaxPercent + "% | MinROI " + config.bazaarMinRoi + "%):");
            int count = Math.min(5, sorted.size());
            for (int i = 0; i < count; i++) {
                BazaarFlip f = sorted.get(i);
                lines.add(EnumChatFormatting.GREEN + String.format(Locale.US, "%d. %s: +%s (%.1f%% ROI)", i + 1, f.name, formatCoins(f.netProfit), f.roi));
            }
        }

        int maxW = 0;
        for (String line : lines) {
            int w = mc.fontRendererObj.getStringWidth(line);
            if (w > maxW) maxW = w;
        }
        int totalH = lines.size() * 10;

        ScaledResolution sr = new ScaledResolution(mc);
        int x = Math.max(4, Math.min(Math.max(4, sr.getScaledWidth() - Math.min(maxW + 6, sr.getScaledWidth() - 4)), config.hudX));
        int y = Math.max(4, Math.min(Math.max(4, sr.getScaledHeight() - Math.min(totalH + 6, sr.getScaledHeight() - 4)), config.hudY));

        Gui.drawRect(x - 3, y - 3, x + maxW + 4, y + totalH + 2, 0x80000000);
        int curY = y;
        for (String line : lines) {
            mc.fontRendererObj.drawStringWithShadow(line, x, curY, 0xFFFFFF);
            curY += 10;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // =========================================================================
    // CLICKABLE CONFIG GUI 1: AUTOBZ CONFIG (PRESS 'O')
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

            buyField = new GuiTextField(0, this.fontRendererObj, cx - 100, cy - 86, 200, 18);
            buyField.setMaxStringLength(64);
            buyField.setText(config.abcBuyItem != null ? config.abcBuyItem : "");

            craftField = new GuiTextField(1, this.fontRendererObj, cx - 100, cy - 54, 200, 18);
            craftField.setMaxStringLength(64);
            craftField.setText(config.abcCraftItem != null ? config.abcCraftItem : "");

            this.buttonList.clear();
            btnToggle = new GuiButton(10, cx - 100, cy - 28, 200, 20, "AutoCrafter: " + (config.abcEnabled ? "ON" : "OFF"));
            btnAutoSell = new GuiButton(1, cx - 100, cy - 4, 98, 20, "Auto-Sell: " + (config.abcAutoSell ? "ON" : "OFF"));
            btnAutoStash = new GuiButton(2, cx + 2, cy - 4, 98, 20, "Auto-Stash: " + (config.abcAutoStash ? "ON" : "OFF"));
            btnDelay = new GuiButton(5, cx - 100, cy + 20, 98, 20, "Delay: " + config.abcDelayTicks + "t (+)");
            btnHud = new GuiButton(6, cx + 2, cy + 20, 98, 20, "HUD: " + (config.hudVisible ? "ON" : "OFF"));

            this.buttonList.add(btnToggle);
            this.buttonList.add(btnAutoSell);
            this.buttonList.add(btnAutoStash);
            this.buttonList.add(btnDelay);
            this.buttonList.add(btnHud);
            this.buttonList.add(new GuiButton(3, cx - 100, cy + 44, 98, 20, "Blaze Preset"));
            this.buttonList.add(new GuiButton(7, cx + 2, cy + 44, 98, 20, "Reset Stats"));
            this.buttonList.add(new GuiButton(8, cx - 100, cy + 68, 200, 20, EnumChatFormatting.AQUA + "HOTM Bot Config >"));
            this.buttonList.add(new GuiButton(4, cx - 100, cy + 92, 200, 20, "Save & Close"));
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
                String b = buyField.getText().trim();
                String c = craftField.getText().trim();
                if (!b.isEmpty()) config.abcBuyItem = b;
                if (!c.isEmpty()) config.abcCraftItem = c;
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
            } else if (button.id == 8) {
                if (!buyField.getText().trim().isEmpty()) config.abcBuyItem = buyField.getText().trim();
                if (!craftField.getText().trim().isEmpty()) config.abcCraftItem = craftField.getText().trim();
                saveConfig();
                mc.displayGuiScreen(new HotmConfigGui());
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
            drawCenteredString(this.fontRendererObj, EnumChatFormatting.GOLD + "Fakepixel Suite - AutoBZ Config (v" + VERSION + ")", cx, cy - 110, 0xFFFFFF);
            drawString(this.fontRendererObj, "Buy Material:", cx - 100, cy - 97, 0xAAAAAA);
            drawString(this.fontRendererObj, "Craft Target:", cx - 100, cy - 65, 0xAAAAAA);
            buyField.drawTextBox();
            craftField.drawTextBox();
            super.drawScreen(mouseX, mouseY, partialTicks);
        }
    }

    // =========================================================================
    // CLICKABLE CONFIG GUI 2: HEART OF THE MOUNTAIN CONFIG (/fpmod hotm gui)
    // =========================================================================
    public static class HotmConfigGui extends GuiScreen {
        private GuiButton btnHotmToggle;
        private GuiButton btnMode;
        private GuiButton btnMithril;
        private GuiButton btnTiPrio;
        private GuiButton btnTiSound;
        private GuiButton btnAutoSpend;
        private GuiButton btnEmissary;
        private GuiButton btnAutoWarp;
        private GuiButton btnIgnoreFull;
        private GuiButton btnDropJunk;

        @Override
        public void initGui() {
            int cx = this.width / 2;
            int cy = this.height / 2;

            this.buttonList.clear();
            btnHotmToggle = new GuiButton(1, cx - 105, cy - 88, 210, 20, "Auto HOTM Bot: " + (config.hotmEnabled ? "ON" : "OFF"));
            btnMode = new GuiButton(2, cx - 105, cy - 64, 102, 20, "Mode: " + (config.hotmPowderGrindMode ? "Powder" : "Comms"));
            btnMithril = new GuiButton(3, cx + 3, cy - 64, 102, 20, "Mithril: " + config.hotmMithrilMode);
            btnTiPrio = new GuiButton(13, cx - 105, cy - 40, 102, 20, "Ti Prio: " + (config.hotmPrioritizeTitanium ? "ON" : "OFF"));
            btnTiSound = new GuiButton(14, cx + 3, cy - 40, 102, 20, "Ti Ping: " + (config.hotmTitaniumAlertSound ? "ON" : "OFF"));
            btnAutoSpend = new GuiButton(4, cx - 105, cy - 16, 102, 20, "Spend Pwd: " + (config.hotmAutoSpendPowder ? "ON" : "OFF"));
            btnEmissary = new GuiButton(5, cx + 3, cy - 16, 102, 20, "Emissary: " + (config.hotmEmissaryFallback ? "ON" : "OFF"));
            btnAutoWarp = new GuiButton(6, cx - 105, cy + 8, 102, 20, "AutoWarp: " + (config.hotmAutoWarp ? "ON" : "OFF"));
            btnIgnoreFull = new GuiButton(7, cx + 3, cy + 8, 102, 20, "IgnoreFull: " + (config.hotmIgnoreFullInv ? "ON" : "OFF"));
            btnDropJunk = new GuiButton(8, cx - 105, cy + 32, 102, 20, "DropJunk: " + (config.hotmDropJunk ? "ON" : "OFF"));

            this.buttonList.add(btnHotmToggle);
            this.buttonList.add(btnMode);
            this.buttonList.add(btnMithril);
            this.buttonList.add(btnTiPrio);
            this.buttonList.add(btnTiSound);
            this.buttonList.add(btnAutoSpend);
            this.buttonList.add(btnEmissary);
            this.buttonList.add(btnAutoWarp);
            this.buttonList.add(btnIgnoreFull);
            this.buttonList.add(btnDropJunk);
            this.buttonList.add(new GuiButton(9, cx + 3, cy + 32, 102, 20, "Upgrade /hotm"));
            this.buttonList.add(new GuiButton(10, cx - 105, cy + 56, 102, 20, "Reset Stats"));
            this.buttonList.add(new GuiButton(11, cx + 3, cy + 56, 102, 20, "< AutoBZ GUI"));
            this.buttonList.add(new GuiButton(12, cx - 105, cy + 80, 210, 20, "Save & Close"));
        }

        @Override
        protected void actionPerformed(GuiButton button) {
            if (button.id == 1) {
                toggleAutoHOTM(!config.hotmEnabled);
                btnHotmToggle.displayString = "Auto HOTM Bot: " + (config.hotmEnabled ? "ON" : "OFF");
            } else if (button.id == 2) {
                config.hotmPowderGrindMode = !config.hotmPowderGrindMode;
                if (config.hotmEnabled) {
                    hotmTargetBlock = null;
                    hotmSeekBlock = null;
                    hotmTargetChest = null;
                    releaseMovementKeys();
                    hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
                }
                btnMode.displayString = "Mode: " + (config.hotmPowderGrindMode ? "Powder" : "Comms");
                saveConfig();
            } else if (button.id == 3) {
                if ("fast".equalsIgnoreCase(config.hotmMithrilMode)) config.hotmMithrilMode = "xp";
                else if ("xp".equalsIgnoreCase(config.hotmMithrilMode)) config.hotmMithrilMode = "balanced";
                else config.hotmMithrilMode = "fast";
                btnMithril.displayString = "Mithril: " + config.hotmMithrilMode;
                saveConfig();
            } else if (button.id == 13) {
                config.hotmPrioritizeTitanium = !config.hotmPrioritizeTitanium;
                btnTiPrio.displayString = "Ti Prio: " + (config.hotmPrioritizeTitanium ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 14) {
                config.hotmTitaniumAlertSound = !config.hotmTitaniumAlertSound;
                btnTiSound.displayString = "Ti Ping: " + (config.hotmTitaniumAlertSound ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 4) {
                config.hotmAutoSpendPowder = !config.hotmAutoSpendPowder;
                btnAutoSpend.displayString = "Spend Pwd: " + (config.hotmAutoSpendPowder ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 5) {
                config.hotmEmissaryFallback = !config.hotmEmissaryFallback;
                btnEmissary.displayString = "Emissary: " + (config.hotmEmissaryFallback ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 6) {
                config.hotmAutoWarp = !config.hotmAutoWarp;
                btnAutoWarp.displayString = "AutoWarp: " + (config.hotmAutoWarp ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 7) {
                config.hotmIgnoreFullInv = !config.hotmIgnoreFullInv;
                btnIgnoreFull.displayString = "IgnoreFull: " + (config.hotmIgnoreFullInv ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 8) {
                config.hotmDropJunk = !config.hotmDropJunk;
                btnDropJunk.displayString = "DropJunk: " + (config.hotmDropJunk ? "ON" : "OFF");
                saveConfig();
            } else if (button.id == 9) {
                mc.displayGuiScreen(null);
                if (config.hotmEnabled) {
                    pendingHotmUpgrade = true;
                } else {
                    oneShotHotmUpgrade = true;
                    oneShotUpgradeTicks = 0;
                    oneShotUpgradeCooldown = 15;
                    hotmGuiClicks = 0;
                    hotmTreeScrolled = false;
                    if (mc.thePlayer != null) mc.thePlayer.sendChatMessage("/hotm");
                }
            } else if (button.id == 10) {
                hotmCommsCompleted = 0;
                hotmSessionPowder = 0L;
                hotmStartTimeMs = System.currentTimeMillis();
                lootedChests.clear();
                blacklistedBlocks.clear();
                sendMsg("HOTM session stats reset.");
            } else if (button.id == 11) {
                saveConfig();
                mc.displayGuiScreen(new AbcConfigGui());
            } else if (button.id == 12) {
                saveConfig();
                mc.displayGuiScreen(null);
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            int cx = this.width / 2;
            int cy = this.height / 2;
            drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "Heart of the Mountain Config (v" + VERSION + ")", cx, cy - 110, 0xFFFFFF);
            String subInfo = "Comms: " + hotmCommsCompleted + " | Powder: +" + formatCoins(hotmSessionPowder) + " | State: " + hotmState.name();
            drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + subInfo, cx, cy - 99, 0xAAAAAA);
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
            if (mc.thePlayer == null || mc.theWorld == null) return;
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
                    pendingGuiScreen = new AbcConfigGui();
                } else if ("reset".equals(sub)) {
                    abcCraftedCount = 0;
                    abcSessionProfit = 0.0;
                    abcStartTime = System.currentTimeMillis();
                    sendMsg("AutoBZ stats reset.");
                } else if ("buy".equals(sub) && args.length >= 2) {
                    String item = joinArgs(args, 1);
                    if (!item.isEmpty()) {
                        config.abcBuyItem = item;
                        saveConfig();
                        sendMsg("Buy item set to: " + EnumChatFormatting.AQUA + config.abcBuyItem);
                    }
                } else if ("craft".equals(sub) && args.length >= 2) {
                    String item = joinArgs(args, 1);
                    if (!item.isEmpty()) {
                        config.abcCraftItem = item;
                        saveConfig();
                        sendMsg("Craft item set to: " + EnumChatFormatting.GOLD + config.abcCraftItem);
                    }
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
                    config.abcDelayTicks = Math.max(2, Math.min(60, Integer.parseInt(args[1])));
                    saveConfig();
                    sendMsg("Click delay set to " + config.abcDelayTicks + " ticks.");
                } else if ("jitter".equals(sub) && args.length >= 2) {
                    config.abcJitterTicks = Math.max(0, Math.min(20, Integer.parseInt(args[1])));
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

        private void loadPreset(String name) {
            Preset p = config.abcPresets.get(name);
            if (p != null && p.buyItem != null && p.craftItem != null) {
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
    // CLIENT COMMAND 2: /fpmod (6 PROGRESSION MODULES + FULL HOTM CONTROLS)
    // =========================================================================
    public static class FpmodCommand extends CommandBase {
        @Override
        public String getCommandName() {
            return "fpmod";
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/fpmod <status|bz|ah|farm|mining|dungeon|hotm|wp|hud|signfilter|stop> [args]";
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
            if (mc.thePlayer == null || mc.theWorld == null) return;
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
                if ("status".equals(sub)) {
                    sendMsg(EnumChatFormatting.GOLD + "Suite v" + VERSION
                            + " | AutoBZ:" + statusText(config.abcEnabled)
                            + " | BZ:" + statusText(config.bazaarEnabled)
                            + " | AH:" + statusText(config.ahSniperEnabled)
                            + " | Farm:" + statusText(config.farmingEnabled)
                            + " | Mine:" + statusText(config.miningEnabled)
                            + " | Dung:" + statusText(config.dungeonEnabled)
                            + " | HOTM:" + statusText(config.hotmEnabled));
                    sendMsg(EnumChatFormatting.GRAY + "Keys: O=GUI, K=AutoBZ, F6=BZ, F7=AH, F8=Farm, F9=HOTM, Num1=Mine, Num2=Dung, Del=STOP");
                    return;
                }
                if ("signfilter".equals(sub)) {
                    config.hideSignSpam = parseToggle(args, 1, config.hideSignSpam);
                    saveConfig();
                    sendMsg("Hide Sign Spam Filter: " + statusText(config.hideSignSpam));
                    return;
                }
                if ("bz".equals(sub)) {
                    if (args.length >= 3 && "tax".equalsIgnoreCase(args[1])) {
                        config.bazaarTaxPercent = Math.max(0.0, Math.min(50.0, Double.parseDouble(args[2])));
                        saveConfig();
                        sendMsg("Bazaar tax set to " + config.bazaarTaxPercent + "%");
                    } else if (args.length >= 3 && "minroi".equalsIgnoreCase(args[1])) {
                        config.bazaarMinRoi = Math.max(0.0, Math.min(500.0, Double.parseDouble(args[2])));
                        saveConfig();
                        sendMsg("Bazaar Min ROI set to " + config.bazaarMinRoi + "%");
                    } else {
                        config.bazaarEnabled = parseToggle(args, 1, config.bazaarEnabled);
                        saveConfig();
                        sendMsg("Bazaar Scanner: " + statusText(config.bazaarEnabled));
                    }
                    return;
                }
                if ("ah".equals(sub)) {
                    if (args.length >= 3 && "threshold".equalsIgnoreCase(args[1])) {
                        config.ahSnipeThresholdPercent = Math.max(0.0, Math.min(95.0, Double.parseDouble(args[2])));
                        saveConfig();
                        sendMsg("AH Snipe threshold set to " + config.ahSnipeThresholdPercent + "%");
                    } else {
                        config.ahSniperEnabled = parseToggle(args, 1, config.ahSniperEnabled);
                        saveConfig();
                        sendMsg("AH BIN Sniper: " + statusText(config.ahSniperEnabled));
                    }
                    return;
                }
                if ("farm".equals(sub)) {
                    if (args.length >= 2 && "setangles".equalsIgnoreCase(args[1])) {
                        config.farmYaw = mc.thePlayer.rotationYaw;
                        config.farmPitch = Math.max(-90.0F, Math.min(90.0F, mc.thePlayer.rotationPitch));
                        saveConfig();
                        sendMsg(String.format(Locale.US, "Captured Farm angles: Yaw=%.1f, Pitch=%.1f", config.farmYaw, config.farmPitch));
                    } else if (args.length >= 4 && "config".equalsIgnoreCase(args[1])) {
                        config.farmYaw = Float.parseFloat(args[2]);
                        config.farmPitch = Math.max(-90.0F, Math.min(90.0F, Float.parseFloat(args[3])));
                        saveConfig();
                        sendMsg("Farm angles set to Yaw=" + config.farmYaw + ", Pitch=" + config.farmPitch);
                    } else if (args.length >= 3 && "mode".equalsIgnoreCase(args[1])) {
                        config.farmUseWS = "ws".equalsIgnoreCase(args[2]);
                        saveConfig();
                        sendMsg("Farm movement mode: " + (config.farmUseWS ? "W/S" : "A/D"));
                    } else {
                        setFarmingEnabled(parseToggle(args, 1, config.farmingEnabled));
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
                        config.miningEnabled = parseToggle(args, 1, config.miningEnabled);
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
                    config.dungeonEnabled = parseToggle(args, 1, config.dungeonEnabled);
                    saveConfig();
                    sendMsg("Dungeons & Slayers ESP: " + statusText(config.dungeonEnabled));
                    return;
                }
                if ("hotm".equals(sub)) {
                    handleHotmCommand(args);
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
                            if (w != null) sendMsg(" - " + w.name + ": " + w.x + ", " + w.y + ", " + w.z);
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

        private void handleHotmCommand(String[] args) {
            if (args.length == 1 || "on".equalsIgnoreCase(args[1]) || "off".equalsIgnoreCase(args[1])) {
                toggleAutoHOTM(parseToggle(args, 1, config.hotmEnabled));
                return;
            }
            String action = args[1].toLowerCase(Locale.ROOT);
            if ("gui".equals(action)) {
                pendingGuiScreen = new HotmConfigGui();
            } else if ("status".equals(action)) {
                sendMsg("HOTM Bot: " + statusText(config.hotmEnabled) + " [" + hotmState.name() + "] | Mode: "
                        + (config.hotmPowderGrindMode ? "PowderGrind" : "Commissions")
                        + " | Mithril: " + config.hotmMithrilMode
                        + " | TiPrio: " + statusText(config.hotmPrioritizeTitanium)
                        + " | Comms: " + hotmCommsCompleted + " | Powder: +" + formatCoins(hotmSessionPowder));
                for (CommissionTask t : trackedCommissions) {
                    sendMsg(" - " + t.type + (t.zone.isEmpty() ? "" : " @ " + t.zone) + String.format(Locale.US, " (%.0f%%)", t.progressPct));
                }
            } else if ("powder".equals(action)) {
                config.hotmPowderGrindMode = parseToggle(args, 2, config.hotmPowderGrindMode);
                saveConfig();
                if (config.hotmEnabled) {
                    hotmTargetBlock = null;
                    hotmSeekBlock = null;
                    hotmTargetChest = null;
                    releaseMovementKeys();
                    hotmState = config.hotmPowderGrindMode ? HotmState.POWDER_GRIND : HotmState.SCAN_COMMISSIONS;
                }
                sendMsg("HOTM Powder Grind Mode: " + statusText(config.hotmPowderGrindMode));
            } else if ("tiprio".equals(action)) {
                config.hotmPrioritizeTitanium = parseToggle(args, 2, config.hotmPrioritizeTitanium);
                saveConfig();
                sendMsg("HOTM Titanium Priority during Mithril comms: " + statusText(config.hotmPrioritizeTitanium));
            } else if ("tiping".equals(action)) {
                config.hotmTitaniumAlertSound = parseToggle(args, 2, config.hotmTitaniumAlertSound);
                saveConfig();
                sendMsg("HOTM Titanium Alert Sound: " + statusText(config.hotmTitaniumAlertSound));
            } else if ("upgrade".equals(action)) {
                if (config.hotmEnabled) {
                    pendingHotmUpgrade = true;
                    sendMsg("Scheduled /hotm perk unlock & powder upgrade.");
                } else {
                    oneShotHotmUpgrade = true;
                    oneShotUpgradeTicks = 0;
                    oneShotUpgradeCooldown = 15;
                    hotmGuiClicks = 0;
                    hotmTreeScrolled = false;
                    mc.thePlayer.sendChatMessage("/hotm");
                    sendMsg("Opening /hotm for one-shot perk unlock & powder upgrade...");
                }
            } else if ("autospend".equals(action)) {
                config.hotmAutoSpendPowder = parseToggle(args, 2, config.hotmAutoSpendPowder);
                saveConfig();
                sendMsg("HOTM Auto-Spend Powder: " + statusText(config.hotmAutoSpendPowder));
            } else if ("mithrilmode".equals(action) && args.length >= 3) {
                String m = args[2].toLowerCase(Locale.ROOT);
                if ("fast".equals(m) || "xp".equals(m) || "balanced".equals(m)) {
                    config.hotmMithrilMode = m;
                    saveConfig();
                    sendMsg("HOTM Mithril Priority set to: " + EnumChatFormatting.AQUA + m);
                } else {
                    sendMsg(EnumChatFormatting.RED + "Use: /fpmod hotm mithrilmode <fast|xp|balanced>");
                }
            } else if ("setwp".equals(action) && args.length >= 3) {
                String zone = joinArgs(args, 2);
                if (!zone.isEmpty()) {
                    BlockPos p = mc.thePlayer.getPosition();
                    config.zoneWaypoints.put(zone, new Waypoint(zone, p.getX(), p.getY(), p.getZ()));
                    saveConfig();
                    sendMsg("Saved HOTM waypoint '" + zone + "' at " + p.getX() + ", " + p.getY() + ", " + p.getZ());
                }
            } else if ("addnode".equals(action) && args.length >= 3) {
                String zone = joinArgs(args, 2);
                if (!zone.isEmpty()) {
                    BlockPos p = mc.thePlayer.getPosition();
                    List<Waypoint> nodes = config.zoneRoutes.get(zone);
                    if (nodes == null) {
                        nodes = new ArrayList<Waypoint>();
                        config.zoneRoutes.put(zone, nodes);
                    }
                    nodes.add(new Waypoint(zone + "#" + (nodes.size() + 1), p.getX(), p.getY(), p.getZ()));
                    saveConfig();
                    sendMsg("Added node #" + nodes.size() + " to route '" + zone + "' at " + p.getX() + ", " + p.getY() + ", " + p.getZ());
                }
            } else if ("clearroute".equals(action) && args.length >= 3) {
                String zone = joinArgs(args, 2);
                config.zoneRoutes.remove(zone);
                saveConfig();
                sendMsg("Cleared chained route for '" + zone + "'.");
            } else if ("setemissary".equals(action)) {
                BlockPos p = mc.thePlayer.getPosition();
                config.hotmEmissaryWaypoint = new Waypoint("Emissary", p.getX(), p.getY(), p.getZ());
                saveConfig();
                sendMsg("Saved Emissary/King waypoint at " + p.getX() + ", " + p.getY() + ", " + p.getZ());
            } else if ("routes".equals(action)) {
                sendMsg("Zone Waypoints (" + config.zoneWaypoints.size() + "): " + config.zoneWaypoints.keySet());
                sendMsg("Chained Routes (" + config.zoneRoutes.size() + "): " + config.zoneRoutes.keySet());
            } else if ("ignorefull".equals(action)) {
                config.hotmIgnoreFullInv = parseToggle(args, 2, config.hotmIgnoreFullInv);
                saveConfig();
                sendMsg("HOTM Ignore Full Inventory: " + statusText(config.hotmIgnoreFullInv));
            } else if ("dropjunk".equals(action)) {
                config.hotmDropJunk = parseToggle(args, 2, config.hotmDropJunk);
                saveConfig();
                sendMsg("HOTM Auto-Drop Cobble/Stone/Flint/Gravel: " + statusText(config.hotmDropJunk));
            } else if ("autowarp".equals(action)) {
                config.hotmAutoWarp = parseToggle(args, 2, config.hotmAutoWarp);
                saveConfig();
                sendMsg("HOTM Auto /warp forge recovery: " + statusText(config.hotmAutoWarp));
            } else if ("emissary".equals(action)) {
                config.hotmEmissaryFallback = parseToggle(args, 2, config.hotmEmissaryFallback);
                saveConfig();
                sendMsg("HOTM No-Pigeon Emissary Fallback: " + statusText(config.hotmEmissaryFallback));
            } else if ("reset".equals(action)) {
                hotmCommsCompleted = 0;
                hotmSessionPowder = 0L;
                hotmStartTimeMs = System.currentTimeMillis();
                lootedChests.clear();
                blacklistedBlocks.clear();
                sendMsg("HOTM session stats reset.");
            } else {
                sendMsg(EnumChatFormatting.GOLD + "HOTM cmds: /fpmod hotm <on|off|gui|status|powder|tiprio|tiping|upgrade|autospend|mithrilmode|setwp|addnode|clearroute|setemissary|routes|ignorefull|dropjunk|autowarp|emissary|reset>");
            }
        }

        private boolean parseToggle(String[] args, int idx, boolean current) {
            if (args.length <= idx) return !current;
            if ("on".equalsIgnoreCase(args[idx])) return true;
            if ("off".equalsIgnoreCase(args[idx])) return false;
            return !current;
        }
    }

    // =========================================================================
    // SAFE HELPERS & JSON CONFIG
    // =========================================================================
    private static ContainerChest getChestContainer(GuiChest gui) {
        if (gui == null || !(gui.inventorySlots instanceof ContainerChest)) return null;
        return (ContainerChest) gui.inventorySlots;
    }

    private static List<String> safeGetTooltip(ItemStack stack) {
        if (stack == null || mc.thePlayer == null) return Collections.emptyList();
        try {
            List<String> tip = stack.getTooltip(mc.thePlayer, false);
            return tip != null ? tip : Collections.<String>emptyList();
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    private static String safeEntityName(Entity e) {
        if (e == null) return "";
        try {
            IChatComponent comp = e.getDisplayName();
            if (comp != null) {
                return strip(comp.getUnformattedText());
            }
        } catch (Exception ignored) {}
        return "";
    }

    private static String joinArgs(String[] args, int start) {
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < args.length; i++) {
            if (i > start) sb.append(" ");
            sb.append(args[i]);
        }
        return sb.toString().trim();
    }

    private static String strip(String s) {
        return s == null ? "" : EnumChatFormatting.getTextWithoutFormattingCodes(s);
    }

    private static String getChestTitle(GuiChest gui) {
        ContainerChest c = getChestContainer(gui);
        if (c == null) return "";
        IInventory inv = c.getLowerChestInventory();
        if (inv == null || inv.getDisplayName() == null) return "";
        return strip(inv.getDisplayName().getUnformattedText());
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
        double abs = Math.abs(val);
        String sign = val < 0 ? "-" : "";
        if (abs >= 1_000_000) return sign + String.format(Locale.US, "%.2fM", abs / 1_000_000.0);
        if (abs >= 1_000) return sign + String.format(Locale.US, "%.1fK", abs / 1_000.0);
        return sign + String.format(Locale.US, "%.1f", abs);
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
        FileReader reader = null;
        try {
            if (configFile != null && configFile.exists()) {
                reader = new FileReader(configFile);
                Config loaded = GSON.fromJson(reader, Config.class);
                if (loaded != null) config = loaded;
            } else {
                saveConfig();
            }
        } catch (Exception e) {
            config = new Config();
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (IOException ignored) {}
            }
        }
        config.ensureDefaults();
    }

    private static void saveConfig() {
        if (configFile == null) return;
        FileWriter writer = null;
        try {
            File parent = configFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            writer = new FileWriter(configFile);
            GSON.toJson(config, writer);
        } catch (Exception ignored) {
        } finally {
            if (writer != null) {
                try { writer.close(); } catch (IOException ignored) {}
            }
        }
    }

    public static class Preset {
        public String buyItem;
        public String craftItem;

        public Preset() {}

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

        public BazaarFlip() {}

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

        public Waypoint() {}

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

        // HOTM v6.4.0 config
        public boolean hotmPowderGrindMode = false;
        public String hotmMithrilMode = "fast";
        public boolean hotmPrioritizeTitanium = true;
        public boolean hotmTitaniumAlertSound = true;
        public boolean hotmAutoSpendPowder = true;
        public int hotmUpgradeEveryNComms = 5;
        public boolean hotmAutoWarp = true;
        public boolean hotmEmissaryFallback = true;
        public boolean hotmIgnoreFullInv = false;
        public boolean hotmDropJunk = false;
        public int hotmMinFuelPercent = 5;
        public Waypoint hotmEmissaryWaypoint = null;
        public List<String> hotmPerkPriority = new ArrayList<String>(Arrays.asList(
                "Mining Speed", "Mining Fortune", "Titanium Insanium", "Daily Powder",
                "Quick Forge", "Luck of the Cave", "Sky Mall", "Efficient Miner",
                "Mole", "Great Explorer", "Powder Buff", "Professional",
                "Fortunate", "Mining Speed II", "Mining Fortune II",
                "Mining Master", "Core of the Mountain", "Peak of the Mountain"
        ));
        public Map<String, Integer> hotmPerkTargetLevels = new LinkedHashMap<String, Integer>();
        public Map<String, Waypoint> zoneWaypoints = new HashMap<String, Waypoint>();
        public Map<String, List<Waypoint>> zoneRoutes = new HashMap<String, List<Waypoint>>();

        public Config() {
            ensureDefaults();
        }

        public void ensureDefaults() {
            abcEnabled = false;
            farmingEnabled = false;
            hotmEnabled = false;
            miningAutoMine = false;

            if (abcBuyItem == null || abcBuyItem.trim().isEmpty()) abcBuyItem = "Enchanted Blaze Powder";
            if (abcCraftItem == null || abcCraftItem.trim().isEmpty()) abcCraftItem = "Enchanted Blaze Rod";
            if (abcDelayTicks < 2 || abcDelayTicks > 60) abcDelayTicks = 8;
            if (abcJitterTicks < 0 || abcJitterTicks > 20) abcJitterTicks = 3;
            if (bazaarTaxPercent < 0.0 || bazaarTaxPercent > 50.0) bazaarTaxPercent = 1.25;
            if (bazaarMinRoi < 0.0 || bazaarMinRoi > 500.0) bazaarMinRoi = 5.0;
            if (ahTaxPercent < 0.0 || ahTaxPercent > 50.0) ahTaxPercent = 2.0;
            if (ahSnipeThresholdPercent < 0.0 || ahSnipeThresholdPercent > 95.0) ahSnipeThresholdPercent = 15.0;
            if (farmStuckThresholdTicks < 5) farmStuckThresholdTicks = 15;
            if (farmLaneMaxTicks < 20) farmLaneMaxTicks = 400;
            if (miningEspRadius < 4 || miningEspRadius > 24) miningEspRadius = 14;
            if (hotmMithrilMode == null || hotmMithrilMode.trim().isEmpty()) hotmMithrilMode = "fast";
            if (hotmUpgradeEveryNComms < 1) hotmUpgradeEveryNComms = 5;
            if (hotmMinFuelPercent < 1 || hotmMinFuelPercent > 50) hotmMinFuelPercent = 5;

            if (abcPresets == null) abcPresets = new HashMap<String, Preset>();
            if (!abcPresets.containsKey("blaze")) {
                abcPresets.put("blaze", new Preset("Enchanted Blaze Powder", "Enchanted Blaze Rod"));
            }
            if (miningWaypoints == null) miningWaypoints = new ArrayList<Waypoint>();
            removeNulls(miningWaypoints);

            if (hotmPerkPriority == null) {
                hotmPerkPriority = new ArrayList<String>(Arrays.asList(
                        "Mining Speed", "Mining Fortune", "Titanium Insanium", "Daily Powder",
                        "Quick Forge", "Luck of the Cave", "Sky Mall", "Efficient Miner",
                        "Mole", "Great Explorer", "Powder Buff", "Professional",
                        "Fortunate", "Mining Speed II", "Mining Fortune II",
                        "Mining Master", "Core of the Mountain", "Peak of the Mountain"
                ));
            }
            removeNulls(hotmPerkPriority);

            if (hotmPerkTargetLevels == null) {
                hotmPerkTargetLevels = new LinkedHashMap<String, Integer>();
            }
            if (hotmPerkTargetLevels.isEmpty()) {
                hotmPerkTargetLevels.put("Mining Speed", 30);
                hotmPerkTargetLevels.put("Mining Fortune", 30);
                hotmPerkTargetLevels.put("Titanium Insanium", 25);
                hotmPerkTargetLevels.put("Daily Powder", 20);
                hotmPerkTargetLevels.put("Quick Forge", 20);
                hotmPerkTargetLevels.put("Luck of the Cave", 25);
                hotmPerkTargetLevels.put("Efficient Miner", 40);
                hotmPerkTargetLevels.put("Mole", 51);
                hotmPerkTargetLevels.put("Great Explorer", 20);
                hotmPerkTargetLevels.put("Powder Buff", 20);
                hotmPerkTargetLevels.put("Professional", 30);
                hotmPerkTargetLevels.put("Fortunate", 20);
                hotmPerkTargetLevels.put("Mining Speed II", 30);
                hotmPerkTargetLevels.put("Mining Fortune II", 30);
                hotmPerkTargetLevels.put("Mining Master", 10);
                hotmPerkTargetLevels.put("Core of the Mountain", 5);
                hotmPerkTargetLevels.put("Peak of the Mountain", 5);
            }
            if (zoneWaypoints == null) zoneWaypoints = new HashMap<String, Waypoint>();
            if (!zoneWaypoints.containsKey("Royal Mines")) zoneWaypoints.put("Royal Mines", new Waypoint("Royal Mines", 130, 154, 30));
            if (!zoneWaypoints.containsKey("Cliffside Veins")) zoneWaypoints.put("Cliffside Veins", new Waypoint("Cliffside Veins", 40, 128, 40));
            if (!zoneWaypoints.containsKey("Goblin Burrows")) zoneWaypoints.put("Goblin Burrows", new Waypoint("Goblin Burrows", -130, 144, 140));
            if (!zoneWaypoints.containsKey("Great Ice Wall")) zoneWaypoints.put("Great Ice Wall", new Waypoint("Great Ice Wall", 0, 128, 160));
            if (!zoneWaypoints.containsKey("Lava Springs")) zoneWaypoints.put("Lava Springs", new Waypoint("Lava Springs", 60, 197, -15));
            if (!zoneWaypoints.containsKey("Rampart's Quarry")) zoneWaypoints.put("Rampart's Quarry", new Waypoint("Rampart's Quarry", -100, 150, -20));
            if (!zoneWaypoints.containsKey("Upper Mines")) zoneWaypoints.put("Upper Mines", new Waypoint("Upper Mines", -130, 174, -50));
            if (!zoneWaypoints.containsKey("Far Reserve")) zoneWaypoints.put("Far Reserve", new Waypoint("Far Reserve", -160, 148, 15));
            if (!zoneWaypoints.containsKey("Crystal Nucleus")) zoneWaypoints.put("Crystal Nucleus", new Waypoint("Crystal Nucleus", 513, 106, 513));
            if (!zoneWaypoints.containsKey("Jungle")) zoneWaypoints.put("Jungle", new Waypoint("Jungle", 350, 105, 350));
            if (!zoneWaypoints.containsKey("Mithril Deposits")) zoneWaypoints.put("Mithril Deposits", new Waypoint("Mithril Deposits", 670, 105, 350));
            if (!zoneWaypoints.containsKey("Precursor Remnants")) zoneWaypoints.put("Precursor Remnants", new Waypoint("Precursor Remnants", 670, 105, 670));
            if (!zoneWaypoints.containsKey("Goblin Holdout")) zoneWaypoints.put("Goblin Holdout", new Waypoint("Goblin Holdout", 350, 105, 670));
            if (!zoneWaypoints.containsKey("Magma Fields")) zoneWaypoints.put("Magma Fields", new Waypoint("Magma Fields", 513, 55, 513));

            if (zoneRoutes == null) zoneRoutes = new HashMap<String, List<Waypoint>>();
            for (List<Waypoint> route : zoneRoutes.values()) {
                if (route != null) removeNulls(route);
            }
        }

        private static <T> void removeNulls(List<T> list) {
            if (list == null) return;
            Iterator<T> it = list.iterator();
            while (it.hasNext()) {
                if (it.next() == null) it.remove();
            }
        }
    }
}
