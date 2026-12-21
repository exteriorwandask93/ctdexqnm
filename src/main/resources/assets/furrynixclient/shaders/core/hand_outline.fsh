#version 330

layout(std140) uniform GhOutline {
    vec4 Base;   // rgb, opacity
    vec4 End;    // rgb, gradient cycles per game day
    vec4 Shape;  // radius in framebuffer pixels, glow, fill, unused
};

uniform sampler2D HandSampler;
in vec2 texCoord;
out vec4 fragColor;

#ifdef GH_HORIZONTAL
uniform sampler2D BeforeDepth;
uniform sampler2D AfterDepth;

// Coverage is independent of the premultiplied colour used for composition.
vec4 sampleMask(vec2 uv) {
    vec4 c = texture(HandSampler, uv);
    float coverage = min(1.0, c.a * 4.0);
    if (coverage < 1.0 && (texture(AfterDepth, uv).r < texture(BeforeDepth, uv).r
            || (c.a == 0.0 && any(greaterThan(c.rgb, vec3(0.0)))))) {
        coverage = 1.0;
    }
    return vec4(0.0, 0.0, 0.0, coverage);
}
#else
#moj_import <minecraft:globals.glsl>
uniform sampler2D MaskSampler;
vec4 sampleMask(vec2 uv) {
    return texture(MaskSampler, uv);
}
#endif

// A separable tent filter. Linear sampling combines adjacent taps in the tail.
float tail(vec2 delta, float offset) {
    return sampleMask(texCoord + delta * offset).a + sampleMask(texCoord - delta * offset).a;
}

void main() {
    vec2 pixel = 1.0 / vec2(textureSize(HandSampler, 0));
    int radius = int(Shape.x);
#ifdef GH_HORIZONTAL
    vec2 stepUV = vec2(pixel.x, 0.0);
    float center = sampleMask(texCoord).a;
    vec3 widths = vec3(center);
#else
    vec2 stepUV = vec2(0.0, pixel.y);
    vec4 hand = texture(HandSampler, texCoord);
    vec4 middle = texture(MaskSampler, texCoord);
    float center = middle.a;
    float edge = middle.r;
#endif
    float blur = 11.0 * center;
    for (int i = 1; i <= 4; ++i) {
        if (i > radius && Shape.y == 0.0) break;
        vec2 offset = float(i) * stepUV;
        vec4 a = sampleMask(texCoord + offset);
        vec4 b = sampleMask(texCoord - offset);
        blur += (11.0 - float(i)) * (a.a + b.a);
        // Reserve blue for undilated coverage so the glow never fills a translucent model.
#ifdef GH_HORIZONTAL
        float peak = max(a.a, b.a);
        if (i <= radius) widths.r = max(widths.r, peak);
        if (i < radius) widths.g = max(widths.g, peak);
#else
        if (i <= radius) {
            vec3 peak = max(a.rgb, b.rgb);
            edge = max(edge, i == radius ? peak.b : (i == 1 ? peak.r : peak.g));
        }
#endif
    }
    if (Shape.y > 0.0) {
        blur += 11.0 * tail(stepUV, 5.5) + 7.0 * tail(stepUV, 7.5) + 3.0 * tail(stepUV, 9.5);
    }
    blur /= 121.0;

#ifdef GH_HORIZONTAL
    fragColor = vec4(widths, blur);
#else
    float halo = Shape.y * blur / (0.35 + blur);
    float outside = Base.a * clamp(max(edge, halo), 0.0, 1.0) * (1.0 - middle.b);
    vec3 tint = Base.rgb;
    if (any(notEqual(Base.rgb, End.rgb))) {
        float phase = dot(texCoord, vec2(1.2, 0.7)) - GameTime * End.a;
        tint = mix(Base.rgb, End.rgb, 0.5 + 0.5 * cos(6.2831853 * phase));
    }
    // Vanilla's translucent layers already accumulated premultiplied RGB over transparent black.
    vec3 model = mix(hand.rgb, tint * hand.a, Shape.z * Base.a);
    fragColor = vec4(model + tint * outside, hand.a + outside);
#endif
}
