package furrynix.grenadehelper.visuals;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Detection of renderer mods the mod steps aside for. */
public final class ShaderCompat {
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static MethodHandle irisInstance;
    private static MethodHandle irisPackInUse;
    private static boolean irisResolved;

    private ShaderCompat() {
    }

    /** True while an Iris shader pack renders the world; it then owns the sky and the lighting. */
    public static boolean shaderPackActive() {
        if (!IRIS) {
            return false;
        }
        try {
            if (!irisResolved) {
                irisResolved = true;
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                irisInstance = lookup.findStatic(api, "getInstance", MethodType.methodType(api));
                irisPackInUse = lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class));
            }
            if (irisInstance == null || irisPackInUse == null) {
                return false;
            }
            return (boolean) irisPackInUse.invoke(irisInstance.invoke());
        } catch (Throwable unavailable) {
            irisInstance = null;
            irisPackInUse = null;
            return false;
        }
    }
}
