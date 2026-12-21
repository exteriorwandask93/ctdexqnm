#version 330

#moj_import <minecraft:fog.glsl>

layout(std140) uniform GhSky {
    vec4 Params;  // x: animation time in seconds, y: sky id (see SkyStyle)
    vec4 Horizon; // rgb: horizon colour, the same value distance fog is tinted to
};

uniform sampler2D SkyImage;

in vec3 viewDir;

out vec4 fragColor;

const float PI = 3.14159265;

// ---- hashing and noise ---------------------------------------------------------------------------------------

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float valueNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x), u.y);
}

float valueNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float x00 = mix(hash31(i), hash31(i + vec3(1.0, 0.0, 0.0)), u.x);
    float x10 = mix(hash31(i + vec3(0.0, 1.0, 0.0)), hash31(i + vec3(1.0, 1.0, 0.0)), u.x);
    float x01 = mix(hash31(i + vec3(0.0, 0.0, 1.0)), hash31(i + vec3(1.0, 0.0, 1.0)), u.x);
    float x11 = mix(hash31(i + vec3(0.0, 1.0, 1.0)), hash31(i + vec3(1.0, 1.0, 1.0)), u.x);
    return mix(mix(x00, x10, u.y), mix(x01, x11, u.y), u.z);
}

float fbm2(vec2 p) {
    float amplitude = 0.5;
    float sum = 0.0;
    for (int i = 0; i < 5; i++) {
        sum += amplitude * valueNoise2(p);
        p = p * 2.03 + vec2(17.1, 9.2);
        amplitude *= 0.5;
    }
    return sum;
}

float fbm3(vec3 p) {
    float amplitude = 0.5;
    float sum = 0.0;
    for (int i = 0; i < 4; i++) {
        sum += amplitude * valueNoise3(p);
        p = p * 2.02 + vec3(11.3, 5.7, 8.9);
        amplitude *= 0.5;
    }
    return sum;
}

// ---- shared pieces -------------------------------------------------------------------------------------------

// Stars live in a 3D grid cut by the view sphere, so they are evenly spread with no pinching at the zenith.
// radius is angular (radians); stars never shrink below about one pixel, which keeps them from flickering.
float starLayer(vec3 dir, float scale, float density, float radius, float twinkle, float time, float pixel) {
    vec3 p = dir * scale;
    vec3 cell = floor(p);
    vec3 rnd = hash33(cell);
    if (rnd.x > density) {
        return 0.0;
    }
    float aa = pixel * scale;
    float r = clamp(max(radius * scale * (0.55 + 0.45 * rnd.y), aa * 0.8), 0.0, 0.3);
    vec3 centre = (hash33(cell + 7.31) - 0.5) * (1.0 - 2.0 * r);
    float d = length(fract(p) - 0.5 - centre);
    float core = 1.0 - smoothstep(r - aa, r + aa, d);
    float flicker = 1.0 - twinkle * (0.5 + 0.5 * sin(time * (0.9 + 2.6 * rnd.z) + rnd.y * 41.0));
    return core * flicker * (0.3 + 0.7 * rnd.z * rnd.z);
}

// Three depths: a few bright near stars, a mid field and fine dust.
vec3 starField(vec3 dir, float time, float twinkle, float pixel) {
    float near = starLayer(dir, 38.0, 0.036, 0.0019, twinkle, time, pixel);
    float mid = starLayer(dir, 82.0, 0.046, 0.0013, twinkle * 0.8, time * 1.3 + 5.0, pixel);
    float dust = starLayer(dir, 160.0, 0.050, 0.0009, twinkle * 0.6, time * 1.7 + 9.0, pixel);
    vec3 tint = mix(vec3(0.72, 0.82, 1.0), vec3(1.0, 0.9, 0.78), hash31(floor(dir * 38.0) + 3.7));
    return near * tint * 1.15 + mid * vec3(0.86, 0.9, 1.0) * 0.8 + dust * vec3(0.8, 0.86, 1.0) * 0.40;
}

// Sky-plane coordinates: where the view ray meets a flat layer above the player; softened near the horizon.
vec2 skyPlane(vec3 dir, float soften) {
    return dir.xz / (max(dir.y, 0.0) + soften);
}

