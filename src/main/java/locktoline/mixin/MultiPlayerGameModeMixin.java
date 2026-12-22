package locktoline.mixin;

import locktoline.LockToLineBedrockStyleBlockPlacementForMinecraftJava;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {

	// Refuse to start mining a block that isn't the next one in the locked line
	@Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
	private void locktoline$gateStart(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (!LockToLineBedrockStyleBlockPlacementForMinecraftJava.allowBreak(pos)) {
			cir.setReturnValue(false);
		}
	}

	// Same check while mining continues (survival progress)
	@Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
	private void locktoline$gateContinue(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (!LockToLineBedrockStyleBlockPlacementForMinecraftJava.allowBreak(pos)) {
			cir.setReturnValue(false);
		}
	}

	// Tell the mod whenever a block gets broken
	@Inject(method = "destroyBlock", at = @At("HEAD"), require = 0)
	private void locktoline$onBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		LockToLineBedrockStyleBlockPlacementForMinecraftJava.onBlockBroken(pos);
	}
}
