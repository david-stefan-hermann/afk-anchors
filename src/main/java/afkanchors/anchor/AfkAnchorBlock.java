package afkanchors.anchor;

import afkanchors.Config;
import afkanchors.net.AnchorNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;

/**
 * An AFK Anchor: set down, it registers itself with its owner and a statue of the owner appears on top of it,
 * facing the way the block faces, awake for the configured hours. A right click opens its clock, where the owner
 * sets the active time and wakes or sleeps the statue. While the statue is awake the figure on the block's face
 * glints ({@link #AWAKE}).
 */
public class AfkAnchorBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty AWAKE = BooleanProperty.create("awake");

    public AfkAnchorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(AWAKE, false));
    }

    /** Shows the statue's state on the block, if its chunk is loaded (else when it loads, see AnchorRegistry). */
    public static void showAwake(MinecraftServer server, GlobalPos pos, boolean awake) {
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null || !level.isLoaded(pos.pos())) return;
        BlockState state = level.getBlockState(pos.pos());
        if (state.getBlock() instanceof AfkAnchorBlock && state.getValue(AWAKE) != awake) {
            level.setBlock(pos.pos(), state.setValue(AWAKE, awake), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING, AWAKE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // the statue looks at the player who set the block down, like the player would want to see its face
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AfkAnchorBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel serverLevel) || !(level.getBlockEntity(pos) instanceof AfkAnchorBlockEntity anchor)) return;
        anchor.setOwner(placer instanceof Player player ? player : null);
        GlobalPos where = GlobalPos.of(serverLevel.dimension(), pos.immutable());
        AnchorRegistry.get(serverLevel.getServer()).addAfkAnchor(serverLevel.getServer(),
                AfkAnchorEntry.fresh(where, anchor.owner(), anchor.ownerName(), ChunkAnchorBlock.anvilName(stack), Config.get().defaultActiveHours()));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) {
            AnchorNetwork.openAfkAnchor(serverPlayer, GlobalPos.of(level.dimension(), pos.immutable()), false);
        }
        return InteractionResult.SUCCESS_SERVER;
    }
}
