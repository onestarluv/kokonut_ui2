#ifndef CORE_LOCATION
#define CORE_LOCATION(n)
#endif

CORE_LOCATION(10) in vec2 coreStretchPos;
CORE_LOCATION(11) flat in int coreStretchIndex;
CORE_LOCATION(12) in vec2 coreStretchSize;
CORE_LOCATION(13) flat in float corePopupOpacity;
CORE_LOCATION(14) flat in ivec2 coreSkinOrigin;

float coreSkinAxis(float position, float size) {
    float border = min(2.0, size * 0.5);
    if (position < border) return position * 2.0 / border;
    if (position >= size - border) return 16.0 - (size - position) * 2.0 / border;
    return 2.0 + (position - border) * 12.0 / (size - border * 2.0);
}

/*
 * The blacksmith's hammer blow: see coreSmithy in stretch_quads.glsl for the parts and the clock. Everything snaps to
 * GUI pixels, so it keeps the grain of the art around it.
 */
const float CORE_SMITHY_HIT = 4.0;
const float CORE_SMITHY_RESULT = 6.0;
/** Where the hammer lands, in ring pixels. */
const vec2 CORE_SMITHY_ANVIL = vec2(100.0, 58.0);
const int CORE_FAILURE = 1;
const int CORE_DESTROYED = 2;
const int CORE_BREAK = 3;
const int CORE_CORE = 4;

float coreHash(float n) {
    n = fract(n * 0.1031);
    n *= n + 33.33;
    n *= n + n;
    return fract(n);
}

/** Four numbers 0-1 for particle n, evenly spread (a Kronecker sequence): cheap, as every pixel asks for every particle. */
vec4 coreDice(float n) {
    return fract(n * vec4(0.8566749, 0.7338919, 0.6287067, 0.5385973) + 0.37);
}

/** Six tones from x = 0 (deep) to 1 (white hot). cold: the violet of a magic core instead of glowing steel. */
vec3 coreHeat(float x, bool cold) {
    float v = clamp(x, 0.0, 1.0) * 5.0;
    vec3 a = cold ? vec3(44.0, 26.0, 110.0) : vec3(120.0, 30.0, 14.0);
    vec3 b = cold ? vec3(98.0, 62.0, 200.0) : vec3(214.0, 74.0, 22.0);
    vec3 c = cold ? vec3(160.0, 124.0, 255.0) : vec3(255.0, 150.0, 44.0);
    vec3 d = cold ? vec3(170.0, 206.0, 255.0) : vec3(255.0, 214.0, 110.0);
    vec3 e = cold ? vec3(226.0, 246.0, 255.0) : vec3(255.0, 246.0, 200.0);
    vec3 tone = mix(a, b, clamp(v, 0.0, 1.0));
    tone = mix(tone, c, clamp(v - 1.0, 0.0, 1.0));
    tone = mix(tone, d, clamp(v - 2.0, 0.0, 1.0));
    tone = mix(tone, e, clamp(v - 3.0, 0.0, 1.0));
    return mix(tone, vec3(255.0), clamp(v - 4.0, 0.0, 1.0)) / 255.0;
}

/** The colours of the gear's tier (extra 0-3) and what flies up with them. */
vec3 coreTier(int tier, float pick) {
    vec3 mid = tier == 0 ? vec3(74.0, 226.0, 218.0) : tier == 1 ? vec3(244.0, 164.0, 98.0)
            : tier == 2 ? vec3(158.0, 234.0, 212.0) : vec3(255.0, 184.0, 46.0);
    return mix(mid, vec3(255.0), pick < 0.35 ? 0.0 : pick < 0.7 ? 0.45 : 0.9) / 255.0;
}

/** Light below 10 % is dithered between nothing and that step, like the drawn glows (tools/smithy_art.py visible). */
float coreDither(float alpha, vec2 pixel) {
    if (alpha >= 0.106) return min(alpha, 1.0);
    ivec2 p = ivec2(pixel) & 3;
    int even = ((p.x ^ p.y) & 1) * 2 + (p.y & 1);
    int coarse = (((p.x ^ p.y) >> 1) & 1) * 2 + ((p.y >> 1) & 1);
    return alpha / 0.106 > (float(even * 4 + coarse) + 0.5) / 16.0 ? 0.106 : 0.0;
}