vec3 gradient3(vec3 low, vec3 mid, vec3 high, float midPoint, float t) {
    return t < midPoint ? mix(low, mid, smoothstep(0.0, midPoint, t)) : mix(mid, high, smoothstep(midPoint, 1.0, t));
}

// ---- skies ---------------------------------------------------------------------------------------------------

vec3 auroraNight(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = gradient3(Horizon.rgb, vec3(0.022, 0.060, 0.120), vec3(0.008, 0.016, 0.050), 0.32, pow(h, 0.75));
    col += starField(dir, time, 0.55, pixel) * smoothstep(0.02, 0.22, dir.y);

    // Each ribbon is a curtain hanging over a wandering ground track. Sampling the same track on a stack of planes
    // at rising heights gives the sheet its vertical extent, a bright lower edge and rays that lean with perspective.
    float mask = smoothstep(0.035, 0.20, dir.y);
    float inverseHeight = 1.0 / max(dir.y, 0.07);
    vec3 glow = vec3(0.0);
    for (int ribbon = 0; ribbon < 3; ribbon++) {
        float fr = float(ribbon);
        float phase = fr * 2.1;
        float surge = 0.60 + 0.40 * sin(time * (0.050 + 0.013 * fr) + phase * 1.9);
        for (int layer = 0; layer < 7; layer++) {
            float fl = float(layer);
            vec2 p = dir.xz * ((1.0 + 0.16 * fl) * inverseHeight);
            float along = p.x * 0.5 + fr * 3.7;
            float track = (fr - 1.0) * 2.3 + 1.1
                    + 0.70 * sin(along * 0.55 + time * 0.030 + phase)
                    + 0.35 * sin(along * 1.31 - time * 0.021 + phase * 1.7)
                    + 0.18 * sin(along * 2.90 + time * 0.050);
            float d = p.y - track;
            float sheet = exp(-d * d * 14.0);
            float rays = 0.30 + 0.70 * valueNoise2(vec2(p.x * 4.6 + fr * 17.0, time * 0.22 + fr * 3.0));
            // Green at the lower edge, violet toward the top of the curtain.
            vec3 hue = mix(vec3(0.14, 1.00, 0.48), vec3(0.56, 0.26, 1.00), fl / 6.0);
            hue = mix(hue, vec3(0.18, 0.86, 0.96), 0.22 * fr);
            glow += hue * sheet * rays * exp(-fl * 0.42) * surge;
        }
    }
    col += glow * 0.50 * mask;
    return col;
}

vec3 cosmicNebula(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = mix(Horizon.rgb, vec3(0.012, 0.008, 0.032), smoothstep(0.0, 0.55, h));

    vec3 flow = vec3(time * 0.0060, time * 0.0025, -time * 0.0045);
    float cloud = fbm3(dir * 2.1 + flow);
    float wisps = fbm3(dir * 4.3 + cloud * 1.6 - flow * 1.7 + 9.0);
    float deep = fbm3(dir * 1.3 - flow * 0.6 + 21.0);
    float dust = fbm3(dir * 6.2 + wisps * 1.2 + flow * 2.3 + 40.0);

    float magenta = pow(smoothstep(0.36, 0.82, cloud), 1.8);
    float azure = pow(smoothstep(0.40, 0.86, wisps), 1.8);
    float violet = pow(smoothstep(0.30, 0.80, deep), 2.2);
    vec3 nebula = vec3(0.78, 0.20, 0.62) * magenta * 0.62
                + vec3(0.14, 0.46, 0.95) * azure * 0.50
                + vec3(0.42, 0.24, 0.92) * violet * 0.34
                + vec3(1.00, 0.62, 0.42) * magenta * azure * 0.90;
    nebula *= 1.0 - 0.55 * smoothstep(0.50, 0.78, dust);

    float lift = smoothstep(-0.02, 0.30, dir.y);
    col += nebula * lift;
    // Stars sit behind the gas: the densest clouds dim them a little, which reads as depth.
    float veil = 1.0 - 0.55 * clamp(magenta + azure, 0.0, 1.0);
    col += starField(dir, time, 0.85, pixel) * veil * smoothstep(0.02, 0.20, dir.y);
    return col;
}

