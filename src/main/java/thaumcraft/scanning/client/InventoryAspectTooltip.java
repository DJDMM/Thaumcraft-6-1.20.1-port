package thaumcraft.scanning.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.scanning.AspectRegistry;
import thaumcraft.scanning.AspectTooltipNetwork;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** An inline component for Shift-hover, separate from discovery and world-space scanning. */
@Mod.EventBusSubscriber(modid = "thaumcraft", value = Dist.CLIENT)
public final class InventoryAspectTooltip {
    private static Map<ResourceLocation, JsonElement> synchronizedRules;
    private static Map<ResourceLocation, JsonElement> bundledRules;
    private static ClientPacketListener resolverConnection;
    private static Function<ItemStack, AspectList> resolver;
    private static final Set<Item> UNRESOLVABLE = new HashSet<>();

    private InventoryAspectTooltip() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGather(RenderTooltipEvent.GatherComponents event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !(client.screen instanceof AbstractContainerScreen<?>)
                || client.mouseHandler.isMouseGrabbed() || !Screen.hasShiftDown() || event.getItemStack().isEmpty()) return;
        var entries = aspects(client, event.getItemStack());
        if (entries.isEmpty()) return;

        int width = Math.max(16, event.getScreenWidth() - 24);
        if (event.getMaxWidth() > 0) width = Math.min(width, event.getMaxWidth());
        event.getTooltipElements().add(Either.right(new IconRow(entries, ShiftTooltipLayout.create(entries.size(), width))));
    }

    private static List<Amount> aspects(Minecraft client, ItemStack stack) {
        var connection = client.getConnection();
        if (connection == null) return List.of();
        if (resolver == null || resolverConnection != connection) {
            var definitions = synchronizedRules == null ? bundled() : synchronizedRules;
            try {
                resolver = definitions.isEmpty() ? unused -> new AspectList()
                        : AspectRegistry.tooltipView(definitions, connection.getRecipeManager(), client.level.registryAccess());
            } catch (RuntimeException invalid) {
                LogUtils.getLogger().warn("Could not initialize Thaumcraft inventory aspects", invalid);
                resolver = unused -> new AspectList();
            }
            resolverConnection = connection;
            UNRESOLVABLE.clear();
        }
        if (UNRESOLVABLE.contains(stack.getItem())) return List.of();
        final AspectList values;
        try {
            values = resolver.apply(stack);
        } catch (RuntimeException invalidRecipe) {
            UNRESOLVABLE.add(stack.getItem());
            LogUtils.getLogger().warn("Could not calculate Thaumcraft tooltip aspects for {}", stack.getItem(), invalidRecipe);
            return List.of();
        }
        List<Amount> entries = new ArrayList<>();
        for (Aspect aspect : values.getAspectsSortedByAmount()) {
            int amount = values.getAmount(aspect);
            if (amount > 0) entries.add(new Amount(aspect, amount));
        }
        return List.copyOf(entries);
    }

    /**
     * Unmodified remote servers do not send aspect data. Use the pinned mod's bundled rules
     * plus the server's ordinary synced crafting recipes and tags for this fallback.
     */
    private static Map<ResourceLocation, JsonElement> bundled() {
        if (bundledRules != null) return bundledRules;
        var file = ModList.get().getModFileById("thaumcraft").getFile();
        var root = file.findResource("data", "thaumcraft", "aspects");
        Map<ResourceLocation, JsonElement> result = new HashMap<>();
        try (var paths = Files.walk(root)) {
            for (var path : paths.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json")).toList()) {
                String relative = root.relativize(path).toString().replace('\\', '/');
                try (var reader = Files.newBufferedReader(path)) {
                    result.put(ResourceLocation.fromNamespaceAndPath("thaumcraft", relative.substring(0, relative.length() - 5)),
                            JsonParser.parseReader(reader));
                }
            }
        } catch (IOException | RuntimeException invalid) {
            LogUtils.getLogger().warn("Could not load bundled Thaumcraft inventory aspects", invalid);
            result.clear();
        }
        bundledRules = Map.copyOf(result);
        return bundledRules;
    }

    public static void receive(byte[] payload) {
        try {
            synchronizedRules = AspectTooltipNetwork.decodeDefinitions(payload);
        } catch (RuntimeException invalid) {
            LogUtils.getLogger().warn("Ignoring invalid Thaumcraft inventory aspect definitions", invalid);
            synchronizedRules = Map.of();
        }
        resolver = null;
    }

    @SubscribeEvent public static void recipes(RecipesUpdatedEvent event) { resolver = null; }
    @SubscribeEvent public static void tags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) resolver = null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronizedRules = null;
        resolverConnection = null;
        resolver = null;
        UNRESOLVABLE.clear();
    }

    private record Amount(Aspect aspect, int count) {}
    private record IconRow(List<Amount> entries, ShiftTooltipLayout layout) implements TooltipComponent {}

    @Mod.EventBusSubscriber(modid = "thaumcraft", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Factories {
        private Factories() {}
        @SubscribeEvent public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
            event.register(IconRow.class, ClientIcons::new);
        }
    }

    private record ClientIcons(IconRow row) implements ClientTooltipComponent {
        @Override public int getHeight() { return row.layout.height(); }
        @Override public int getWidth(Font font) { return row.layout.width(); }

        @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            int columns = row.layout.columns();
            for (int i = 0; i < row.entries.size(); i++) {
                Amount entry = row.entries.get(i);
                int left = x + (i % columns) * ShiftTooltipLayout.STEP;
                int top = y + (i / columns) * ShiftTooltipLayout.STEP;
                int color = entry.aspect.getColor();
                graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
                try {
                    graphics.blit(entry.aspect.getImage(), left, top, 0, 0, 16, 16, 16, 16);
                } finally {
                    graphics.setColor(1F, 1F, 1F, 1F);
                }

                String count = Integer.toString(entry.count);
                var pose = graphics.pose();
                pose.pushPose();
                try {
                    pose.translate(left + 16, top + 11, 0);
                    pose.scale(.6F, .6F, 1F);
                    graphics.drawString(font, count, -font.width(count), 0, 0xFFFFFF, true);
                } finally {
                    pose.popPose();
                }
            }
        }
    }
}
