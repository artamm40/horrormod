package com.horrormod.block;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A trunk with the bark torn off by antlers. */
public class ScarredLogBlock extends Block {
    public enum Wood implements StringRepresentable {
        OAK, SPRUCE, BIRCH, DARK_OAK;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Wood> WOOD = EnumProperty.create("wood", Wood.class);

    public ScarredLogBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WOOD, Wood.OAK));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WOOD);
    }
}
