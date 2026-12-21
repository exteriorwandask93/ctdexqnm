#version 330

layout(std140) uniform GhGrade {
    vec4 Tone;  // x: contrast power, y: shadow strength, z: shadow knee, w: minimum share of the source luminance
    vec4 Color; // x: saturation (1 = unchanged), y: extra boost for muted colours, z: share carried past the gamut edge
    vec4 Tint;  // rgb: shadow tint with its largest channel at 1, a: tint strength
};

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

// Smoothly approaches `limit` instead of crossing it: 1 stays 1, small boosts pass through unchanged.
float softGain(float wanted, float limit) {
    if (wanted <= 1.0 || limit <= 1.0001) {
        return min(wanted, max(limit, 1.0));
    }
    float room = min(limit, 64.0) - 1.0;
    return 1.0 + room * (1.0 - exp(-(wanted - 1.0) / room));
}

// Mirrors GradeMath. Tone only ever darkens: dark and mid tones sink, highlights stay, nothing ends up brighter
// than the game drew it. Saturation scales the chroma and is limited by the gamut, so highlights do not clip and
// hues do not shift.
void main() {
    vec4 source = texture(InSampler, texCoord);
    vec3 color = clamp(source.rgb, 0.0, 1.0);
    float luma = dot(color, LUMA);

    if (luma > 0.0001 && luma < 0.9999) {
        float shaped = pow(luma, 1.0 + Tone.x * (1.0 - luma));
        shaped *= 1.0 - Tone.y * (1.0 - smoothstep(0.0, Tone.z, shaped));
        shaped = max(shaped, luma * Tone.w);
        color *= shaped / luma;
        luma = shaped;
    }

    vec3 chroma = color - luma;
    if (Color.x <= 1.0) {
        color = luma + chroma * Color.x;
    } else {
        float spread = max(chroma.r, max(chroma.g, chroma.b)) - min(chroma.r, min(chroma.g, chroma.b));
        float wanted = 1.0 + (Color.x - 1.0) * (1.0 + Color.y * (1.0 - spread));
        // First around the luminance, as far as every channel stays inside 0..1.
        vec3 up = (1.0 - luma) / max(chroma, vec3(0.00001));
        vec3 down = luma / max(-chroma, vec3(0.00001));
        float gain = softGain(wanted, min(min(min(up.r, up.g), up.b), min(min(down.r, down.g), down.b)));
        color = luma + chroma * gain;
        // Colours already at the gamut edge (a clear sky) deepen around their brightest channel instead.
        float top = max(color.r, max(color.g, color.b));
        float bottom = min(color.r, min(color.g, color.b));
        float rest = softGain(1.0 + Color.z * (wanted / gain - 1.0), top / max(top - bottom, 0.00001));
        color = top - (top - color) * rest;
    }

    color *= mix(vec3(1.0), Tint.rgb, Tint.a * (1.0 - luma));
    fragColor = vec4(clamp(color, 0.0, 1.0), source.a);
}
