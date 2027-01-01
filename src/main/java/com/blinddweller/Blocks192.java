package com.blinddweller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What 1.20 has and 1.19.2 has not. */
public final class Blocks192 {
    public static BlockPos at(double x, double y, double z) {
        return new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
    }

    public static BlockPos at(Vec3 v) {
        return at(v.x, v.y, v.z);
    }

    /** A sign's sixteen ways of standing. */
    public static int rotation(float yaw) {
        return Mth.floor((yaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
    }
}
