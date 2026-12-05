package com.btwmap.server.mixin;

import com.btwmap.server.BtwMapServerMod;
import com.btwmap.server.network.PlayerTrackerManager;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void btwMap$onServerTick(CallbackInfo ci) {
        PlayerTrackerManager manager = BtwMapServerMod.getTrackerManager();
        if (manager != null) {
            manager.onServerTick((MinecraftServer) (Object) this);
        }
    }
}