vec3 synthwaveDusk(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = gradient3(Horizon.rgb, vec3(0.80, 0.17, 0.56), vec3(0.085, 0.035, 0.22), 0.30, pow(h, 0.62));
    col = mix(col, vec3(1.0, 0.50, 0.30), 0.55 * smoothstep(0.16, 0.0, h));

    col += starField(dir, time, 0.5, pixel) * smoothstep(0.38, 0.75, dir.y) * 0.8;

    // Thin haze streaks crossing the glow.
    float streak = fbm2(vec2(atan(dir.x, -dir.z) * 3.2 + time * 0.010, dir.y * 34.0));
    col = mix(col, vec3(0.42, 0.10, 0.48), 0.30 * smoothstep(0.52, 0.72, streak) * smoothstep(0.03, 0.14, h)
            * (1.0 - smoothstep(0.34, 0.52, h)));

    vec3 sunDir = normalize(vec3(0.0, 0.20, -1.0));
    float radius = 0.21;
    float angle = acos(clamp(dot(dir, sunDir), -1.0, 1.0));
    float v = (dir.y - sunDir.y) / radius;
    float disc = 1.0 - smoothstep(radius - pixel * 1.5, radius + pixel * 1.5, angle);
    // Classic cut-out bands on the lower half, wider toward the bottom, sliding down very slowly.
    float bandCoord = (0.20 - v) * 5.5 + time * 0.045;
    float bandWidth = clamp(0.18 + 0.50 * (0.20 - v), 0.0, 0.78);
    float cut = v < 0.20 ? step(fract(bandCoord), bandWidth) : 0.0;
    vec3 sun = mix(vec3(1.0, 0.24, 0.52), vec3(1.0, 0.93, 0.42), smoothstep(-0.85, 0.75, v));
    col = mix(col, sun, disc * (1.0 - cut));
    col += vec3(1.0, 0.36, 0.48) * (exp(-angle * 5.0) * 0.42 + exp(-angle * 1.7) * 0.12);

    // Heat shimmer close to the horizon.
    float shimmer = sin(dir.y * 210.0 + time * 1.4 + valueNoise2(vec2(dir.x * 6.0, time * 0.3)) * 4.0);
    col *= 1.0 + 0.030 * shimmer * smoothstep(0.20, 0.02, h);
    return col;
}

vec3 crimsonSunset(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = gradient3(Horizon.rgb, vec3(0.70, 0.27, 0.34), vec3(0.150, 0.125, 0.300), 0.28, pow(h, 0.70));
    col = mix(col, vec3(0.99, 0.58, 0.22), 0.60 * smoothstep(0.14, 0.0, h));

    vec3 sunDir = normalize(vec3(-1.0, 0.045, -0.25));
    float angle = acos(clamp(dot(dir, sunDir), -1.0, 1.0));
    col += vec3(1.0, 0.50, 0.20) * exp(-angle * 2.6) * 0.55;
    col += vec3(1.0, 0.86, 0.62) * exp(-angle * 16.0) * 0.90;
    col += vec3(0.10, 0.10, 0.20) * starField(dir, time, 0.4, pixel) * smoothstep(0.55, 0.9, dir.y);

    // Two decks of high cloud bands drifting at different speeds.
    vec2 p = skyPlane(dir, 0.10);
    float toward = clamp(dot(normalize(dir.xz + 1e-4), normalize(sunDir.xz)) * 0.5 + 0.5, 0.0, 1.0);
    for (int i = 0; i < 2; i++) {
        float fi = float(i);
        vec2 q = vec2(p.x * (0.34 + 0.10 * fi) + time * (0.0090 + 0.0060 * fi) + fi * 7.0,
                      p.y * (1.55 + 0.50 * fi) + fi * 3.0);
        float bands = fbm2(q + 0.35 * fbm2(q * 1.7 + 4.0));
        float cover = smoothstep(0.50 - 0.04 * fi, 0.72, bands);
        float fade = smoothstep(0.035, 0.16, dir.y) * (1.0 - smoothstep(0.55 + 0.2 * fi, 0.98, dir.y));
        vec3 lit = mix(vec3(0.96, 0.42, 0.30), vec3(1.0, 0.70, 0.40), toward);
        vec3 shade = mix(vec3(0.30, 0.17, 0.30), vec3(0.46, 0.20, 0.28), toward);
        vec3 cloud = mix(shade, lit, smoothstep(0.55, 0.85, bands) * (0.45 + 0.55 * toward));
        col = mix(col, cloud, cover * fade * (0.80 - 0.22 * fi));
    }
    return col;
}

