package com.horrormod.client;

import com.horrormod.entity.DoubleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Draws the double exactly like the player it copies. */
public class DoubleRenderer extends LivingEntityRenderer<DoubleEntity, PlayerModel<DoubleEntity>> {
    private final PlayerModel<DoubleEntity> wide, slim;

    public DoubleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wide = model;
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
    }

    private static PlayerInfo info(DoubleEntity e) {
        UUID owner = e.owner();
        var connection = Minecraft.getInstance().getConnection();
        return owner == null || connection == null ? null : connection.getPlayerInfo(owner);
    }

    @Override
    public void render(DoubleEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        PlayerInfo info = info(e);
        model = info != null && "slim".equals(info.getModelName()) ? slim : wide;
        model.crouching = e.isCrouching();
        model.rightArmPose = e.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.leftArmPose = e.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    protected void scale(DoubleEntity e, PoseStack pose, float partial) {
        pose.scale(0.9375F, 0.9375F, 0.9375F); // the size players are drawn at
    }

    @Override
    public ResourceLocation getTextureLocation(DoubleEntity e) {
        PlayerInfo info = info(e);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin();
    }
}
