package dev.pirateskin.mixin;

import dev.pirateskin.PirateSkinClient;
import dev.pirateskin.SkinPreview;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class LocalPlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void pirateskin$applyLocalSkin(CallbackInfoReturnable<PlayerSkin> callback) {
        SkinPreview selected = PirateSkinClient.activeSkin();
        if ((Object) this instanceof LocalPlayer && selected != null) {
            callback.setReturnValue(selected.applyTo(callback.getReturnValue()));
        }
    }
}
