package com.btwmap.server.mixin;

import com.btwmap.server.BtwMapServerMod;
import com.btwmap.server.network.PlayerTrackerManager;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.ServerConfigurationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class ServerConfigurationManagerMixin {
    @Inject(method = "playerLoggedOut(Lnet/minecraft/src/EntityPlayerMP;)V", at = @At("HEAD"))
    private void btwMap$onPlayerLoggedOut(EntityPlayerMP player, CallbackInfo ci) {
        PlayerTrackerManager manager = BtwMapServerMod.getTrackerManager();
        if (manager != null) {
            manager.unregisterPlayer(player);
        }
    }
}