vec3 moodyOvercast(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = mix(Horizon.rgb, vec3(0.335, 0.380, 0.435), smoothstep(0.0, 0.70, h));

    // A diffuse bright patch where the sun sits behind the deck.
    vec3 sunDir = normalize(vec3(0.45, 0.62, -0.40));
    float sun = exp(-acos(clamp(dot(dir, sunDir), -1.0, 1.0)) * 2.2);

    vec2 p = skyPlane(dir, 0.16);
    float fade = smoothstep(0.02, 0.20, dir.y);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        vec2 wind = vec2(0.016 + 0.009 * fi, 0.006 - 0.004 * fi) * time;
        vec2 q = p * (0.55 + 0.38 * fi) + wind + fi * 11.0;
        float deck = fbm2(q + 0.5 * fbm2(q * 2.1 - wind * 1.5));
        float cover = smoothstep(0.38, 0.70, deck);
        // Dark bellies, paler tops; the lower decks are darker and closer.
        vec3 belly = mix(vec3(0.240, 0.275, 0.320), vec3(0.330, 0.370, 0.420), fi * 0.5);
        vec3 top = mix(vec3(0.560, 0.610, 0.670), vec3(0.650, 0.700, 0.750), fi * 0.5);
        vec3 cloud = mix(top, belly, smoothstep(0.50, 0.85, deck));
        cloud += vec3(0.20, 0.19, 0.17) * sun * (1.0 - smoothstep(0.50, 0.85, deck));
        col = mix(col, cloud, cover * fade * (0.85 - 0.18 * fi));
    }
    col += vec3(0.16, 0.16, 0.15) * sun * 0.6;
    // Distance haze: decks dissolve into the horizon colour.
    col = mix(col, Horizon.rgb, smoothstep(0.26, 0.02, dir.y) * 0.85);
    return col;
}

vec3 starryMidnight(vec3 dir, float time, float pixel) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 col = gradient3(Horizon.rgb, vec3(0.036, 0.062, 0.200), vec3(0.010, 0.020, 0.090), 0.34, pow(h, 0.80));

    // Faint galactic band along a tilted great circle.
    vec3 axis = normalize(vec3(0.55, 0.35, 0.76));
    float band = exp(-pow(dot(dir, axis) * 3.4, 2.0));
    float grain = fbm3(dir * 5.5 + 3.0);
    col += vec3(0.090, 0.110, 0.200) * band * (0.35 + 0.95 * grain) * smoothstep(0.02, 0.30, dir.y);

    float lift = smoothstep(0.015, 0.18, dir.y);
    col += starField(dir, time, 0.38, pixel) * lift * (1.0 + 0.9 * band);

    vec3 moonDir = normalize(vec3(0.46, 0.60, -0.56));
    float radius = 0.046;
    float angle = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
    float disc = 1.0 - smoothstep(radius - pixel * 1.5, radius + pixel * 1.5, angle);
    // Surface shading from the direction itself, so the face stays fixed to the moon.
    float maria = fbm3((dir - moonDir) * 46.0 + 12.0);
    float limb = sqrt(clamp(1.0 - pow(angle / radius, 2.0), 0.0, 1.0));
    vec3 moon = vec3(0.93, 0.95, 1.0) * (0.72 + 0.28 * limb) * (0.80 + 0.30 * maria);
    float breathe = 0.94 + 0.06 * sin(time * 0.35);
    vec3 halo = vec3(0.50, 0.62, 1.0) * (exp(-angle * 9.0) * 0.38 + exp(-angle * 2.6) * 0.085) * breathe;
    col += halo * (1.0 - disc);
    col = mix(col, moon, disc);
    return col;
}

mat2 spin(float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, s, -s, c);
}

// Local sky frame facing south, about 23 degrees above the horizon. Keep the back hemisphere distinct.
vec3 focalFrame(vec3 dir) {
    const vec2 axis = vec2(5.0, 12.0) / 13.0;
    return vec3(-dir.x, dot(dir.yz, vec2(axis.y, -axis.x)), dot(dir.yz, axis));
}

