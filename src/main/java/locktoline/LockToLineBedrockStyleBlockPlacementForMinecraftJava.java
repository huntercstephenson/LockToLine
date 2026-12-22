package locktoline;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LockToLineBedrockStyleBlockPlacementForMinecraftJava implements ClientModInitializer {
	public static final String MOD_ID = "locktoline-bedrock-style-block-placement-for-minecraft-java";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final double REACH = 4.5;
	private static final int PLACE_DELAY_TICKS = 4;

	// The last three blocks placed during the current hold (a = oldest, c = newest)
	private static BlockPos a, b, c;
	// Non-null means the line is locked and points in this direction
	private static Direction lockDir = null;
	private static int cooldown = 0;
	// True while WE are placing, so our own placements don't trigger the callback below
	private static boolean injecting = false;

	@Override
	public void onInitializeClient() {
		// Runs whenever the game tries to place or use a block
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			Minecraft mc = Minecraft.getInstance();
			if (player != mc.player || hand != InteractionHand.MAIN_HAND || injecting) {
				return InteractionResult.PASS;
			}
			if (!(player.getItemInHand(hand).getItem() instanceof BlockItem)) {
				return InteractionResult.PASS;
			}
			// Locked: cancel the normal crosshair placement
			if (lockDir != null) {
				return InteractionResult.FAIL;
			}
			recordPlacement(hit.getBlockPos().relative(hit.getDirection()));
			return InteractionResult.PASS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(LockToLineBedrockStyleBlockPlacementForMinecraftJava::onTick);
		LOGGER.info("LockToLine loaded");
	}

	private static void recordPlacement(BlockPos pos) {
		if (pos.equals(c)) {
			return;
		}
		a = b;
		b = c;
		c = pos;
		if (a != null) {
			int dx1 = b.getX() - a.getX(), dy1 = b.getY() - a.getY(), dz1 = b.getZ() - a.getZ();
			int dx2 = c.getX() - b.getX(), dy2 = c.getY() - b.getY(), dz2 = c.getZ() - b.getZ();
			if (dx1 == dx2 && dy1 == dy2 && dz1 == dz2) {
				// null if the step isn't exactly one block along one axis
				lockDir = dirFromStep(dx1, dy1, dz1);
			}
		}
	}

	private static Direction dirFromStep(int dx, int dy, int dz) {
		if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) {
			return null;
		}
		if (dx == 1) return Direction.EAST;
		if (dx == -1) return Direction.WEST;
		if (dy == 1) return Direction.UP;
		if (dy == -1) return Direction.DOWN;
		if (dz == 1) return Direction.SOUTH;
		return Direction.NORTH;
	}

	private static void reset() {
		a = null;
		b = null;
		c = null;
		lockDir = null;
		cooldown = 0;
	}

	// True if your crosshair is pointing at the given block (look ray vs. the block's cube)
	private static boolean aimingAtBlock(Minecraft mc, BlockPos pos) {
		Vec3 eye = mc.player.getEyePosition();
		Vec3 look = mc.player.getLookAngle();
		double[] o = {eye.x, eye.y, eye.z};
		double[] dir = {look.x, look.y, look.z};
		double[] lo = {pos.getX(), pos.getY(), pos.getZ()};
		double tMin = 0.0;
		double tMax = REACH;
		for (int i = 0; i < 3; i++) {
			if (Math.abs(dir[i]) < 1e-9) {
				if (o[i] < lo[i] || o[i] > lo[i] + 1.0) {
					return false;
				}
			} else {
				double t1 = (lo[i] - o[i]) / dir[i];
				double t2 = (lo[i] + 1.0 - o[i]) / dir[i];
				if (t1 > t2) {
					double tmp = t1;
					t1 = t2;
					t2 = tmp;
				}
				tMin = Math.max(tMin, t1);
				tMax = Math.min(tMax, t2);
				if (tMin > tMax) {
					return false;
				}
			}
		}
		return true;
	}

	private static void onTick(Minecraft mc) {
		// Letting go of the place button ends the line
		if (mc.player == null || mc.level == null || mc.gameMode == null
				|| !mc.options.keyUse.isDown()) {
			reset();
			return;
		}
		if (lockDir == null) {
			return;
		}
		if (!(mc.player.getMainHandItem().getItem() instanceof BlockItem)) {
			reset();
			return;
		}
		// The block we're building from must still exist (the server may have rejected it)
		if (mc.level.getBlockState(c).isAir()) {
			reset();
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}

		BlockPos next = c.relative(lockDir);
		if (!mc.level.getBlockState(next).isAir()) {
			return; // line is blocked, wait until you release
		}
		// Keep building only while you're aiming at the last placed block, like Bedrock
		if (!aimingAtBlock(mc, c)) {
			return;
		}
		// Click the face of the last block that points along the line
		Vec3 hitPos = Vec3.atCenterOf(c).add(
				lockDir.getStepX() * 0.5, lockDir.getStepY() * 0.5, lockDir.getStepZ() * 0.5);
		if (mc.player.getEyePosition().distanceToSqr(hitPos) > REACH * REACH) {
			return; // out of reach, wait for you to walk closer
		}
		BlockHitResult target = new BlockHitResult(hitPos, lockDir, c, false);

		InteractionResult result;
		injecting = true;
		try {
			result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, target);
		} finally {
			injecting = false;
		}
		if (result.consumesAction()) {
			recordPlacement(next);
		}
		cooldown = PLACE_DELAY_TICKS;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
