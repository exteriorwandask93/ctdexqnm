package furrynix.grenadehelper.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3fc;

/** Only consider entities already selected for this world render, never a second entity scan. */
public final class Viewmodel {
    private Viewmodel() {
    }

    public static boolean matches(MinecraftClient client, Entity entity, EntityRenderState state) {
        if (!(entity instanceof DisplayEntity.ItemDisplayEntity || entity instanceof ArmorStandEntity)
                || !HandOutline.eligible(client) || state.displayName != null || state.hasOutline() || state.onFire) {
            return false;
        }
        boolean attached = client.player.hasPassengerDeep(entity);
        if (entity instanceof ArmorStandEntity stand) {
            return attachedStand(attached, stand.isInvisible(),
                    !stand.getMainHandStack().isEmpty() || !stand.getOffHandStack().isEmpty());
        }

        var display = (DisplayEntity.ItemDisplayEntity) entity;
        var data = display.getData();
        if (data == null || data.itemStack().isEmpty() || display.getRenderState() == null) {
            return false;
        }
        if (attached) {
            return true;
        }
        if (display.hasVehicle() || display.hasPassengers() || display.hasCustomName()
                || display.getRenderState().billboardConstraints() != DisplayEntity.BillboardMode.FIXED) {
            return false;
        }
        Camera camera = client.gameRenderer.getCamera();
        Vec3d eye = camera.getCameraPos();
        double x = state.x - eye.x, y = state.y - eye.y, z = state.z - eye.z;
        if (!inFront(x, y, z, camera.getHorizontalPlane())) {
            return false;
        }
        ItemStack stack = data.itemStack();
        boolean custom = stack.contains(DataComponentTypes.CUSTOM_MODEL_DATA)
                || stack.getComponentChanges().get(DataComponentTypes.ITEM_MODEL) != null;
        return weaponTransform(data.itemTransform(), custom);
    }

    static boolean attachedStand(boolean attached, boolean invisible, boolean equipped) {
        return attached && invisible && equipped;
    }

    static boolean weaponTransform(ItemDisplayContext transform, boolean custom) {
        return transform.isFirstPerson() || custom && switch (transform) {
            case NONE, FIXED, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> true;
            default -> false;
        };
    }

    static boolean inFront(double x, double y, double z, Vector3fc forward) {
        double distanceSq = x * x + y * y + z * z;
        double along = x * forward.x() + y * forward.y() + z * forward.z();
        return distanceSq <= 1.6 * 1.6 && along > 0 && distanceSq - along * along <= 0.55 * 0.55
                && along * along >= 0.36 * distanceSq;
    }
}
