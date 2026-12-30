package com.scryhat.experience.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.scryhat.experience.Experience;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Points from advancements, the only ones that don't come from orbs or a command. */
@Mixin(AdvancementRewards.class)
abstract class AdvancementRewardsMixin {
	@WrapOperation(method = "grant", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;giveExperiencePoints(I)V"))
	private void scryhatexperience$gain(ServerPlayer player, int points, Operation<Void> give) {
		give.call(player, Experience.gained(points, player.getRandom()));
	}
}
