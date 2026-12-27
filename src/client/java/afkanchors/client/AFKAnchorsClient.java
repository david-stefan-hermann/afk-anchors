package afkanchors.client;

import afkanchors.Config;
import afkanchors.client.screen.AfkAnchorScreen;
import afkanchors.client.screen.ChunkAnchorScreen;
import afkanchors.client.screen.ScrollScreen;
import afkanchors.net.AnchorNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The client: the server's settings for the book, and the three screens the server opens. */
public final class AFKAnchorsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.Settings.TYPE,
                (payload, context) -> Config.setShown(payload.shown()));
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.OpenChunkAnchor.TYPE,
                (payload, context) -> context.client().gui.setScreen(new ChunkAnchorScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.ChunkAnchorUpdate.TYPE, (payload, context) -> {
            if (context.client().gui.screen() instanceof ChunkAnchorScreen screen) screen.accept(payload);
        });
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.OpenAfkAnchor.TYPE,
                (payload, context) -> context.client().gui.setScreen(new AfkAnchorScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.AfkAnchorUpdate.TYPE, (payload, context) -> {
            if (context.client().gui.screen() instanceof AfkAnchorScreen screen) screen.accept(payload);
        });
        ClientPlayNetworking.registerGlobalReceiver(AnchorNetwork.OpenScroll.TYPE, (payload, context) -> {
            if (context.client().gui.screen() instanceof ScrollScreen screen) screen.accept(payload);
            else context.client().gui.setScreen(new ScrollScreen(payload));
        });
        DevClientHooks.init();
    }
}
