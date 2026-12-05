package com.btwmap.client.mixin;

import com.btwmap.client.BtwMapClientMod;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "runTick()V", at = @At("TAIL"))
    private void btwMap$onClientTick(CallbackInfo ci) {
        BtwMapClientMod.onClientTick((Minecraft) (Object) this);
    }

    @Inject(method = "loadWorld(Lnet/minecraft/src/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void btwMap$onLoadWorld(WorldClient newWorld, String loadingMessage, CallbackInfo ci) {
        BtwMapClientMod.onWorldChanged((Minecraft) (Object) this, newWorld);
    }
}
