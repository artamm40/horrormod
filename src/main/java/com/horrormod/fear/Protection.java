package com.horrormod.fear;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * How lit it is around a player decides how often things happen: in the light seldom, in half light as usual,
 * in the dark often. The server and the indicator on screen use the same numbers.
 */
public class Protection {
    /** 0 dark, 1 dim, 2 half light, 3 bright. */
    public static int level(LivingEntity who) {
        int light = light(who);
        return light >= 11 ? 3 : light >= 8 ? 2 : light >= 4 ? 1 : 0;
    }

    /** 0..15: lamps and fire, daylight, or a light source held in either hand. */
    public static int light(LivingEntity who) {
        int held = who instanceof Player p ? Math.max(glow(p.getMainHandItem()), glow(p.getOffhandItem())) : 0;
        return Mth.clamp(Math.max(placed(who), held), 0, 15);
    }

    private static int placed(LivingEntity who) {
        Level level = who.level();
        BlockPos pos = BlockPos.containing(who.getX(), who.getEyeY(), who.getZ());
        int block = level.getBrightness(LightLayer.BLOCK, pos);
        int sky = level.getBrightness(LightLayer.SKY, pos) - skyDarkness(level);
        return Math.max(block, sky);
    }

    /** The vanilla formula; computed here because the client does not keep this value up to date. */
    private static int skyDarkness(Level level) {
        double rain = 1.0 - level.getRainLevel(1.0F) * 5.0F / 16.0;
        double thunder = 1.0 - level.getThunderLevel(1.0F) * 5.0F / 16.0;
        double sun = 0.5 + 2.0 * Mth.clamp(Mth.cos(level.getTimeOfDay(1.0F) * Mth.TWO_PI), -0.25, 0.25);
        return (int) ((1.0 - sun * rain * thunder) * 11.0);
    }

    private static int glow(ItemStack stack) {
        if (com.horrormod.item.FlashlightItem.isOn(stack)) {
            return 9 + Math.round(5 * com.horrormod.item.FlashlightItem.charge(stack));
        }
        return stack.getItem() instanceof BlockItem item
                ? item.getBlock().defaultBlockState().getLightEmission() : 0;
    }
}
