package thaumcraft.scanning;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import thaumcraft.scanning.client.InventoryAspectTooltip;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Optional one-way synchronization of public gameplay definitions, not scan data. */
public final class AspectTooltipNetwork {
    private static final int MAX_BYTES = 786_432;
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath("thaumcraft", "aspect_tooltip"), () -> "1",
            NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));

    private AspectTooltipNetwork() {}

    static void register() {
        CHANNEL.registerMessage(0, Definitions.class, Definitions::encode, Definitions::decode, Definitions::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void sync(OnDatapackSyncEvent event) {
        byte[] bytes = AspectRegistry.tooltipDefinitions();
        for (var player : event.getPlayers()) {
            if (player.connection != null && CHANNEL.isRemotePresent(player.connection.connection))
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Definitions(bytes));
        }
    }

    static byte[] encodeDefinitions(Map<ResourceLocation, JsonElement> definitions) {
        JsonObject root = new JsonObject();
        definitions.forEach((id, rule) -> root.add(id.toString(), rule));
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= MAX_BYTES) return bytes;
        LogUtils.getLogger().warn("Thaumcraft aspect tooltip data exceeds its sync limit; client tooltips are disabled");
        return new byte[0];
    }

    public static Map<ResourceLocation, JsonElement> decodeDefinitions(byte[] bytes) {
        if (bytes.length == 0) return Map.of();
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Thaumcraft tooltip data exceeds its sync limit");
        JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        Map<ResourceLocation, JsonElement> definitions = new HashMap<>();
        root.entrySet().forEach(entry -> definitions.put(new ResourceLocation(entry.getKey()), entry.getValue()));
        return Map.copyOf(definitions);
    }

    private record Definitions(byte[] bytes) {
        private static void encode(Definitions packet, FriendlyByteBuf buffer) { buffer.writeByteArray(packet.bytes); }
        private static Definitions decode(FriendlyByteBuf buffer) { return new Definitions(buffer.readByteArray(MAX_BYTES)); }
        private static void handle(Definitions packet, Supplier<NetworkEvent.Context> context) {
            var ctx = context.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> InventoryAspectTooltip.receive(packet.bytes)));
            ctx.setPacketHandled(true);
        }
    }
}