vec4 coreOver(vec4 below, vec3 color, float alpha) {
    float total = alpha + below.a * (1.0 - alpha);
    return total <= 0.0 ? vec4(0.0) : vec4((color * alpha + below.rgb * below.a * (1.0 - alpha)) / total, total);
}

/** The gear: glowing from where the hammer hit, cooling from its far end. */
vec4 coreSmithyGear(bool pieces, int outcome, float time) {
    vec2 pixel = floor(coreStretchPos);
    vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(pixel), 0);
    bool gone = outcome == CORE_DESTROYED && time >= CORE_SMITHY_RESULT;
    if (paint.a < 0.1 || pieces != gone) discard;
    float far = distance(pixel, pieces ? vec2(80.0, 38.0) : vec2(60.0, 18.0));
    float after = time - CORE_SMITHY_HIT;
    bool weak = outcome == CORE_FAILURE;
    float rise = clamp(after * 1.5 - far / 45.0, 0.0, 1.0);
    float fall = 1.0 - smoothstep(0.0, 1.0, (after - 2.0 + far * 0.045) / (weak ? 11.0 : 18.0));
    float heat = rise * fall * (weak ? 0.75 : outcome == CORE_CORE ? 0.8 : 1.0);
    if (heat <= 0.0) return paint;
    float light = dot(paint.rgb, vec3(0.3, 0.59, 0.11));
    vec3 glow = coreHeat(light * 0.77 + heat * 0.66, outcome == CORE_CORE);
    return vec4(mix(paint.rgb, glow, min(1.0, heat * 1.3)), paint.a);
}

vec4 coreSmithyGlow(int outcome, float time) {
    float after = time - CORE_SMITHY_HIT;
    if (after <= 0.0) discard;
    vec2 pixel = floor(coreStretchPos);
    float d = length(pixel - vec2(82.0)) / 78.0;
    if (d >= 1.0) discard;
    vec3 color = outcome == CORE_BREAK ? vec3(110.0, 180.0, 250.0) : outcome == CORE_CORE ? vec3(176.0, 124.0, 255.0)
            : outcome == CORE_DESTROYED && time >= CORE_SMITHY_RESULT ? vec3(230.0, 60.0, 36.0) : vec3(255.0, 140.0, 50.0);
    float power = (outcome == CORE_FAILURE ? 0.28 : 0.55) * min(1.0, after * 2.0) * exp(-max(0.0, after - 1.0) * 0.16);
    return vec4(color / 255.0, coreDither(power * pow(1.0 - d, 1.5), pixel));
}

