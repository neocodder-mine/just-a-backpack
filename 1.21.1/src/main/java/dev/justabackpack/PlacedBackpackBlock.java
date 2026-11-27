package dev.justabackpack;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class PlacedBackpackBlock extends BaseEntityBlock {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final MapCodec<PlacedBackpackBlock> CODEC = simpleCodec(PlacedBackpackBlock::new);
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 13, 15);
    private static final VoxelShape STRAWBERRY_SHAPE = Block.box(4, 0, 4, 12, 16, 12);
    static final int STANDARD_LIGHT_LEVEL = 6;
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final BooleanProperty RED_PARTICLES = BooleanProperty.create("red_particles");

    PlacedBackpackBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(RED_PARTICLES, false).setValue(LIT, false));
    }

    @Override
    protected MapCodec<PlacedBackpackBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RED_PARTICLES, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return styleState(defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()),
                context.getItemInHand());
    }

    static BlockState styleState(BlockState state, ItemStack stack) {
        int style = BackpackStyle.idOf(stack);
        return state.setValue(RED_PARTICLES, style == BackpackStyle.JO_39_ID || style == BackpackStyle.STRAWBERRY_ID)
                .setValue(LIT, style == 0);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof PlacedBackpack backpack) {
            BlockState updated = styleState(state, backpack.stack());
            if (updated != state) {
                level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof PlacedBackpack backpack
                && BackpackStyle.idOf(backpack.stack()) == BackpackStyle.STRAWBERRY_ID) {
            return STRAWBERRY_SHAPE;
        }
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlacedBackpack(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlacedBackpack backpack) {
            backpack.place(stack);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive() || !(level.getBlockEntity(pos) instanceof PlacedBackpack backpack)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(backpack);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PlacedBackpack backpack
                ? List.of(backpack.stack().copy()) : List.of(new ItemStack(JustABackpack.BACKPACK.get()));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof PlacedBackpack backpack) {
            popResource(level, pos, backpack.stack().copy());
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
