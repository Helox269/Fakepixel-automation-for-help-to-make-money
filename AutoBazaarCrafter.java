package com.autobazaar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mod(
    modid = AutoBazaarCrafter.MODID,
    name = AutoBazaarCrafter.NAME,
    version = AutoBazaarCrafter.VERSION,
    clientSideOnly = true
)
public class AutoBazaarCrafter {

    public static final String MODID = "autobazaarcrafter";
    public static final String NAME = "AutoBazaarCrafter";
    public static final String VERSION = "4.1.0";

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Random rng = new Random();
    private static final int STATE_TIMEOUT_TICKS = 100; // 5 seconds
    private static final int MAX_CONSECUTIVE_TIMEOUTS = 3;

    private static final Pattern COINS_PATTERN = Pattern.compile("for\\s+([0-9,]+(?:\\.[0-9]+)?)\\s+coins", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUY_PRICE_PATTERN = Pattern.compile("buy price:\\s*([0-9,]+(?:\\.[0-9]+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SELL_PRICE_PATTERN = Pattern.compile("sell price:\\s*([0-9,]+(?:\\.[0-9]+)?)", Pattern.CASE_INSENSITIVE);

    private enum State {
        IDLE,
        CHECK_STASH,
        OPEN_BZ_SEARCH,
        SELECT_AND_BUY,
        CLOSE_FOR_CRAFT,
        OPEN_CRAFT,
        CRAFT_ITEM,
        CLOSE_FOR_SELL,
        OPEN_BZ_SELL,
        SELL_TARGET_ITEM
    }

    private static boolean enabled = false;
    private static State state = State.IDLE;
    private static World lastWorld = null;
    private static int tickDelay = 0;
    private static int stateTimer = 0;
    private static int consecutiveTimeouts = 0;
    private static int craftMisses = 0;
    private static int sellConfirmMisses = 0;
    private static boolean sellClicked = false;
    private static boolean pendingStashPickup = false;
    private static boolean openGuiNextTick = false;
    private static int scanCooldownTicks = 0;

    // Session analytics
    private static long sessionStartMs = 0L;
    private static int craftedCycles = 0;
    private static double totalSpent = 0.0;
    private static double totalEarned = 0.0;

    // Settings (saved to config/autobazaarcrafter.cfg)
    private static String buyMaterial = "Enchanted Blaze Powder";
    private static String craftTarget = "Enchanted Blaze Rod";
    private static boolean autoSell = true;
    private static boolean autoStash = true;
    private static int clickDelayTicks = 8;
    private static int jitterTicks = 3;
    private static boolean hudEnabled = true;
    private static int hudX = 8;
    private static int hudY = 65;

    private static final Map<String, String> presets = new LinkedHashMap<String, String>();
    private static final Map<String, PriceEntry> priceCache = new LinkedHashMap<String, PriceEntry>();

    private static KeyBinding toggleKey;
    private static KeyBinding emergencyStopKey;
    private static KeyBinding guiKey;

    private static class PriceEntry {
        String name;
        double buyPrice;
        double sellPrice;

        PriceEntry(String name, double buyPrice, double sellPrice) {
            this.name = name;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
        }

        double getMargin() {
            return buyPrice - sellPrice;
        }

        double getMarginPercent() {
            if (sellPrice <= 0) return 0.0;
            return (getMargin() / sellPrice) * 100.0;
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        presets.put("blaze", "Enchanted Blaze Powder|Enchanted Blaze Rod");
        presets.put("gold", "Enchanted Gold|Enchanted Gold Block");
        presets.put("diamond", "Enchanted Diamond|Enchanted Diamond Block");
        presets.put("iron", "Enchanted Iron|Enchanted Iron Block");
        presets.put("mutton", "Enchanted Mutton|Enchanted Cooked Mutton");
        presets.put("pork", "Enchanted Pork|Enchanted Grilled Pork");

        loadConfig();

        toggleKey = new KeyBinding("Toggle AutoCrafter", Keyboard.KEY_K, NAME);
        emergencyStopKey = new KeyBinding("Emergency Stop", Keyboard.KEY_DELETE, NAME);
        guiKey = new KeyBinding("Open Config GUI", Keyboard.KEY_O, NAME);

        ClientRegistry.registerKeyBinding(toggleKey);
        ClientRegistry.registerKeyBinding(emergencyStopKey);
        ClientRegistry.registerKeyBinding(guiKey);

        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new ABCCommand());
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;

        if (emergencyStopKey.isPressed()) {
            stopMod("Emergency Stop pressed.");
            return;
        }
        if (guiKey.isPressed() && mc.currentScreen == null) {
            mc.displayGuiScreen(new ConfigGui());
            return;
        }
        if (toggleKey.isPressed()) {
            if (enabled) stopMod("Toggled OFF.");
            else startMod();
        }
    }

    // Works EVEN WHILE inside Bazaar or Crafting GUIs
    @SubscribeEvent
    public void onGuiKeyInput(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (!Keyboard.getEventKeyState()) return;

        int keyCode = Keyboard.getEventKey();
        if (keyCode == Keyboard.KEY_NONE) return;

        if (keyCode == emergencyStopKey.getKeyCode() && enabled) {
            stopMod("Emergency Stop pressed.");
            mc.thePlayer.closeScreen();
            event.setCanceled(true);
        } else if (keyCode == toggleKey.getKeyCode() && enabled) {
            stopMod("Toggled OFF.");
            mc.thePlayer.closeScreen();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.message == null) return;
        String clean = EnumChatFormatting.getTextWithoutFormattingCodes(event.message.getUnformattedText());
        if (clean == null) return;
        String lower = clean.toLowerCase();

        if (enabled && (lower.contains("bazaar") || lower.contains("bought") || lower.contains("sold"))) {
            Matcher m = COINS_PATTERN.matcher(clean);
            if (m.find()) {
                double coins = parseCoins(m.group(1));
                if (lower.contains("bought")) totalSpent += coins;
                else if (lower.contains("sold")) totalEarned += coins;
            }
        }

        if (!enabled) return;

        if (lower.contains("not enough coins") || lower.contains("don't have enough coins")) {
            stopMod("Not enough coins in purse.");
        } else if (lower.contains("bazaar is currently closed") || lower.contains("bazaar is disabled")) {
            stopMod("Bazaar is closed.");
        } else if (lower.contains("evacuating to hub") || lower.contains("warping") || lower.contains("sending to server")) {
            stopMod("Server warp detected.");
        } else if (autoStash && (lower.contains("items stashed away") || lower.contains("pickupstash"))) {
            pendingStashPickup = true;
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        if (mc.thePlayer == null || mc.theWorld == null) {
            if (enabled) {
                enabled = false;
                state = State.IDLE;
            }
            lastWorld = null;
            return;
        }

        if (openGuiNextTick) {
            openGuiNextTick = false;
            mc.displayGuiScreen(new ConfigGui());
            return;
        }

        // Passive Bazaar price scanner
        if (scanCooldownTicks > 0) {
            scanCooldownTicks--;
        } else if (isChestOpen()) {
            String title = getOpenChestTitle().toLowerCase();
            if (title.contains("bazaar")) {
                scanOpenBazaarChest();
                scanCooldownTicks = 10;
            }
        }

        if (lastWorld != null && lastWorld != mc.theWorld) {
            lastWorld = mc.theWorld;
            if (enabled) {
                stopMod("World changed (safety pause).");
                return;
            }
        }
        lastWorld = mc.theWorld;

        if (!enabled) return;

        stateTimer++;
        if (stateTimer > STATE_TIMEOUT_TICKS) {
            consecutiveTimeouts++;
            if (consecutiveTimeouts >= MAX_CONSECUTIVE_TIMEOUTS) {
                if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                stopMod("Timed out " + MAX_CONSECUTIVE_TIMEOUTS + " times in a row.");
                return;
            }
            sendChat(EnumChatFormatting.YELLOW + "Timed out (" + state.name() + "), retrying (" + consecutiveTimeouts + "/" + MAX_CONSECUTIVE_TIMEOUTS + ")...");
            if (mc.currentScreen != null) mc.thePlayer.closeScreen();
            setState(State.OPEN_BZ_SEARCH, nextDelay(6));
            return;
        }

        if (tickDelay > 0) {
            tickDelay--;
            return;
        }

        switch (state) {
            case CHECK_STASH:
                if (pendingStashPickup && autoStash) {
                    pendingStashPickup = false;
                    mc.thePlayer.sendChatMessage("/pickupstash");
                    setState(State.OPEN_CRAFT, nextDelay(6));
                } else {
                    setState(State.OPEN_BZ_SEARCH, nextDelay(2));
                }
                break;

            case OPEN_BZ_SEARCH:
                if (countEmptyInventorySlots() < 2) {
                    setState(State.OPEN_CRAFT, nextDelay(2));
                    break;
                }
                mc.thePlayer.sendChatMessage("/bz " + buyMaterial);
                setState(State.SELECT_AND_BUY, nextDelay(6));
                break;

            case SELECT_AND_BUY:
                if (!isChestOpen()) return;
                if (!isBazaarTitle(getOpenChestTitle(), buyMaterial)) return;

                if (clickItemByName("Fill my inventory")
                        || clickItemByName("Fill Inventory")
                        || clickItemByName("Buy 160")
                        || clickItemByName("Buy a stack")
                        || clickItemByName("Buy 64")) {
                    consecutiveTimeouts = 0;
                    setState(State.CLOSE_FOR_CRAFT, nextDelay(4));
                } else if (clickItemByName("Buy Instantly") || clickItemByName(buyMaterial)) {
                    stateTimer = 0;
                    tickDelay = nextDelay(0);
                }
                break;

            case CLOSE_FOR_CRAFT:
                if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                setState(State.OPEN_CRAFT, nextDelay(0));
                break;

            case OPEN_CRAFT:
                mc.thePlayer.sendChatMessage("/craft");
                craftMisses = 0;
                setState(State.CRAFT_ITEM, nextDelay(8));
                break;

            case CRAFT_ITEM:
                if (!isChestOpen()) return;
                if (!getOpenChestTitle().toLowerCase().contains("craft")) return;

                if (clickItemByName(craftTarget)) {
                    craftedCycles++;
                    craftMisses = 0;
                    consecutiveTimeouts = 0;
                    stateTimer = 0;
                    tickDelay = nextDelay(0);
                } else {
                    craftMisses++;
                    if (craftMisses >= 3) {
                        if (autoSell) {
                            setState(State.CLOSE_FOR_SELL, nextDelay(0));
                        } else {
                            if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                            setState(pendingStashPickup ? State.CHECK_STASH : State.OPEN_BZ_SEARCH, nextDelay(4));
                        }
                    } else {
                        tickDelay = nextDelay(0);
                    }
                }
                break;

            case CLOSE_FOR_SELL:
                if (mc.currentScreen != null) mc.thePlayer.closeScreen();
                setState(State.OPEN_BZ_SELL, nextDelay(0));
                break;

            case OPEN_BZ_SELL:
                mc.thePlayer.sendChatMessage("/bz " + craftTarget);
                sellClicked = false;
                sellConfirmMisses = 0;
                setState(State.SELL_TARGET_ITEM, nextDelay(6));
                break;

            case SELL_TARGET_ITEM:
                if (!isChestOpen()) return;
                if (!isBazaarTitle(getOpenChestTitle(), craftTarget)) return;

                if (!sellClicked) {
                    if (clickItemByName("Sell Instantly")) {
                        sellClicked = true;
                        sellConfirmMisses = 0;
                        stateTimer = 0;
                        tickDelay = nextDelay(2);
                    } else if (clickItemByName(craftTarget)) {
                        stateTimer = 0;
                        tickDelay = nextDelay(0);
                    }
                } else {
                    if (clickItemByName("Confirm") || clickItemByName("Selling")) {
                        consecutiveTimeouts = 0;
                        mc.thePlayer.closeScreen();
                        setState(pendingStashPickup ? State.CHECK_STASH : State.OPEN_BZ_SEARCH, nextDelay(8));
                    } else {
                        sellConfirmMisses++;
                        if (sellConfirmMisses >= 2) {
                            consecutiveTimeouts = 0;
                            mc.thePlayer.closeScreen();
                            setState(pendingStashPickup ? State.CHECK_STASH : State.OPEN_BZ_SEARCH, nextDelay(8));
                        } else {
                            tickDelay = nextDelay(0);
                        }
                    }
                }
                break;

            case IDLE:
            default:
                break;
        }
    }

    private static void scanOpenBazaarChest() {
        if (!isChestOpen()) return;
        ContainerChest container = (ContainerChest) mc.thePlayer.openContainer;
        IInventory chestInv = container.getLowerChestInventory();
        if (chestInv == null) return;

        int size = chestInv.getSizeInventory();
        for (int i = 0; i < size; i++) {
            ItemStack stack = chestInv.getStackInSlot(i);
            if (stack == null || !stack.hasDisplayName()) continue;
            String itemName = EnumChatFormatting.getTextWithoutFormattingCodes(stack.getDisplayName());
            if (itemName == null || itemName.trim().length() == 0) continue;

            List<String> tooltip = stack.getTooltip(mc.thePlayer, false);
            double buy = 0.0;
            double sell = 0.0;

            for (String line : tooltip) {
                String clean = EnumChatFormatting.getTextWithoutFormattingCodes(line);
                if (clean == null) continue;
                Matcher mb = BUY_PRICE_PATTERN.matcher(clean);
                if (mb.find()) buy = parseCoins(mb.group(1));
                Matcher ms = SELL_PRICE_PATTERN.matcher(clean);
                if (ms.find()) sell = parseCoins(ms.group(1));
            }

            if (buy > 0 && sell > 0) {
                priceCache.put(itemName.trim(), new PriceEntry(itemName.trim(), buy, sell));
            }
        }
    }

    private static void printTopScannedFlips() {
        if (priceCache.isEmpty()) {
            sendChat(EnumChatFormatting.YELLOW + "No Bazaar prices cached yet. Open /bz and browse a few categories first!");
            return;
        }

        List<PriceEntry> entries = new ArrayList<PriceEntry>(priceCache.values());
        Collections.sort(entries, new Comparator<PriceEntry>() {
            @Override
            public int compare(PriceEntry a, PriceEntry b) {
                return Double.compare(b.getMargin(), a.getMargin());
            }
        });

        sendChat(EnumChatFormatting.GREEN + "Top Scanned Bazaar Flips (" + entries.size() + " items):");
        int limit = Math.min(5, entries.size());
        for (int i = 0; i < limit; i++) {
            PriceEntry e = entries.get(i);
            ChatComponentText line = new ChatComponentText(
                EnumChatFormatting.GOLD + "" + (i + 1) + ". " +
                EnumChatFormatting.AQUA + e.name +
                EnumChatFormatting.GRAY + " | Margin: " +
                EnumChatFormatting.GREEN + "+" + formatCoins(e.getMargin()) +
                String.format(" (%.1f%%) ", e.getMarginPercent())
            );

            ChatComponentText openBtn = new ChatComponentText(EnumChatFormatting.YELLOW + "[Open /bz]");
            ChatStyle openStyle = new ChatStyle();
            openStyle.setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/bz " + e.name));
            openStyle.setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Click to open /bz " + e.name)));
            openBtn.setChatStyle(openStyle);

            line.appendSibling(openBtn);
            mc.thePlayer.addChatMessage(line);
        }
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Text event) {
        if (!hudEnabled || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;

        String status = enabled
            ? EnumChatFormatting.GREEN + "ON" + EnumChatFormatting.GRAY + " (" + state.name() + ")"
            : EnumChatFormatting.RED + "OFF";

        double netProfit = totalEarned - totalSpent;
        double coinsPerHour = 0.0;
        long elapsedSec = 0L;
        if (sessionStartMs > 0L) {
            elapsedSec = Math.max(1L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
            coinsPerHour = (netProfit / (double) elapsedSec) * 3600.0;
        }
        String profitColor = netProfit >= 0 ? EnumChatFormatting.GREEN.toString() : EnumChatFormatting.RED.toString();

        mc.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "[AutoBZ v4.1] " + status, hudX, hudY, 0xFFFFFF);
        mc.fontRendererObj.drawStringWithShadow(
            EnumChatFormatting.GRAY + "Buy: " + EnumChatFormatting.AQUA + buyMaterial +
            EnumChatFormatting.GRAY + " -> " + EnumChatFormatting.YELLOW + craftTarget,
            hudX, hudY + 10, 0xFFFFFF
        );
        mc.fontRendererObj.drawStringWithShadow(
            EnumChatFormatting.GRAY + "Crafted: " + EnumChatFormatting.WHITE + craftedCycles +
            EnumChatFormatting.GRAY + " | Profit: " + profitColor + formatCoins(netProfit) +
            EnumChatFormatting.GRAY + " (" + formatCoins(coinsPerHour) + "/hr)",
            hudX, hudY + 20, 0xFFFFFF
        );
        mc.fontRendererObj.drawStringWithShadow(
            EnumChatFormatting.GRAY + "Sell: " + (autoSell ? "ON" : "OFF") +
            EnumChatFormatting.GRAY + " | Delay: " + clickDelayTicks + "+" + jitterTicks + "t" +
            EnumChatFormatting.GRAY + " | Scanned: " + priceCache.size() +
            EnumChatFormatting.GRAY + " | " + formatTime(elapsedSec),
            hudX, hudY + 30, 0xFFFFFF
        );
    }

    private static boolean isChestOpen() {
        return mc.thePlayer != null
            && mc.playerController != null
            && mc.currentScreen instanceof GuiChest
            && mc.thePlayer.openContainer instanceof ContainerChest;
    }

    private static String getOpenChestTitle() {
        if (!isChestOpen()) return "";
        ContainerChest container = (ContainerChest) mc.thePlayer.openContainer;
        IInventory lower = container.getLowerChestInventory();
        if (lower == null || lower.getDisplayName() == null) return "";
        String clean = EnumChatFormatting.getTextWithoutFormattingCodes(lower.getDisplayName().getUnformattedText());
        return clean == null ? "" : clean;
    }

    private static boolean isBazaarTitle(String title, String expectedItem) {
        if (title == null || title.length() == 0) return false;
        String lower = title.toLowerCase();
        if (lower.contains("ender chest") || lower.contains("backpack") || lower.equals("chest")) return false;
        return lower.contains("bazaar")
            || lower.contains("search")
            || lower.contains("buy")
            || lower.contains("sell")
            || lower.contains("instant")
            || lower.contains("➜")
            || (expectedItem != null && expectedItem.length() > 0 && lower.contains(expectedItem.toLowerCase()));
    }

    private static int countEmptyInventorySlots() {
        if (mc.thePlayer == null || mc.thePlayer.inventory == null) return 0;
        int empty = 0;
        ItemStack[] main = mc.thePlayer.inventory.mainInventory;
        for (int i = 0; i < main.length; i++) {
            if (main[i] == null) empty++;
        }
        return empty;
    }

    private static int nextDelay(int extraTicks) {
        return clickDelayTicks + extraTicks + (jitterTicks > 0 ? rng.nextInt(jitterTicks + 1) : 0);
    }

    private static boolean clickItemByName(String targetName) {
        if (targetName == null || targetName.trim().length() == 0 || !isChestOpen()) return false;
        ContainerChest container = (ContainerChest) mc.thePlayer.openContainer;
        IInventory chestInv = container.getLowerChestInventory();
        if (chestInv == null) return false;

        int chestSize = chestInv.getSizeInventory();
        String targetLower = targetName.trim().toLowerCase();

        int fallbackSlot = -1;
        for (int i = 0; i < chestSize; i++) {
            ItemStack stack = chestInv.getStackInSlot(i);
            if (stack != null && stack.hasDisplayName()) {
                String cleanName = EnumChatFormatting.getTextWithoutFormattingCodes(stack.getDisplayName());
                if (cleanName == null) continue;
                String lower = cleanName.trim().toLowerCase();
                if (lower.equals(targetLower)) {
                    mc.playerController.windowClick(container.windowId, i, 0, 0, mc.thePlayer);
                    return true;
                }
                if (fallbackSlot == -1 && lower.contains(targetLower)) {
                    fallbackSlot = i;
                }
            }
        }
        if (fallbackSlot != -1) {
            mc.playerController.windowClick(container.windowId, fallbackSlot, 0, 0, mc.thePlayer);
            return true;
        }
        return false;
    }

    private static void setState(State nextState, int delay) {
        state = nextState;
        tickDelay = delay;
        stateTimer = 0;
    }

    private static void startMod() {
        enabled = true;
        craftMisses = 0;
        sellConfirmMisses = 0;
        consecutiveTimeouts = 0;
        sellClicked = false;
        if (sessionStartMs == 0L) sessionStartMs = System.currentTimeMillis();
        setState(State.OPEN_BZ_SEARCH, nextDelay(0));
        sendChat(EnumChatFormatting.GREEN + "Started! " + buyMaterial + " -> " + craftTarget);
    }

    private static void stopMod(String reason) {
        enabled = false;
        setState(State.IDLE, 0);
        sendChat(EnumChatFormatting.RED + "Stopped: " + reason);
    }

    private static void resetStats() {
        craftedCycles = 0;
        totalSpent = 0.0;
        totalEarned = 0.0;
        sessionStartMs = enabled ? System.currentTimeMillis() : 0L;
        sendChat(EnumChatFormatting.GREEN + "Session stats reset.");
    }

    private static void cyclePreset() {
        if (presets.isEmpty()) return;
        List<String> keys = new ArrayList<String>(presets.keySet());
        int nextIdx = 0;
        for (int i = 0; i < keys.size(); i++) {
            String val = presets.get(keys.get(i));
            if (val != null && val.equalsIgnoreCase(buyMaterial + "|" + craftTarget)) {
                nextIdx = (i + 1) % keys.size();
                break;
            }
        }
        String key = keys.get(nextIdx);
        String[] parts = presets.get(key).split("\\|", 2);
        buyMaterial = parts[0].trim();
        craftTarget = parts[1].trim();
        saveConfig();
        sendChat(EnumChatFormatting.GREEN + "Preset -> " + key + " (" + buyMaterial + " -> " + craftTarget + ")");
    }

    private static void sendChat(String msg) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText(EnumChatFormatting.GOLD + "[AutoBZ] " + msg));
        }
    }

    private static double parseCoins(String raw) {
        try { return Double.parseDouble(raw.replace(",", "")); } catch (Exception e) { return 0.0; }
    }

    private static String formatCoins(double amount) {
        double abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 1000000.0) return String.format("%s%.2fM", sign, abs / 1000000.0);
        if (abs >= 1000.0) return String.format("%s%.1fk", sign, abs / 1000.0);
        return String.format("%s%.0f", sign, abs);
    }

