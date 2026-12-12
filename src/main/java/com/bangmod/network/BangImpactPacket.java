package com.bangmod.network;

import com.bangmod.client.impact.ClientImpactDispatcher;
import com.bangmod.impact.BangImpact;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to client: the complete Bang impact, worked out once by the server. */
public class BangImpactPacket {
    private final BangImpact impact;

    public BangImpactPacket(BangImpact impact) {
        this.impact = impact;
    }

    public BangImpactPacket(FriendlyByteBuf buf) {
        this.impact = BangImpact.read(buf);
    }

    public void encode(FriendlyByteBuf buf) {
        impact.write(buf);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientImpactDispatcher.onImpact(impact));
        ctx.get().setPacketHandled(true);
    }
}
