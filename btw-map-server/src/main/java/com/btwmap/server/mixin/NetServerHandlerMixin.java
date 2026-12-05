package com.btwmap.server.mixin;

import com.btwmap.server.BtwMapServerMod;
import com.btwmap.server.network.PlayerTrackerManager;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.NetServerHandler;
import net.minecraft.src.Packet250CustomPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class NetServerHandlerMixin {
    @Shadow
    public EntityPlayerMP playerEntity;

    @Inject(method = "handleCustomPayload(Lnet/minecraft/src/Packet250CustomPayload;)V", at = @At("HEAD"), cancellable = true)
    private void btwMap$onCustomPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        PlayerTrackerManager manager = BtwMapServerMod.getTrackerManager();
        if (manager != null && manager.handleIncomingCustomPayload((NetServerHandler) (Object) this, packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleErrorMessage(Ljava/lang/String;[Ljava/lang/Object;)V", at = @At("HEAD"))
    private void btwMap$onErrorDisconnect(String reason, Object[] params, CallbackInfo ci) {
        PlayerTrackerManager manager = BtwMapServerMod.getTrackerManager();
        if (manager != null) {
            manager.unregisterPlayer(this.playerEntity);
        }
    }
}
