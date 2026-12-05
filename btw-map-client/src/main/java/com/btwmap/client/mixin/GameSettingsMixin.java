package com.btwmap.client.mixin;

import com.btwmap.client.input.MapKeyBindings;
import net.minecraft.src.GameSettings;
import net.minecraft.src.KeyBinding;
import net.minecraft.src.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;

@Mixin(GameSettings.class)
public abstract class GameSettingsMixin {
    @Shadow
    public KeyBinding[] keyBindings;

    /**
     * Inject right before loadOptions() so our custom KeyBindings are automatically loaded from
     * and saved back into options.txt, and appear in Options -> Controls.
     */
    @Inject(
            method = "<init>(Lnet/minecraft/src/Minecraft;Ljava/io/File;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/src/GameSettings;loadOptions()V")
    )
    private void btwMap$registerKeyBindings(Minecraft mc, File optionsDir, CallbackInfo ci) {
        this.keyBindings = MapKeyBindings.appendTo(this.keyBindings);
    }

    @Inject(method = "getKeyBindingDescription(I)Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void btwMap$getKeyBindingDescription(int index, CallbackInfoReturnable<String> cir) {
        if (this.keyBindings != null && index >= 0 && index < this.keyBindings.length) {
            KeyBinding kb = this.keyBindings[index];
            if (kb != null) {
                String label = MapKeyBindings.getDisplayLabel(kb.keyDescription);
                if (label != null) {
                    cir.setReturnValue(label);
                }
            }
        }
    }
}
