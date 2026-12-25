package com.rost.visuals.mixin.client;

import com.rost.visuals.RostVisualsClient;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void onRenderClouds(CallbackInfo ci) {
		if (RostVisualsClient.fpsBoostEnabled) {
			ci.cancel();
		}
	}
}