    private static String formatTime(long totalSeconds) {
        long hrs = totalSeconds / 3600L;
        long mins = (totalSeconds % 3600L) / 60L;
        long secs = totalSeconds % 60L;
        if (hrs > 0) return String.format("%dh %02dm", hrs, mins);
        return String.format("%02dm %02ds", mins, secs);
    }

    private static String joinArgs(String[] args, int startIndex) {
        StringBuilder sb = new StringBuilder();
        for (int i = startIndex; i < args.length; i++) {
            if (i > startIndex) sb.append(" ");
            sb.append(args[i]);
        }
        return sb.toString().trim();
    }

    private static File getConfigFile() {
        File dir = new File(mc.mcDataDir, "config");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, MODID + ".cfg");
    }

    private static void loadConfig() {
        File file = getConfigFile();
        if (!file.exists()) return;
        Properties props = new Properties();
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(file);
            props.load(fis);
            buyMaterial = props.getProperty("buyMaterial", buyMaterial);
            craftTarget = props.getProperty("craftTarget", craftTarget);
            clickDelayTicks = Math.max(2, Integer.parseInt(props.getProperty("clickDelayTicks", String.valueOf(clickDelayTicks))));
            jitterTicks = Math.max(0, Integer.parseInt(props.getProperty("jitterTicks", String.valueOf(jitterTicks))));
            autoSell = Boolean.parseBoolean(props.getProperty("autoSell", String.valueOf(autoSell)));
            autoStash = Boolean.parseBoolean(props.getProperty("autoStash", String.valueOf(autoStash)));
            hudEnabled = Boolean.parseBoolean(props.getProperty("hudEnabled", String.valueOf(hudEnabled)));
            hudX = Integer.parseInt(props.getProperty("hudX", String.valueOf(hudX)));
            hudY = Integer.parseInt(props.getProperty("hudY", String.valueOf(hudY)));
            for (String key : props.stringPropertyNames()) {
                if (key.startsWith("preset.")) {
                    presets.put(key.substring(7).toLowerCase(), props.getProperty(key));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (fis != null) try { fis.close(); } catch (Exception ignored) {}
        }
    }

    private static void saveConfig() {
        Properties props = new Properties();
        props.setProperty("buyMaterial", buyMaterial);
        props.setProperty("craftTarget", craftTarget);
        props.setProperty("clickDelayTicks", String.valueOf(clickDelayTicks));
        props.setProperty("jitterTicks", String.valueOf(jitterTicks));
        props.setProperty("autoSell", String.valueOf(autoSell));
        props.setProperty("autoStash", String.valueOf(autoStash));
        props.setProperty("hudEnabled", String.valueOf(hudEnabled));
        props.setProperty("hudX", String.valueOf(hudX));
        props.setProperty("hudY", String.valueOf(hudY));
        for (Map.Entry<String, String> entry : presets.entrySet()) {
            props.setProperty("preset." + entry.getKey(), entry.getValue());
        }
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(getConfigFile());
            props.store(fos, "AutoBazaarCrafter Config");
        } catch (Exception ignored) {
        } finally {
            if (fos != null) try { fos.close(); } catch (Exception ignored) {}
        }
    }

    public static class ConfigGui extends GuiScreen {
        @Override
        public void initGui() {
            this.buttonList.clear();
            int cx = this.width / 2;
            int y = this.height / 2 - 75;

            this.buttonList.add(new GuiButton(1, cx - 100, y, 200, 20, "AutoCrafter: " + (enabled ? "ON" : "OFF")));
            this.buttonList.add(new GuiButton(2, cx - 100, y + 24, 200, 20, "Cycle Preset (" + craftTarget + ")"));
            this.buttonList.add(new GuiButton(3, cx - 100, y + 48, 98, 20, "Auto-Sell: " + (autoSell ? "ON" : "OFF")));
            this.buttonList.add(new GuiButton(4, cx + 2, y + 48, 98, 20, "Auto-Stash: " + (autoStash ? "ON" : "OFF")));
            this.buttonList.add(new GuiButton(5, cx - 100, y + 72, 98, 20, "Delay: " + clickDelayTicks + "t (+)"));
            this.buttonList.add(new GuiButton(6, cx + 2, y + 72, 98, 20, "Jitter: " + jitterTicks + "t (+)"));
            this.buttonList.add(new GuiButton(7, cx - 100, y + 96, 98, 20, "HUD: " + (hudEnabled ? "ON" : "OFF")));
            this.buttonList.add(new GuiButton(8, cx + 2, y + 96, 98, 20, "Show Top Flips"));
            this.buttonList.add(new GuiButton(9, cx - 100, y + 120, 98, 20, "Reset Stats"));
            this.buttonList.add(new GuiButton(10, cx + 2, y + 120, 98, 20, "Close"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 1) {
                if (enabled) stopMod("Toggled OFF via GUI.");
                else startMod();
            } else if (button.id == 2) {
                cyclePreset();
            } else if (button.id == 3) {
                autoSell = !autoSell;
                saveConfig();
            } else if (button.id == 4) {
                autoStash = !autoStash;
                saveConfig();
            } else if (button.id == 5) {
                clickDelayTicks = (clickDelayTicks >= 20) ? 4 : clickDelayTicks + 2;
                saveConfig();
            } else if (button.id == 6) {
                jitterTicks = (jitterTicks >= 6) ? 0 : jitterTicks + 1;
                saveConfig();
            } else if (button.id == 7) {
                hudEnabled = !hudEnabled;
                saveConfig();
            } else if (button.id == 8) {
                mc.displayGuiScreen(null);
                printTopScannedFlips();
                return;
            } else if (button.id == 9) {
                resetStats();
            } else if (button.id == 10) {
                mc.displayGuiScreen(null);
                return;
            }
            this.initGui();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawDefaultBackground();
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GOLD + "AutoBazaarCrafter v4.1", this.width / 2, this.height / 2 - 105, 0xFFFFFF);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Buy: " + EnumChatFormatting.AQUA + buyMaterial + EnumChatFormatting.GRAY + " -> " + EnumChatFormatting.YELLOW + craftTarget, this.width / 2, this.height / 2 - 90, 0xFFFFFF);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static class ABCCommand extends CommandBase {
        @Override
        public String getCommandName() {
            return "abc";
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/abc <gui|scan|start|stop|buy|craft|preset|sell|stash|delay|jitter|hud|reset|status>";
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
                sendChat(EnumChatFormatting.YELLOW + "AutoBazaarCrafter v4.1 Commands:");
                sendChat("/abc gui (or press O) | /abc scan");
                sendChat("/abc buy <item> | /abc craft <item>");
                sendChat("/abc preset <list|load <name>|add <name> <buy> | <craft>>");
                sendChat("/abc sell <on|off> | /abc stash <on|off> | /abc delay <ticks>");
                sendChat("/abc hud <toggle|x y> | /abc start | /abc stop | /abc reset");
                return;
            }

            String sub = args[0].toLowerCase();
            if ("gui".equals(sub) || "config".equals(sub)) {
                openGuiNextTick = true;
            } else if ("scan".equals(sub)) {
                printTopScannedFlips();
            } else if ("start".equals(sub)) {
                startMod();
            } else if ("stop".equals(sub)) {
                stopMod("Stopped via command.");
            } else if ("reset".equals(sub)) {
                resetStats();
            } else if ("buy".equals(sub) && args.length >= 2) {
                buyMaterial = joinArgs(args, 1);
                saveConfig();
                sendChat(EnumChatFormatting.GREEN + "Buy material: " + EnumChatFormatting.AQUA + buyMaterial);
            } else if ("craft".equals(sub) && args.length >= 2) {
                craftTarget = joinArgs(args, 1);
                saveConfig();
                sendChat(EnumChatFormatting.GREEN + "Craft target: " + EnumChatFormatting.YELLOW + craftTarget);
            } else if ("sell".equals(sub) && args.length >= 2) {
                autoSell = "on".equalsIgnoreCase(args[1]) || "true".equalsIgnoreCase(args[1]);
                saveConfig();
                sendChat(EnumChatFormatting.GREEN + "Auto-Sell: " + (autoSell ? "ON" : "OFF"));
            } else if ("stash".equals(sub) && args.length >= 2) {
                autoStash = "on".equalsIgnoreCase(args[1]) || "true".equalsIgnoreCase(args[1]);
                saveConfig();
                sendChat(EnumChatFormatting.GREEN + "Auto-Stash: " + (autoStash ? "ON" : "OFF"));
            } else if ("delay".equals(sub) && args.length >= 2) {
                try {
                    clickDelayTicks = Math.max(2, Integer.parseInt(args[1]));
                    saveConfig();
                    sendChat(EnumChatFormatting.GREEN + "Delay set to " + clickDelayTicks + " ticks.");
                } catch (NumberFormatException e) {
                    sendChat(EnumChatFormatting.RED + "Invalid number.");
                }
            } else if ("jitter".equals(sub) && args.length >= 2) {
                try {
                    jitterTicks = Math.max(0, Integer.parseInt(args[1]));
                    saveConfig();
                    sendChat(EnumChatFormatting.GREEN + "Jitter set to 0-" + jitterTicks + " ticks.");
                } catch (NumberFormatException e) {
                    sendChat(EnumChatFormatting.RED + "Invalid number.");
                }
            } else if ("hud".equals(sub) && args.length >= 2) {
                if ("toggle".equalsIgnoreCase(args[1])) {
                    hudEnabled = !hudEnabled;
                    saveConfig();
                    sendChat(EnumChatFormatting.GREEN + "HUD: " + (hudEnabled ? "ON" : "OFF"));
                } else if (args.length >= 3) {
                    try {
                        hudX = Integer.parseInt(args[1]);
                        hudY = Integer.parseInt(args[2]);
                        saveConfig();
                        sendChat(EnumChatFormatting.GREEN + "HUD moved to (" + hudX + ", " + hudY + ").");
                    } catch (NumberFormatException e) {
                        sendChat(EnumChatFormatting.RED + "Usage: /abc hud <x> <y>");
                    }
                }
            } else if ("preset".equals(sub) && args.length >= 2) {
                String action = args[1].toLowerCase();
                if ("list".equals(action)) {
                    sendChat(EnumChatFormatting.YELLOW + "Saved Presets:");
                    for (Map.Entry<String, String> entry : presets.entrySet()) {
                        sendChat(EnumChatFormatting.AQUA + entry.getKey() + EnumChatFormatting.GRAY + " -> " + entry.getValue().replace("|", " -> "));
                    }
                } else if ("load".equals(action) && args.length >= 3) {
                    String val = presets.get(args[2].toLowerCase());
                    if (val == null || !val.contains("|")) {
                        sendChat(EnumChatFormatting.RED + "Preset not found.");
                    } else {
                        String[] parts = val.split("\\|", 2);
                        buyMaterial = parts[0].trim();
                        craftTarget = parts[1].trim();
                        saveConfig();
                        sendChat(EnumChatFormatting.GREEN + "Loaded: " + buyMaterial + " -> " + craftTarget);
                    }
                } else if ("add".equals(action) && args.length >= 4) {
                    String rest = joinArgs(args, 3);
                    if (!rest.contains("|")) {
                        sendChat(EnumChatFormatting.RED + "Use '|' between buy and craft items.");
                    } else {
                        presets.put(args[2].toLowerCase(), rest);
                        saveConfig();
                        sendChat(EnumChatFormatting.GREEN + "Saved preset '" + args[2].toLowerCase() + "'.");
                    }
                }
            } else if ("status".equals(sub)) {
                double net = totalEarned - totalSpent;
                sendChat("ON: " + enabled + " | Buy: " + buyMaterial + " | Craft: " + craftTarget + " | Profit: " + formatCoins(net));
            }
        }
    }
}
