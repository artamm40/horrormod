package com.horrormod.fear;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/** In the light it comes for the player less often. The server and the flame on screen use the same numbers. */
public class Protection {
    /** From this light level up (0..15) the player counts as standing in the light. */
    public static final int SAFE = 8;

    public static boolean isLit(LivingEntity who) {
        return light(who) >= SAFE;
    }

    /** Lamps, fire or daylight where they stand; what they carry does not count. */
    public static boolean inLight(LivingEntity who) {
        return placed(who) >= SAFE;
    }

    /** 0..15: lamps and fire, daylight, or a light source held in either hand. */
    public static int light(LivingEntity who) {
        int held = who instanceof Player p ? Math.max(glow(p.getMainHandItem()), glow(p.getOffhandItem())) : 0;
        return Mth.clamp(Math.max(placed(who), held), 0, 15);
    }

    private static int placed(LivingEntity who) {
        Level level = who.level();
        BlockPos pos = BlockPos.containing(who.getX(), who.getEyeY(), who.getZ());
        // a lit flashlight puts light here itself: that is carried light, not a lamp
        int block = who instanceof Player p && com.horrormod.item.FlashlightItem.shines(p)
                ? 0 : level.getBrightness(LightLayer.BLOCK, pos);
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
        return stack.getItem() instanceof BlockItem item
                ? item.getBlock().defaultBlockState().getLightEmission() : 0;
    }
}
