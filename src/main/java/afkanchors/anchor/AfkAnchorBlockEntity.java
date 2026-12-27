package afkanchors.anchor;

import afkanchors.AFKAnchors;
import afkanchors.AnchorEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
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

import java.util.UUID;

/** An AFK Anchor's memory: its owner. The registry holds the clock and the statue; see {@link ChunkAnchorBlockEntity}. */
public class AfkAnchorBlockEntity extends BlockEntity {
    private UUID owner = Util.NIL_UUID;
    private String ownerName = "";

    public AfkAnchorBlockEntity(BlockPos pos, BlockState state) {
        super(AFKAnchors.AFK_ANCHOR_ENTITY, pos, state);
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(Player player) {
        owner = player == null ? Util.NIL_UUID : player.getUUID();
        ownerName = player == null ? "" : player.getGameProfile().name();
        setChanged();
    }

    public GlobalPos globalPos() {
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel) {
            AnchorRegistry.get(serverLevel.getServer()).removeAfkAnchor(serverLevel.getServer(), GlobalPos.of(serverLevel.dimension(), pos));
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (!(level instanceof ServerLevel serverLevel)) return;
        BlockPos pos = worldPosition.immutable();
        AnchorEvents.nextTick(() -> {
            if (!serverLevel.isLoaded(pos) || serverLevel.getBlockState(pos).getBlock() instanceof AfkAnchorBlock) return;
            AnchorRegistry.get(serverLevel.getServer()).removeAfkAnchor(serverLevel.getServer(), GlobalPos.of(serverLevel.dimension(), pos));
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
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
