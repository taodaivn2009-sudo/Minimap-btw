package com.btwmap.client.mixin;

import com.btwmap.client.BtwMapClientMod;
import com.btwmap.client.network.ClientNetworkManager;
import net.minecraft.src.NetClientHandler;
import net.minecraft.src.Packet1Login;
import net.minecraft.src.Packet250CustomPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class NetClientHandlerMixin {
    @Inject(method = "handleLogin(Lnet/minecraft/src/Packet1Login;)V", at = @At("TAIL"))
    private void btwMap$onLogin(Packet1Login packet, CallbackInfo ci) {
        ClientNetworkManager manager = BtwMapClientMod.getNetworkManager();
        if (manager != null) {
            manager.onLogin();
        }
    }

    @Inject(method = "handleCustomPayload(Lnet/minecraft/src/Packet250CustomPayload;)V", at = @At("HEAD"), cancellable = true)
    private void btwMap$onCustomPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        ClientNetworkManager manager = BtwMapClientMod.getNetworkManager();
        if (manager != null && manager.handleIncomingCustomPayload(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "disconnect()V", at = @At("HEAD"))
    private void btwMap$onDisconnect(CallbackInfo ci) {
        ClientNetworkManager manager = BtwMapClientMod.getNetworkManager();
        if (manager != null) {
            manager.onDisconnectOrWorldUnload();
        }
    }
}
