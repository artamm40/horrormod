package com.blinddweller.client;

import com.blinddweller.entity.Pebble;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.block.model.ItemTransforms;

/** The pebble in flight, turning over and over. */
public final class PebbleRender extends EntityRenderer<Pebble> {
    public PebbleRender(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(Pebble pebble, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = pebble.tickCount + partial;
        pose.pushPose();
        pose.translate(0, 0.12, 0);
        pose.mulPose(Vector3f.YP.rotationDegrees(age * 17));
        pose.mulPose(Vector3f.XP.rotationDegrees(age * 31));
        pose.scale(0.75F, 0.75F, 0.75F);
        pose.translate(0, 0.33, 0); // the stone sits low in its model: turn it about its own middle
        Minecraft.getInstance().getItemRenderer().renderStatic(pebble.getItem(), ItemTransforms.TransformType.NONE, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, pebble.getId());
        pose.popPose();
        super.render(pebble, yaw, partial, pose, buffers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(Pebble pebble) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
