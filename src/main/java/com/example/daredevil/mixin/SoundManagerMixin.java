package com.example.daredevil.mixin;

import com.example.daredevil.DaredevilClient;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"))
    private void daredevil$onPlaySound(SoundInstance sound, CallbackInfo ci) {
        if (!DaredevilClient.isEnabled()) return;
        SoundCategory cat = sound.getCategory();
        if (cat == SoundCategory.AMBIENT || cat == SoundCategory.WEATHER
                || cat == SoundCategory.MUSIC || cat == SoundCategory.MASTER) return;
        DaredevilClient.registerSoundPulse(new Vec3d(sound.getX(), sound.getY(), sound.getZ()), cat);
    }
}
