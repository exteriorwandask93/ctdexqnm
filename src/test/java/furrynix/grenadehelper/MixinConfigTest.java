package furrynix.grenadehelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MixinConfigTest {
    private static JsonObject resource(String path) throws Exception {
        try (InputStream stream = MixinConfigTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyMixinClassIsRegisteredAndNothingElse() throws Exception {
        JsonObject config = resource("/furrynixclient.client.mixins.json");
        assertEquals("furrynix.grenadehelper.mixin", config.get("package").getAsString());
        assertFalse(config.has("mixins"), "the mod is client-only: nothing is applied on a dedicated server");
        Set<String> registered = new TreeSet<>();
        for (JsonElement element : config.getAsJsonArray("client")) {
            assertTrue(registered.add(element.getAsString()), "duplicate " + element);
        }

        Set<String> sources = new TreeSet<>();
        Path directory = Path.of("src/client/java/furrynix/grenadehelper/mixin");
        try (Stream<Path> files = Files.list(directory)) {
            files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".java"))
                    .forEach(name -> sources.add(name.substring(0, name.length() - 5)));
        }
        assertEquals(sources, registered, "mixin sources and the config list must match");

        JsonObject mod = resource("/fabric.mod.json");
        assertEquals("furrynixclient", mod.get("id").getAsString());
        assertEquals("Furrynix Client", mod.get("name").getAsString());
        assertEquals("Furrynix", mod.getAsJsonArray("authors").get(0).getAsString());
        JsonArray mixins = mod.getAsJsonArray("mixins");
        assertEquals(1, mixins.size());
        assertEquals("furrynixclient.client.mixins.json", mixins.get(0).getAsJsonObject().get("config").getAsString());
        assertEquals("client", mixins.get(0).getAsJsonObject().get("environment").getAsString());
    }
}