vec3 blackHole(vec3 dir, float time, float pixel) {
    vec3 ray = focalFrame(dir);
    vec3 col = mix(Horizon.rgb, vec3(0.009, 0.009, 0.024), smoothstep(0.0, 0.55, dir.y));
    col += starField(dir, time, 0.32, pixel) * 0.60;
    if (ray.z < 0.76) {
        return col;
    }

    // Tangent-plane distances in event horizon radii. Foreshorten just the disk, not the shadow.
    const float radius = 0.098;
    vec2 p = ray.xy / (ray.z * radius);
    float r = length(p);
    float aa = pixel / radius;
    vec2 disk = p * vec2(1.0, 5.4);
    float orbit = length(disk);
    vec2 flow = spin(time * 0.38 - orbit * 1.65) * disk;
    float plasma = fbm2(flow * 1.35);
    float lanes = sin(orbit * 13.0 + plasma * 8.0) * (1.0 - smoothstep(0.015, 0.055, aa));
    float brightness = (0.66 + 0.48 * plasma + 0.09 * lanes) * (1.0 + 0.10 * p.x);
    float belt = smoothstep(1.12, 1.84, orbit) * (1.0 - smoothstep(2.1, 5.6, orbit));
    col += vec3(1.0, 0.975, 0.97) * brightness * (belt + 0.16 * exp(-0.08 * orbit * orbit));

    // Lensed far side: a taller upper arc, a tighter lower one, and a bright photon ring.
    vec2 n = p / max(r, 0.001);
    float arc = r - 1.025 - n.y * n.y * (0.135 + n.y * 0.056);
    float filament = valueNoise2(spin(-time * 0.42) * n * 13.0 + arc * 17.0);
    col += vec3(0.96, 0.94, 1.0) * exp(-abs(arc) * 13.0) * (0.38 + 0.40 * filament);
    col += vec3(1.0, 0.96, 0.86) * (1.35 * exp(-abs(r - 1.015) * 32.0) + 0.34 * exp(-abs(r - 1.0) * 4.0));
    return col * smoothstep(1.0 - aa, 1.0 + aa, r);
}

vec3 solarVortex(vec3 dir, float time, float pixel) {
    vec3 q = focalFrame(dir);
    float r = length(q - vec3(0.0, 0.0, 1.0));
    q.xy = spin(4.5 * log(0.24 + r) - time * 0.095) * q.xy;
    vec3 wind = vec3(0.031, -0.017, 0.023) * time;
    float curl = fbm3(q * 2.8 + wind) - 0.5;
    q.xy = spin(curl * 0.94) * q.xy;
    float billows = fbm3(q * 5.8 - wind + curl * 1.8);
    float dust = fbm3(q * 12.0 + wind + vec3(billows, curl, billows) * 2.4);
    float veil = smoothstep(0.26, 0.74, billows * 0.73 + dust * 0.27 + curl * 0.35);
    float light = exp(-r * 2.8) * (2.25 - 2.13 * veil) + 1.45 * exp(-r * 8.5);
    vec3 col = mix(Horizon.rgb, vec3(0.025, 0.020, 0.033), smoothstep(0.0, 0.44, dir.y));
    col += vec3(0.23, 0.19, 0.18) * (1.0 - veil) * exp(-r * 1.2);
    col += mix(vec3(1.0, 0.68, 0.39), vec3(1.0, 0.97, 0.90), smoothstep(0.04, 0.86, light)) * light;
    return col;
}

vec3 midnightIndigo(vec3 dir, float time, float pixel) {
    vec2 p = skyPlane(dir, 0.30);
    vec2 wind = vec2(0.024, -0.009) * time;
    float haze = fbm2(p * 1.7 + wind);
    float high = fbm2(p * 4.8 - wind * 0.72 + haze * 1.7);
    float low = fbm2(p * 8.2 + wind * 2.1 + high * 1.3);
    float wisps = smoothstep(0.38, 0.82, mix(high, low, 0.37) + (haze - 0.5) * 0.43);
    float cover = smoothstep(0.44, 0.74, low);
    vec3 col = mix(Horizon.rgb, vec3(0.009, 0.021, 0.078), smoothstep(0.0, 0.72, dir.y));
    col += starField(dir, time, 0.4, pixel) * 0.67 * (1.0 - wisps);
    col += mix(vec3(0.034, 0.060, 0.19), vec3(0.25, 0.32, 0.49), high) * wisps;
    return mix(col, vec3(0.021, 0.038, 0.106), cover * 0.73);
}