/** Sparks as short streaks that slow down and fall, embers in the tier's colours, smoke, and the flash of the blow. */
vec4 coreSmithyAir(int outcome, int tier, float time) {
    float after = time - CORE_SMITHY_HIT;
    if (after <= 0.0) discard;
    vec2 pixel = floor(coreStretchPos);
    vec4 paint = vec4(0.0);
    bool cold = outcome == CORE_CORE;
    bool good = outcome != CORE_FAILURE && outcome != CORE_DESTROYED;
    float flash = 1.0 - after / 2.4;
    float near = distance(pixel, CORE_SMITHY_ANVIL);
    if (flash > 0.0 && near < 34.0)
        paint = vec4(vec3(1.0, 0.98, 0.86), coreDither(flash * pow(1.0 - near / 34.0, 1.1), pixel));

    int sparks = outcome == CORE_FAILURE ? 16 : 52;
    for (int i = 0; i < sparks && after < 17.5; i++) {
        vec4 dice = coreDice(float(i));
        float life = mix(6.0, 17.0, dice.x);
        float t = after - dice.y * 0.5;
        if (t <= 0.0 || t >= life) continue;
        float age = t / life;
        float reach = mix(12.0, 86.0, dice.w * dice.y + 0.25 * dice.x);
        float before = max(0.0, t - mix(1.5, 0.4, age));
        float gone = reach * (1.0 - exp(-0.24 * t)), was = reach * (1.0 - exp(-0.24 * before)), fallen = 0.13 * t * t;
        if (near > gone + fallen + 2.0 || near < was - fallen - 2.0) continue;  // cannot touch this pixel
        if (age > 0.6 && coreHash(float(i) * 7.0 + floor(time * 1.5)) > 0.62) continue;  // they flicker out
        float angle = radians(mix(-35.0, 215.0, dice.z));
        vec2 way = vec2(cos(angle), -sin(angle));
        vec2 head = CORE_SMITHY_ANVIL + way * gone + vec2(0.0, fallen);
        vec2 off = pixel - floor(head);
        vec2 tail = CORE_SMITHY_ANVIL + way * was + vec2(0.0, 0.13 * before * before) - head;
        float along = clamp(dot(off, tail) / max(0.01, dot(tail, tail)), 0.0, 1.0);
        if (distance(off, tail * along) >= (age < 0.3 && along < 0.4 ? 0.95 : 0.6)) continue;
        vec3 color = coreHeat(1.0 - age * 0.85 - along * 0.35, cold);
        if (outcome == CORE_BREAK && dice.w > 0.5) color = mix(vec3(0.42, 0.72, 1.0), vec3(1.0), 1.0 - age);
        paint = coreOver(paint, color, 1.0);
    }

    if (good) {
        for (int i = 0; i < 24; i++) {
            vec4 dice = coreDice(float(i) + 60.0);
            float life = mix(12.0, 24.0, dice.x);
            float t = after - 1.0 - dice.y * 6.0;
            if (t <= 0.0 || t >= life) continue;
            float reach = mix(16.0, 62.0, fract(dice.w * 7.3)) * (1.0 - exp(-0.22 * (t + 1.5)));
            vec2 middle = vec2(82.0, 90.0 - t * 1.1);
            float away = distance(pixel, middle);
            if (away > reach + 3.0 || away < reach * 0.8 - 3.0) continue;
            float angle = 6.2832 * dice.z + t * mix(-0.06, 0.06, dice.w);
            vec2 at = floor(middle + vec2(cos(angle), sin(angle) * 0.8) * reach);
            vec2 off = abs(pixel - at);
            float age = t / life;
            if (off.x + off.y > (age > 0.15 && age < 0.55 ? 1.0 : 0.0)) continue;
            vec3 color = cold ? coreHeat(mix(0.45, 1.0, fract(dice.x * 9.1)), true) : coreTier(tier, fract(dice.x * 9.1));
            paint = coreOver(paint, color, 1.0);
        }
    } else {
        int puffs = outcome == CORE_FAILURE ? 10 : 7;
        float shade = outcome == CORE_FAILURE ? 0.62 : 0.42;
        for (int i = 0; i < puffs; i++) {
            vec4 dice = coreDice(float(i) + 90.0);
            float t = after - 1.5 - dice.x * 7.0;
            float stage = t / 1.3;
            if (t <= 0.0 || stage >= 12.0) continue;
            float scale = i % 3 == 0 ? 2.0 : 1.0;
            float side = (float(i * 7 % puffs) + dice.z) / float(puffs);  // one in each strip, so that they do not clump
            vec2 at = floor(vec2(mix(40.0, 124.0, side) + t * mix(-0.8, 0.8, dice.w), mix(64.0, 112.0, dice.y) - t * 2.2));
            vec2 cell = floor((pixel - at) / scale) + 8.0;
            if (cell.x < 0.0 || cell.y < 0.0 || cell.x > 15.0 || cell.y > 15.0) continue;
            vec4 puff = texelFetch(Sampler0, coreSkinOrigin + ivec2(1 + int(stage) * 16, 1) + ivec2(cell), 0);
            if (puff.a > 0.1) paint = coreOver(paint, puff.rgb * shade, 0.8 - stage * 0.04);
        }
    }
    if (after < 1.6) {
        vec2 cell = floor((pixel - CORE_SMITHY_ANVIL) / 3.0) + 8.0;
        if (cell.x >= 0.0 && cell.y >= 0.0 && cell.x <= 15.0 && cell.y <= 15.0) {
            vec4 star = texelFetch(Sampler0, coreSkinOrigin + ivec2(1 + 12 * 16, 1) + ivec2(cell), 0);
            if (star.a > 0.1) paint = coreOver(paint, star.rgb, 1.0);
        }
    }
    return paint;
}

