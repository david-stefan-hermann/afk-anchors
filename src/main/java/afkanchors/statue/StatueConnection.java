package afkanchors.statue;

import afkanchors.mixin.ConnectionAccessor;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;

/**
 * A statue's connection: nobody is at the other end, so every packet the server sends it is dropped. An embedded
 * channel makes it count as open (ender pearls and some mods ask). Adapted from Carpet's FakeClientConnection
 * (gnembon, MIT).
 */
public class StatueConnection extends Connection {
    public StatueConnection() {
        super(PacketFlow.SERVERBOUND);
        ((ConnectionAccessor) this).afkanchors$setChannel(new EmbeddedChannel());
    }

    @Override
    public void setReadOnly() {
    }

    @Override
    public void send(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {
    }

    @Override
    public void handleDisconnection() {
    }

    @Override
    public void setListenerForServerboundHandshake(PacketListener listener) {
    }

    @Override
    public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) {
    }
}