vec3 silverStorm(vec3 dir, float time, float pixel) {
    vec2 p = skyPlane(dir, 0.34);
    p = spin(0.9 * length(p) + time * 0.045) * p;
    vec2 wind = vec2(0.042, 0.016) * time;
    vec2 currents = vec2(fbm2(p * 1.35 + wind), fbm2(p * 1.6 - wind + 6.4)) - 0.5;
    vec2 q = p + 0.56 * currents;
    float deck = fbm2(q * 2.4 - wind);
    float scud = fbm2(q * 5.1 + wind * 1.65 + deck * 0.9);
    float thickness = mix(deck, scud, 0.33) + 0.42 * currents.x;
    float breaks = 1.0 - smoothstep(0.16, 0.56, thickness);
    float light = 0.064 + 0.19 * (1.0 - scud) + 0.82 * breaks * breaks;
    vec3 col = vec3(0.96, 0.96, 1.0) * light;
    return mix(Horizon.rgb, col, smoothstep(0.0, 0.25, dir.y));
}

vec3 bloodEclipse(vec3 dir, float time, float pixel) {
    vec3 q = focalFrame(dir);
    float edge = length(q - vec3(0.0, 0.0, 1.0)) - 0.132;
    vec2 n = q.xy / max(length(q.xy), 0.001);
    float flare = fbm2(spin(time * 0.064) * n * 4.5 - edge * 7.0);
    float rays = valueNoise2(n * 47.0 + edge * 4.0 + time * 0.12);
    vec3 col = mix(Horizon.rgb, vec3(0.042, 0.009, 0.043), smoothstep(0.0, 0.58, dir.y));
    col += starField(dir, time, 0.3, pixel) * 0.28;
    col += vec3(0.94, 0.023, 0.045) * exp(-abs(edge) * (17.0 - 14.0 * flare)) * (0.72 + 0.63 * rays);
    col += vec3(1.0, 0.48, 0.20) * exp(-abs(edge) * 115.0) * (1.0 + flare);
    col *= smoothstep(-pixel, pixel, edge);

    vec2 p = skyPlane(dir, 0.42) * vec2(2.0, 4.0);
    float mist = fbm2(p + vec2(time * 0.036, 0.0));
    float clouds = fbm2(p * 2.4 + mist * 1.5 - vec2(time * 0.022, 0.0));
    float cover = smoothstep(0.39, 0.76, mix(mist, clouds, 0.38));
    return mix(col, vec3(0.047, 0.008, 0.036), cover * 0.84);
}

// Each angular lane carries a train of tapered sparks. Keep heads inside cells to hide the azimuth seam.
float riftStreaks(vec2 p, float r, float time, float pixel) {
    if (r < 0.05 || r > 1.28) {
        return 0.0;
    }
    float lane = (atan(p.y, p.x) / (2.0 * PI) + 0.5) * 112.0;
    float seed = hash21(vec2(floor(lane), 1.7));
    float x = abs(fract(lane) - 0.5) * r * (2.0 * PI / 112.0);
    float y = fract(r * 3.8 - time * (0.34 + seed) + seed * 33.0);
    float streak = smoothstep(0.24, 0.81, y) * (1.0 - smoothstep(0.81, 0.86, y));
    float width = 1.0 - smoothstep(0.0, max(pixel, 0.0014), x);
    return streak * width * seed * seed * smoothstep(0.05, 0.21, r) * (1.0 - smoothstep(0.7, 1.28, r));
}

