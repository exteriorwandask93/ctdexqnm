package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import net.minecraft.item.ItemDisplayContext;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewmodelTest {
    @Test
    void volumeTracksCameraAndRejectsGroundSideBehindAndDistantProps() {
        var forward = new Vector3f(0, 0, 1);
        assertTrue(Viewmodel.inFront(0.23, -0.18, 0.55, forward));
        assertTrue(Viewmodel.inFront(0, 0, 1.6, forward));
        assertFalse(Viewmodel.inFront(0, 0, 1.61, forward));
        assertFalse(Viewmodel.inFront(0, -1.45, 0.2, forward));
        assertFalse(Viewmodel.inFront(0.4, 0, 0.05, forward));
        assertFalse(Viewmodel.inFront(0, 0, -0.3, forward));
        assertFalse(Viewmodel.inFront(0, 0, 0, forward));
        assertTrue(Viewmodel.inFront(0, -1, 0, new Vector3f(0, -1, 0)));
    }

    @Test
    void onlyEquippedInvisiblePassengerStandsQualify() {
        assertTrue(Viewmodel.attachedStand(true, true, true));
        assertFalse(Viewmodel.attachedStand(false, true, true));
        assertFalse(Viewmodel.attachedStand(true, false, true));
        assertFalse(Viewmodel.attachedStand(true, true, false));
    }

    @Test
    void unmountedDisplaysNeedWeaponTransformOrCustomModel() {
        assertTrue(Viewmodel.weaponTransform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, false));
        assertTrue(Viewmodel.weaponTransform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false));
        assertTrue(Viewmodel.weaponTransform(ItemDisplayContext.NONE, true));
        assertTrue(Viewmodel.weaponTransform(ItemDisplayContext.FIXED, true));
        assertFalse(Viewmodel.weaponTransform(ItemDisplayContext.FIXED, false));
        assertFalse(Viewmodel.weaponTransform(ItemDisplayContext.GROUND, true));
        assertFalse(Viewmodel.weaponTransform(ItemDisplayContext.GUI, true));
        assertFalse(Viewmodel.weaponTransform(ItemDisplayContext.ON_SHELF, true));
    }

    @Test
    void captureRequiresLocalFirstPersonAndAnUnclaimedTarget() {
        UiSettings.Outline s = new UiSettings.Outline();
        assertFalse(HandOutline.allowed(s, true, false, false, false, false));
        s.enabled = true;
        assertTrue(HandOutline.allowed(s, true, false, false, false, false));
        assertFalse(HandOutline.allowed(s, false, false, false, false, false));
        assertFalse(HandOutline.allowed(s, true, true, false, false, false));
        assertFalse(HandOutline.allowed(s, true, false, true, false, false));
        assertFalse(HandOutline.allowed(s, true, false, false, true, false));
        assertFalse(HandOutline.allowed(s, true, false, false, false, true));
        s.opacity = 0;
        assertFalse(HandOutline.allowed(s, true, false, false, false, false));
    }
}
