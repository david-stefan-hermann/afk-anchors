package afkanchors.anchor;

import afkanchors.AnchorEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import afkanchors.AFKAnchors;

import java.util.UUID;

/**
 * A Chunk Anchor's memory: its owner, for the registry and the client. The registry is the truth about what it
 * loads; the block entity only tells the registry when the block goes.
 */
public class ChunkAnchorBlockEntity extends BlockEntity {
    private UUID owner = Util.NIL_UUID;
    private String ownerName = "";

    public ChunkAnchorBlockEntity(BlockPos pos, BlockState state) {
        super(AFKAnchors.CHUNK_ANCHOR_ENTITY, pos, state);
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    /** No player (a machine set it down): the nil uuid, which only operators may edit. */
    public void setOwner(Player player) {
        owner = player == null ? Util.NIL_UUID : player.getUUID();
        ownerName = player == null ? "" : player.getGameProfile().name();
        setChanged();
    }

    public GlobalPos globalPos() {
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    public int radius() {
        return getBlockState().getBlock() instanceof ChunkAnchorBlock block ? block.radius : 0;
    }

    /** The block is replaced or broken: the registry drops it. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel) {
            AnchorRegistry.get(serverLevel.getServer()).removeChunkAnchor(serverLevel.getServer(), GlobalPos.of(serverLevel.dimension(), pos));
        }
    }

    /**
     * Something removed the block without the side effects above (a contraption, a mod): a tick later the registry
     * checks whether an anchor still stands here. A chunk unloading also removes its block entities; then the block
     * is still there (or not loaded), and nothing happens.
     */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (!(level instanceof ServerLevel serverLevel)) return;
        BlockPos pos = worldPosition.immutable();
        AnchorEvents.nextTick(() -> {
            if (!serverLevel.isLoaded(pos) || serverLevel.getBlockState(pos).getBlock() instanceof ChunkAnchorBlock) return;
            AnchorRegistry.get(serverLevel.getServer()).removeChunkAnchor(serverLevel.getServer(), GlobalPos.of(serverLevel.dimension(), pos));
        });
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.store("owner", UUIDUtil.CODEC, owner);
        out.putString("owner_name", ownerName);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        owner = in.read("owner", UUIDUtil.CODEC).orElse(Util.NIL_UUID);
        ownerName = in.getStringOr("owner_name", "");
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveCustomOnly(registries);
    }
}