vec3 astralRift(vec3 dir, float time, float pixel) {
    vec3 q = focalFrame(dir);
    float r = length(q - vec3(0.0, 0.0, 1.0));
    q.xy = spin(3.6 * log(0.12 + r) + time * 0.13) * q.xy;
    float gas = fbm3(q * 4.1 + vec3(0.0, 0.0, time * 0.038));
    float dust = fbm3(q * 9.0 + gas * 2.3 - time * 0.026);
    float arm = abs(q.y + 0.28 * (gas - 0.5));
    float glow = exp(-arm * 6.8 - r * 1.8) * (0.35 + 2.7 * dust);
    vec3 col = mix(Horizon.rgb, vec3(0.026, 0.009, 0.084), smoothstep(0.0, 0.53, dir.y));
    col += vec3(0.32, 0.09, 0.58) * smoothstep(0.29, 0.82, gas + 0.27 * dust);
    col += mix(vec3(0.66, 0.24, 1.0), vec3(0.08, 0.86, 1.0), smoothstep(-0.19, 0.19, q.x)) * glow;
    col += starField(dir, time, 0.58, pixel);
    col += vec3(0.65, 0.95, 1.0) * (riftStreaks(q.xy, r, time, pixel) + 1.2 * exp(-r * 20.0));
    return col;
}

vec3 sakuraTwilight(vec3 d, float t, float px) {
    vec3 base = gradient3(Horizon.rgb, vec3(0.74, 0.39, 0.60), vec3(0.19, 0.14, 0.32), 0.24, d.y);
    vec2 p = skyPlane(d, 0.33);
    float wind = valueNoise2(p * 1.7 + vec2(0.04 * t, 0.0));
    float silk = valueNoise2(p * vec2(1.8, 7.0) + vec2(t * 0.06, wind * 3.0));
    float wisp = smoothstep(0.44, 0.84, silk) * (0.18 + wind * 0.20);
    return mix(base, vec3(1.0, 0.76, 0.82), wisp) + starField(d, t, 0.65, px) * d.y * 0.55;
}

vec3 deepVoid(vec3 d, float t, float px) {
    d.xz = spin(t * 0.008) * d.xz;
    float veil = valueNoise3(d * 5.0 + t * 0.012);
    float belt = exp(-abs(d.x + d.y * 0.48 + veil * 0.11) * 7.0);
    vec3 night = mix(Horizon.rgb, vec3(0.007, 0.011, 0.026), smoothstep(0.0, 0.45, d.y));
    float dust = starLayer(d, 117.0, 0.05, 0.0012, 0.45, t, px);
    return night + vec3(0.45, 0.55, 0.84) * (dust * (0.3 + belt) + veil * belt * 0.10);
}

vec3 pearlHalo(vec3 d, float t, float px) {
    float radius = length(d - normalize(vec3(0.4, 0.52, 0.8)));
    vec3 base = mix(Horizon.rgb, vec3(0.27, 0.42, 0.62), sqrt(max(d.y, 0.0)));
    float ice = valueNoise3(d * 7.0 + vec3(0.04 * t, 0.0, 0.02 * t));
    vec3 ring = exp(-abs(vec3(radius) - vec3(0.37, 0.387, 0.401)) * 52.0);
    vec3 light = vec3(1.0, 0.94, 0.78) * (exp(-radius * 6.0) + 1.0 - smoothstep(0.04, 0.04 + px, radius));
    return mix(base, vec3(1.0), ice * ice * 0.45) + light + ring * ice * 0.35;
}

vec3 tidalLight(vec3 d, float t) {
    vec2 p = skyPlane(d, 0.45) * 4.0;
    vec2 wave = sin(p.yx * 1.63 + t * 0.32) + cos(p * 1.87 - t * 0.21);
    vec2 ribs = sin(p + wave) + cos(p.yx * 1.45 + wave.yx + 0.18 * t);
    float caustics = exp(-abs(ribs.x + ribs.y) * 8.0);
    vec3 ocean = mix(Horizon.rgb, vec3(0.02, 0.15, 0.28), smoothstep(0.0, 0.85, d.y));
    return ocean + vec3(0.19, 0.87, 0.95) * (0.05 * wave.x + caustics * 0.32) * smoothstep(0.0, 0.32, d.y);
}

vec3 emberRain(vec3 d, float t) {
    float smoke = valueNoise3(d * 5.0 + vec3(0.028 * t, 0.0, 0.0));
    vec3 ash = mix(Horizon.rgb, vec3(0.09, 0.06, 0.12), smoothstep(0.0, 0.62, d.y + smoke * 0.18));
    vec3 p = d * vec3(58.0, 9.0, 58.0) + vec3(t * 0.5, t * 1.25, 0.0);
    vec3 cell = floor(p);
    vec3 local = fract(p) - 0.5;
    float ember = exp(-length(local * vec3(16.0, 6.0, 16.0))) * step(0.92, hash31(cell));
    return ash * (0.66 + 0.54 * smoke) + vec3(1.0, 0.38, 0.08) * ember * 3.6;
}

