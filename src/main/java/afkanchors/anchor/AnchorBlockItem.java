package afkanchors.anchor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** The anchors' item: placing one is refused when the player has reached the server's limit for that kind. */
public class AnchorBlockItem extends BlockItem {
    private final AnchorKind kind;

    public AnchorBlockItem(Block block, Properties properties, AnchorKind kind) {
        super(block, properties);
        this.kind = kind;
    }

    public AnchorKind kind() {
        return kind;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
            int limit = kind.limit();
            if (limit > 0 && AnchorRegistry.get(player.level().getServer()).count(kind, player.getUUID()) >= limit) {
                player.sendOverlayMessage(Component.translatable("message.afkanchors.limit." + kind.key(), limit));
                // the client knows nothing of the limit: it has set the block down and taken the item already
                Inventory inventory = player.getInventory();
                int slot = context.getHand() == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : inventory.getSelectedSlot();
                player.connection.send(inventory.createInventoryUpdatePacket(slot));
                return InteractionResult.FAIL;
            }
        }
        return super.place(context);
    }
}
