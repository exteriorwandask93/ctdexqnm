package furrynix.grenadehelper.afk;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;

/**
 * Client-side Anti-AFK: after three minutes without input (movement and action keys, turning the view, moving the
 * mouse, changing the hotbar slot) the player performs one ordinary jump, then the idle period starts over. Nothing
 * is sent to the server beyond the movement a normal jump produces.
 */
public final class AntiAfkController {
    private static final float LOOK_EPSILON_DEG = 0.01F;
    private static final AntiAfkTimer TIMER = new AntiAfkTimer();
    private static float lastYaw;
    private static float lastPitch;
    private static int lastSlot = -1;
    private static double lastCursorX;
    private static double lastCursorY;
    private static boolean lookKnown;

    private AntiAfkController() {
    }

    /** Call once per client tick. */
    public static void tick(MinecraftClient client, boolean enabled) {
        ClientPlayerEntity player = client.player;
        boolean inGame = player != null && client.world != null;
        if (!enabled || !inGame) {
            lookKnown = false;
            TIMER.update(0L, enabled, false, false, false);
            return;
        }
        boolean activity = detectActivity(client, player);
        long nowMs = System.nanoTime() / 1_000_000L;
        if (TIMER.update(nowMs, true, true, activity, canJump(client, player))) {
            player.jump();
        }
    }

    /** Seconds without input in the current idle period; 0 while the feature is off or outside a world. */
    public static long idleSeconds() {
        return TIMER.idleMs(System.nanoTime() / 1_000_000L) / 1000L;
    }

    private static boolean detectActivity(MinecraftClient client, ClientPlayerEntity player) {
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        int slot = player.getInventory().getSelectedSlot();
        // The cursor also covers mouse movement inside menus and the inventory, where the view does not turn.
        double cursorX = client.mouse.getX();
        double cursorY = client.mouse.getY();
        boolean changed = lookKnown && (Math.abs(yaw - lastYaw) > LOOK_EPSILON_DEG
                || Math.abs(pitch - lastPitch) > LOOK_EPSILON_DEG || slot != lastSlot
                || cursorX != lastCursorX || cursorY != lastCursorY);
        lastYaw = yaw;
        lastPitch = pitch;
        lastSlot = slot;
        lastCursorX = cursorX;
        lastCursorY = cursorY;
        lookKnown = true;
        GameOptions o = client.options;
        return changed
                || o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed()
                || o.jumpKey.isPressed() || o.sneakKey.isPressed() || o.sprintKey.isPressed()
                || o.attackKey.isPressed() || o.useKey.isPressed() || o.pickItemKey.isPressed()
                || o.dropKey.isPressed() || o.swapHandsKey.isPressed();
    }

    /** Only a plain standing jump: on the ground, alive, in control of the own body, and the world is running. */
    private static boolean canJump(MinecraftClient client, ClientPlayerEntity player) {
        return !client.isPaused()
                && player.isAlive()
                && !player.isSpectator()
                && player.isOnGround()
                && !player.hasVehicle()
                && !player.isSleeping()
                && !player.getAbilities().flying
                && !player.isTouchingWater()
                && !player.isInLava();
    }
}