vec3 prismArc(vec3 d, float t) {
    float haze = valueNoise3(d * 4.5 - vec3(t * 0.045, 0.0, 0.0));
    float r = length(d - normalize(vec3(-0.5, -0.12, 1.0)));
    vec3 spectrum = 0.5 + 0.5 * cos(vec3(0.0, 2.1, 4.2) + (r - 0.78) * 43.0);
    float bow = 1.0 - smoothstep(0.026, 0.071, abs(r - 0.75));
    vec3 base = mix(Horizon.rgb, vec3(0.28, 0.27, 0.49), smoothstep(0.0, 0.92, d.y));
    return mix(base, vec3(0.97, 0.93, 0.99), 0.36 * haze) + spectrum * bow * (0.38 - 0.21 * haze);
}

vec3 photoSky(vec3 d) {
    d.xz = spin(Params.z) * d.xz;
    vec2 uv;
    if (Horizon.w > 0.5) {
        uv = vec2(0.5 + atan(d.x, d.z) / (2.0 * PI), 0.5 - asin(clamp(d.y, -1.0, 1.0)) / PI);
    } else {
        // Stereographic dome: no longitude seam or singularity at the zenith.
        vec2 size = vec2(textureSize(SkyImage, 0));
        vec2 fit = min(size.x, size.y) / size;
        uv = 0.5 + 0.499 * fit * d.xz / (1.0 + max(d.y, 0.0));
    }
    return texture(SkyImage, uv).rgb * Params.w;
}

void main() {
    vec3 dir = normalize(viewDir);
    float time = Params.x;
    int sky = int(Params.y + 0.5);
    // Angular size of one pixel, used to keep stars and disc edges crisp at any resolution and FOV.
    float pixel = clamp(length(fwidth(dir)), 0.0002, 0.01);

    vec3 col;
    if (sky == 1) {
        col = auroraNight(dir, time, pixel);
    } else if (sky == 2) {
        col = cosmicNebula(dir, time, pixel);
    } else if (sky == 3) {
        col = synthwaveDusk(dir, time, pixel);
    } else if (sky == 4) {
        col = crimsonSunset(dir, time, pixel);
    } else if (sky == 5) {
        col = moodyOvercast(dir, time, pixel);
    } else if (sky == 6) {
        col = starryMidnight(dir, time, pixel);
    } else if (sky == 7) {
        col = blackHole(dir, time, pixel);
    } else if (sky == 8) {
        col = solarVortex(dir, time, pixel);
    } else if (sky == 9) {
        col = midnightIndigo(dir, time, pixel);
    } else if (sky == 10) {
        col = silverStorm(dir, time, pixel);
    } else if (sky == 11) {
        col = bloodEclipse(dir, time, pixel);
    } else if (sky == 12) {
        col = astralRift(dir, time, pixel);
    } else if (sky == 13) {
        col = sakuraTwilight(dir, time, pixel);
    } else if (sky == 14) {
        col = deepVoid(dir, time, pixel);
    } else if (sky == 15) {
        col = pearlHalo(dir, time, pixel);
    } else if (sky == 16) {
        col = tidalLight(dir, time);
    } else if (sky == 17) {
        col = emberRain(dir, time);
    } else if (sky == 18) {
        col = prismArc(dir, time);
    } else if (sky == 19) {
        col = photoSky(dir);
    } else if (sky == 20) {
        fragColor = vec4(Horizon.rgb, 1.0);
        return;
    } else {
        col = Horizon.rgb;
    }

    // Same horizon blend as the vanilla sky disc (a plane 16 blocks up fogged over FogSkyEnd), kept to the band
    // where that fog dominates: the sky meets distant terrain in the frame's fog colour and is fully fogged when
    // the camera is under water.
    float discDistance = 16.0 / max(dir.y, 0.004);
    float fogAmount = clamp(discDistance / max(FogSkyEnd, 1.0), 0.0, 1.0);
    col = mix(col, FogColor.rgb, smoothstep(0.55, 1.0, fogAmount) * FogColor.a);

    // One code value of static dither removes banding in the dark gradients.
    col += (hash21(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
