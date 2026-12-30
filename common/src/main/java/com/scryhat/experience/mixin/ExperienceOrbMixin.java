package com.scryhat.experience.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.scryhat.experience.Experience;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Points from orbs. This is after Mending has taken its share, so that repairs as much as in the base game. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
	@WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;giveExperiencePoints(I)V"))
	private void scryhatexperience$gain(Player player, int points, Operation<Void> give) {
		give.call(player, Experience.gained(points, player.getRandom()));
	}
}
