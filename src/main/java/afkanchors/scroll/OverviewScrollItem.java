package afkanchors.scroll;

import afkanchors.net.AnchorNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** The Overview Scroll: a right click opens the list of every anchor on the server. */
public class OverviewScrollItem extends Item {
    public OverviewScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) AnchorNetwork.openScroll(serverPlayer);
        return InteractionResult.SUCCESS_SERVER;
    }
}
