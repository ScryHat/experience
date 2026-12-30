package com.scryhat.experience.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.scryhat.experience.Experience;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** What levels cost. The base game's code for gaining and losing points and levels asks this. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@Shadow
	public int experienceLevel;

	@Shadow
	public abstract int getXpNeededForNextLevel();

	@ModifyReturnValue(method = "getXpNeededForNextLevel", at = @At("RETURN"))
	private int scryhatexperience$cost(int vanilla) {
		return Experience.cost(experienceLevel, vanilla);
	}

	@ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true)
	private int scryhatexperience$limit(int points) {
		return Experience.limit(points, getXpNeededForNextLevel());
	}
}
