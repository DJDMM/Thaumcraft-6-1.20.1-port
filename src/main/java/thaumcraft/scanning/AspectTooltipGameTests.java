package thaumcraft.scanning;

import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import thaumcraft.api.aspects.Aspect;

import java.util.Map;

@GameTestHolder("thaumcraft_tooltip_qa")
@PrefixGameTestTemplate(false)
public final class AspectTooltipGameTests {
    @GameTest(template = "empty")
    public static void tooltipMatchesServerValuesPerItem(GameTestHelper helper) {
        var world = helper.getLevel();
        var rules = AspectTooltipNetwork.decodeDefinitions(AspectRegistry.tooltipDefinitions());
        helper.assertTrue(rules.size() >= 300, "Aspect definitions not serialized");
        var view = AspectRegistry.tooltipView(rules, world.getServer().getRecipeManager(), world.registryAccess());
        for (var item : new net.minecraft.world.item.Item[] {Items.COAL, Items.TORCH, Items.OAK_PLANKS, Items.DIRT}) {
            var known = AspectRegistry.getAspects(new ItemStack(item));
            var tooltip = view.apply(new ItemStack(item, 64));
            helper.assertTrue(known.size() != 0 && known.size() == tooltip.size(), "Missing or unexpected aspects for " + item);
            for (Aspect aspect : known.getAspects()) {
                helper.assertTrue(known.getAmount(aspect) == tooltip.getAmount(aspect), "Mismatched per-item amount for " + item);
            }
        }
        helper.assertTrue(view.apply(ItemStack.EMPTY).size() == 0, "Empty stack has aspects");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tooltipOverridesAreIsolatedFromServer(GameTestHelper helper) {
        var world = helper.getLevel();
        var before = AspectRegistry.getAspects(new ItemStack(Items.COAL)).getAmount(Aspect.FIRE);
        var fixture = Map.of(new ResourceLocation("thaumcraft_tooltip_qa", "coal"), JsonParser.parseString(
                """
                {"type":"item","targets":["minecraft:coal"],"aspects":{"ignis":42}}
                """));
        var result = AspectRegistry.tooltipView(AspectTooltipNetwork.decodeDefinitions(AspectTooltipNetwork.encodeDefinitions(fixture)),
                world.getServer().getRecipeManager(), world.registryAccess());
        helper.assertTrue(result.apply(new ItemStack(Items.COAL, 64)).getAmount(Aspect.FIRE) == 42,
                "Tooltip did not use the received custom rule");
        helper.assertTrue(before == 10 && AspectRegistry.getAspects(new ItemStack(Items.COAL)).getAmount(Aspect.FIRE) == before,
                "Tooltip definitions mutated the server resolver");
        helper.succeed();
    }
}
