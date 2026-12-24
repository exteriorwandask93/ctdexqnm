package furrynix.grenadehelper.visuals;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.util.shaderc.Shaderc.*;

class SkyShaderTest {
    private static String resource(String path) throws IOException {
        try (var stream = SkyShaderTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String source(String extension) throws IOException {
        String shader = resource("/assets/furrynixclient/shaders/core/custom_sky." + extension);
        var imports = Pattern.compile("#moj_import <minecraft:([^>]+)>").matcher(shader);
        while (imports.find()) {
            String include = resource("/assets/minecraft/shaders/include/" + imports.group(1));
            shader = shader.replace(imports.group(), include.replaceFirst("#version 330", ""));
        }
        return shader;
    }

    @Test
    void compilePackagedSkyAndMotionBlurStagesWithMinecraftIncludes() throws IOException {
        long compiler = shaderc_compiler_initialize();
        long options = shaderc_compile_options_initialize();
        try {
            shaderc_compile_options_set_target_env(options, shaderc_target_env_opengl, shaderc_env_version_opengl_4_5);
            shaderc_compile_options_set_auto_map_locations(options, true);
            shaderc_compile_options_set_auto_bind_uniforms(options, true);
            compile(compiler, options, source("vsh"), shaderc_vertex_shader, "custom_sky.vsh");
            // A single fragment program dispatches every preset via its uniform.
            compile(compiler, options, source("fsh"), shaderc_fragment_shader, "custom_sky.fsh");
            compile(compiler, options, resource("/assets/minecraft/shaders/core/screenquad.vsh"),
                    shaderc_vertex_shader, "screenquad.vsh");
            compile(compiler, options, resource("/assets/furrynixclient/shaders/core/motion_blur.fsh"),
                    shaderc_fragment_shader, "motion_blur.fsh");
        } finally {
            shaderc_compile_options_release(options);
            shaderc_compiler_release(compiler);
        }
    }

    private static void compile(long compiler, long options, String source, int type, String name) {
        long result = shaderc_compile_into_spv(compiler, source, type, name, "main", options);
        try {
            assertEquals(shaderc_compilation_status_success, shaderc_result_get_compilation_status(result),
                    shaderc_result_get_error_message(result));
        } finally {
            shaderc_result_release(result);
        }
    }
}
