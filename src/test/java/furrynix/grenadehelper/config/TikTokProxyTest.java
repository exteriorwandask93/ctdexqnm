package furrynix.grenadehelper.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class TikTokProxyTest {
    @Test
    void unsetAndBlankSelectDirectConnection() {
        assertEquals("", TikTokProxy.normalize(null).orElseThrow());
        assertEquals("", TikTokProxy.normalize("").orElseThrow());
        assertEquals("", TikTokProxy.normalize("   ").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({
            "socks5://127.0.0.1:1080, socks5://127.0.0.1:1080",
            "SOCKS4://Localhost:00080, socks4://localhost:80",
            "http://127.0.0.1:8080, http://127.0.0.1:8080",
            "HTTPS://My-Proxy.example:65535, https://my-proxy.example:65535",
            "localhost:1, localhost:1",
            "10.20.30.40:8080, 10.20.30.40:8080",
            "[::1]:1080, [::1]:1080",
            "socks5://[2001:DB8::A]:1080, socks5://[2001:db8::a]:1080"
    })
    void normalizesOnlySupportedEndpoints(String input, String expected) {
        assertEquals(expected, TikTokProxy.normalize(input).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "host", ":80", "host:", "host:0", "host:65536", "host:-1", "host:+80", "host:1e2", "host:123456789123",
            "ftp://host:80", "socks://host:80", "http://user:pass@host:80", "host:80/path", "host:80?x", "host:80#x",
            "host:80 ", " host:80", "ho st:80", "ho\tst:80", "host:80\n", "host:80\r\n--extra", "ho\000st:80",
            "host:80;other:1", "ho\"st:80", "ho'st:80", "--proxy-server=host:80", "-host:80", "http://-host:80",
            "host:80 --extra", "host:80\" --extra", "host:80|other", "host:80,other:80", "host:80&other",
            "host..name:80", "host-:80", "999.1.2.3:80", "[127.0.0.1]:80", "::1:80", "[:::]:80", "[::1:80"
    })
    void rejectsMalformedOrUnsafeInput(String value) {
        assertTrue(TikTokProxy.normalize(value).isEmpty());
    }
}