/** A soft light and a star on the pip, one after another when a breakthrough opens several. */
vec4 coreSmithyPip(int order, float time) {
    float t = time - CORE_SMITHY_RESULT - float(order) * 1.8;
    if (t <= 0.0 || t >= 13.0) discard;
    vec2 pixel = floor(coreStretchPos);
    vec2 off = abs(pixel - vec2(19.0));
    float fade = 1.0 - t / 13.0;
    vec4 paint = vec4(1.0, 0.85, 0.6, coreDither(fade * pow(max(0.0, 1.0 - length(off) / 19.0), 0.9), pixel));
    float arm = 13.0 * pow(1.0 - min(1.0, t / 8.0), 1.4);
    float width = t < 2.5 ? 1.0 : 0.0;
    bool cross = min(off.x, off.y) <= width * (1.0 - max(off.x, off.y) / max(arm, 0.1)) && max(off.x, off.y) <= arm;
    return cross && t < 8.0 ? vec4(1.0, 0.98, 0.9, 1.0) : paint;
}

vec4 coreSmithyPaint() {
    int bits = coreStretchIndex - 1000;
    int part = bits & 7;
    int outcome = (bits >> 3) & 7;
    int extra = (bits >> 6) & 7;
    float time = corePopupOpacity;
    if (part <= 1) return coreSmithyGear(part == 1, outcome, time);
    if (part == 2) return coreSmithyAir(outcome, extra, time);
    if (part == 3) return coreSmithyGlow(outcome, time);
    if (part == 5) return coreSmithyPip(extra, time);
    vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(floor(coreStretchPos)), 0);
    if (paint.a < 0.1) discard;
    paint.a *= min(1.0, time * 1.4) * (1.0 - smoothstep(6.5, 10.0, time));
    return paint;
}

void coreEmit(vec4 paint) {
    if (paint.a <= 0.0) discard;
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, paint.a * ColorModulator.a);
#else
    fragColor = paint * ColorModulator;
#endif
}

void coreDrawQuad() {
    if (coreStretchIndex >= 1000) {
        coreEmit(coreSmithyPaint());
        return;
    }
    if (corePopupOpacity <= 0.0) discard;
    vec4 paint;
    if (coreStretchIndex == 66) {
        paint = corePositionPaint(texture(Sampler0, texCoord0)) * vec4(vertexColor.rgb, 1.0);
        if (paint.a < 0.1) discard;
    } else if (coreStretchIndex == 67) {
        // Screen-size warning banner: the texture as drawn (the vertex colour only carries data).
        paint = texture(Sampler0, texCoord0);
        if (paint.a < 0.1) discard;
    } else if (coreStretchIndex == 65) {
        paint = texture(Sampler0, texCoord0);
        ivec4 marker = ivec4(round(paint * 255.0));
        if (marker.r == 167 && marker.g == 239 && marker.b == 0 && marker.a == 1) discard;
    } else {
        vec2 source = coreStretchIndex == 64 ? coreStretchPos
                : vec2(coreSkinAxis(coreStretchPos.x, coreStretchSize.x), coreSkinAxis(coreStretchPos.y, coreStretchSize.y));
        ivec2 maximum = coreStretchIndex == 64 ? ivec2(coreStretchSize) - ivec2(1) : ivec2(15);
        ivec2 pixel = clamp(ivec2(floor(source)), ivec2(0), maximum);
        paint = texelFetch(Sampler0, coreSkinOrigin + pixel, 0);
    }
    paint.a *= corePopupOpacity;
    coreEmit(paint);
}

