package com.btwmap.client.mixin;

import com.btwmap.client.BtwMapClientMod;
import net.minecraft.src.GuiIngame;
import net.minecraft.src.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiIngame.class)
public abstract class GuiIngameMixin {
    @Shadow
    @Final
    private Minecraft mc;

    @Inject(method = "renderGameOverlay(FZII)V", at = @At("TAIL"))
    private void btwMap$onRenderGameOverlay(float partialTicks, boolean hasScreen, int mouseX, int mouseY, CallbackInfo ci) {
        BtwMapClientMod.onRenderHud(this.mc);
    }
}
