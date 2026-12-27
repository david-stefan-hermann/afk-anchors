package afkanchors.anchor;

import afkanchors.net.AnchorNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A Chunk Anchor: set down, it registers itself with its owner and loads the chunk it stands in; a right click opens
 * its map, where the owner picks the chunks of its square. {@code radius} is how many chunks it reaches around its
 * own: 0, 1 or 2 for the three sizes.
 */
public class ChunkAnchorBlock extends BaseEntityBlock {
    public final int radius;

    public ChunkAnchorBlock(Properties properties, int radius) {
        super(properties);
        this.radius = radius;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChunkAnchorBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel serverLevel) || !(level.getBlockEntity(pos) instanceof ChunkAnchorBlockEntity anchor)) return;
        anchor.setOwner(placer instanceof Player player ? player : null);
        GlobalPos where = GlobalPos.of(serverLevel.dimension(), pos.immutable());
        AnchorRegistry.get(serverLevel.getServer()).addChunkAnchor(serverLevel.getServer(),
                ChunkAnchorEntry.fresh(where, radius, anchor.owner(), anchor.ownerName(), ChunkAnchorEntry.cleanName(anvilName(stack))));
    }

    /** The name the item was given in an anvil, or empty. */
    static String anvilName(ItemStack stack) {
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? "" : name.getString();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) {
            AnchorNetwork.openChunkAnchor(serverPlayer, GlobalPos.of(level.dimension(), pos.immutable()), false);
        }
        return InteractionResult.SUCCESS_SERVER;
    }
}
