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
const float CORE_SMITHY_WORD = 56.0;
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

/** The word: its band opens from the middle, the letters come out of the blow white hot (not for a failure) and cool to their colour. */
vec4 coreSmithyWord(int outcome, float time) {
    vec2 pixel = floor(coreStretchPos);
    vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(pixel), 0);
    float t = time - CORE_SMITHY_RESULT;
    float open = 1.0 - pow(1.0 - clamp(t / 3.0, 0.0, 1.0), 3.0);
    if (paint.a < 0.1 || abs(pixel.x + 0.5 - coreStretchSize.x * 0.5) > floor(open * coreStretchSize.x * 0.5) + 0.5) discard;
    float hot = outcome == CORE_FAILURE ? 0.0 : 1.0 - smoothstep(1.0, 7.0, t);
    if (paint.a > 0.95 && max(paint.r, paint.g) > 0.3) paint.rgb = mix(paint.rgb, vec3(1.0, 0.98, 0.92), hot);
    paint.a *= 1.0 - smoothstep(CORE_SMITHY_WORD - 8.0, CORE_SMITHY_WORD, time);
    return paint;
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
    if (part == 6) return coreSmithyWord(outcome, time);
    vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(floor(coreStretchPos)), 0);
    if (paint.a < 0.1) discard;
    paint.a *= min(1.0, time * 1.4) * (1.0 - smoothstep(6.5, 10.0, time));
    return paint;
}

/*
 * The dressing room: see coreDoll in stretch_quads.glsl. Bodies are boxes in skin pixels: x to the viewer's right, y up from
 * the soles, z towards the viewer; a body faces z until it is turned.
 */
const int CORE_DOLL_INDEX = 1 << 25;
const vec2 CORE_DOLL_SIZE = vec2(150.0, 170.0);
const vec2 CORE_TRAIL_SIZE = vec2(140.0, 150.0);
const float CORE_DOLL_GROUND = 14.0;
const float CORE_BLOW_TICKS = 40.0;
const float CORE_BLOW_HIT = 8.0;
const float CORE_TURN = 6.2831853;

mat3 coreTurnX(float a) { float c = cos(a), s = sin(a); return mat3(1.0, 0.0, 0.0, 0.0, c, s, 0.0, -s, c); }
mat3 coreTurnY(float a) { float c = cos(a), s = sin(a); return mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c); }
mat3 coreTurnZ(float a) { float c = cos(a), s = sin(a); return mat3(c, s, 0.0, -s, c, 0.0, 0.0, 0.0, 1.0); }

/** The nearest skin pixel the ray has met. */
struct CoreHit { float far; vec3 color; };

/**
 * One box of a body: centre and size in its own space (from is the ray's start there, along its direction), uv its place on
 * the skin, turn its rotation to the viewer. The outer layer (grow > 0) has holes, so its far side can show through them.
 */
void coreBox(inout CoreHit hit, vec3 from, vec3 along, mat3 turn, vec3 centre, vec3 size, vec2 uv, float grow) {
    vec3 extent = size * 0.5 + grow;
    vec3 a = (centre - extent - from) / along, b = (centre + extent - from) / along;
    vec3 low = min(a, b), high = max(a, b);
    float enter = max(max(low.x, low.y), low.z), leave = min(min(high.x, high.y), high.z);
    if (enter > leave || enter >= hit.far) return;
    for (int side = 0; side < (grow > 0.0 ? 2 : 1); side++) {
        float at = side == 0 ? enter : leave;
        if (at >= hit.far) return;
        vec3 p = (from + along * at - centre) / extent, q = abs(p);
        vec3 s = clamp((p * 0.5 + 0.5) * size, vec3(0.01), size - 0.01);  // never the neighbouring face at an edge
        vec3 normal;
        vec2 cell;
        if (q.z >= q.x && q.z >= q.y) {
            normal = vec3(0.0, 0.0, sign(p.z));
            cell = vec2(p.z > 0.0 ? size.z + s.x : 2.0 * size.z + 2.0 * size.x - s.x, size.z + size.y - s.y);
        } else if (q.x >= q.y) {
            normal = vec3(sign(p.x), 0.0, 0.0);
            cell = vec2(p.x < 0.0 ? s.z : size.z + size.x + size.z - s.z, size.z + size.y - s.y);
        } else {
            normal = vec3(0.0, sign(p.y), 0.0);
            cell = vec2(size.z + s.x + (p.y > 0.0 ? 0.0 : size.x), s.z);
        }
        vec4 skin = texelFetch(Sampler0, coreSkinOrigin + ivec2(uv + floor(cell)), 0);
        if (grow > 0.0 && skin.a < 0.1) continue;
        vec3 facing = turn * normal * (side == 0 ? 1.0 : -1.0);
        float light = 0.56 + 0.5 * max(0.0, dot(facing, vec3(-0.35, 0.62, 0.70)));
        hit.far = at;
        hit.color = skin.rgb * light;
        return;
    }
}

/** A limb with its outer layer, hanging from joint and turned by pose. */
void coreLimb(inout CoreHit hit, vec3 from, vec3 along, mat3 turn, vec3 joint, mat3 pose, vec3 centre, vec3 size, vec2 uv, vec2 outer, float grow) {
    vec3 start = transpose(pose) * (from - joint), way = transpose(pose) * along + vec3(1e-5);
    coreBox(hit, start, way, turn * pose, centre, size, uv, 0.0);
    coreBox(hit, start, way, turn * pose, centre, size, outer, grow);
}

/** arm: how wide the arms are, 3 on a slim (Alex) and 4 on a wide (Steve) model. */
vec4 coreBody(int pose, float arm, float scale, float time) {
    vec2 view = vec2(coreStretchPos.x - CORE_DOLL_SIZE.x * 0.5, CORE_DOLL_SIZE.y - CORE_DOLL_GROUND - coreStretchPos.y) / scale;
    // Angles: how far the body is turned, and each limb raised to the front (arms also spread to the side).
    float yaw, headYaw = 0.0, headPitch = 0.0, rightArm, leftArm, spread = 0.06, leg = 0.0, hurt = 0.0, twist = 0.0;
    if (pose == 0) {  // standing, turning a little to either side
        yaw = -0.30 + 0.62 * sin(time * CORE_TURN / 300.0);
        headYaw = -0.35 * sin(time * CORE_TURN / 300.0);
        rightArm = 0.05 * sin(time * CORE_TURN / 100.0);
        leftArm = -rightArm;
        spread = 0.08 + 0.03 * sin(time * CORE_TURN / 80.0);
    } else if (pose == 1) {  // striking to the right
        float t = mod(time, CORE_BLOW_TICKS);
        float raise = smoothstep(CORE_BLOW_HIT - 6.0, CORE_BLOW_HIT - 2.0, t) * (1.0 - smoothstep(CORE_BLOW_HIT - 2.0, CORE_BLOW_HIT + 0.6, t));
        float after = smoothstep(CORE_BLOW_HIT - 2.0, CORE_BLOW_HIT, t) * (1.0 - smoothstep(CORE_BLOW_HIT + 1.0, CORE_BLOW_HIT + 9.0, t));
        yaw = 1.0;
        twist = 0.35 * after - 0.25 * raise;
        rightArm = 2.5 * raise + 1.0 * after + 0.05 * sin(time * CORE_TURN / 80.0);
        leftArm = -0.5 * after - 0.05 * sin(time * CORE_TURN / 80.0);
        leg = 0.22;
        headYaw = -0.25;
    } else if (pose == 2) {  // a zombie on the right, taking the blow
        float after = mod(time, CORE_BLOW_TICKS) - CORE_BLOW_HIT;
        float jolt = after < 0.0 ? 0.0 : exp(-after * 0.28) * (1.0 - exp(-after * 2.5));
        hurt = after >= 0.0 && after < 10.0 ? 1.0 : 0.0;
        view.x -= 4.2 * jolt;
        view.y -= 1.6 * jolt;
        yaw = -1.0;
        rightArm = 1.52 + 0.06 * sin(time * CORE_TURN / 60.0) - 0.5 * jolt;
        leftArm = 1.52 - 0.06 * sin(time * CORE_TURN / 60.0) - 0.5 * jolt;
        leg = 0.18 + 0.5 * jolt;
        headPitch = -0.5 * jolt;
        headYaw = 0.25;
        spread = 0.0;
    } else {  // walking to the left
        yaw = -0.95;
        leg = 0.75 * cos(time * CORE_TURN / 20.0);
        rightArm = -0.6 * cos(time * CORE_TURN / 20.0);
        leftArm = -rightArm;
        view.y += 0.35 - 0.35 * abs(cos(time * CORE_TURN / 20.0));
        headYaw = 0.3;
    }
    mat3 turn = coreTurnX(0.24) * coreTurnY(yaw);
    vec3 from = transpose(turn) * vec3(view, 60.0), along = transpose(turn) * vec3(0.0, 0.0, -1.0) + vec3(1e-5);
    CoreHit hit = CoreHit(1e6, vec3(0.0));
    mat3 upper = coreTurnY(twist);
    vec3 upperFrom = transpose(upper) * from, upperAlong = transpose(upper) * along + vec3(1e-5);
    mat3 upperTurn = turn * upper;
    coreLimb(hit, from, along, turn, vec3(0.0, 24.0, 0.0), coreTurnY(headYaw) * coreTurnX(headPitch), vec3(0.0, 4.0, 0.0), vec3(8.0), vec2(0.0), vec2(32.0, 0.0), 0.5);
    coreLimb(hit, upperFrom, upperAlong, upperTurn, vec3(0.0, 18.0, 0.0), mat3(1.0), vec3(0.0), vec3(8.0, 12.0, 4.0), vec2(16.0), vec2(16.0, 32.0), 0.25);
    coreLimb(hit, upperFrom, upperAlong, upperTurn, vec3(-5.0, 22.0, 0.0), coreTurnZ(-spread) * coreTurnX(-rightArm), vec3(1.0 - arm * 0.5, -4.0, 0.0),
            vec3(arm, 12.0, 4.0), vec2(40.0, 16.0), vec2(40.0, 32.0), 0.25);
    coreLimb(hit, upperFrom, upperAlong, upperTurn, vec3(5.0, 22.0, 0.0), coreTurnZ(spread) * coreTurnX(-leftArm), vec3(arm * 0.5 - 1.0, -4.0, 0.0),
            vec3(arm, 12.0, 4.0), vec2(32.0, 48.0), vec2(48.0), 0.25);
    coreLimb(hit, from, along, turn, vec3(-2.0, 12.0, 0.0), coreTurnX(-leg), vec3(0.0, -6.0, 0.0), vec3(4.0, 12.0, 4.0), vec2(0.0, 16.0), vec2(0.0, 32.0), 0.25);
    coreLimb(hit, from, along, turn, vec3(2.0, 12.0, 0.0), coreTurnX(leg), vec3(0.0, -6.0, 0.0), vec3(4.0, 12.0, 4.0), vec2(16.0, 48.0), vec2(0.0, 48.0), 0.25);
    if (hit.far > 1e5) discard;
    return vec4(min(mix(hit.color, vec3(1.0, 0.0, 0.0), hurt * 0.35), vec3(1.0)), 1.0);
}

/**
 * What a move effect leaves behind someone walking to the left: a sheet of eight 16 px pictures. kind: 0 stays in the air,
 * 1 rises, 2 falls and spins, 3 footprints. byAge: the pictures are one particle's life, else each particle has its own.
 */
vec4 coreTrail(int kind, bool byAge, float time) {
    float apart = kind == 3 ? 12.0 : 5.0, life = kind == 3 ? 60.0 : 55.0, speed = 2.1;
    int count = int(life / apart);
    vec2 pixel = floor(coreStretchPos) + 0.5;
    float ground = CORE_TRAIL_SIZE.y - CORE_DOLL_GROUND;
    for (int i = 0; i < count; i++) {
        float age = mod(time, apart) + float(i) * apart;
        float order = mod(floor(time / apart) - float(i), 240.0);
        vec4 dice = fract(sin(order * vec4(12.9898, 78.233, 37.719, 94.673) + 1.7) * 43758.5453);
        float left = 1.0 - age / life;
        // The way behind the walker leads off to the right and a little into the picture.
        vec2 at = vec2(8.0 + age * speed, ground - age * 0.22);
        float size = min(1.0, age / 3.0) * smoothstep(0.0, 0.35, left);
        vec2 off;
        if (kind == 3) {
            bool odd = mod(order, 2.0) > 0.5;
            at.y += odd ? 1.0 : -5.0;
            off = pixel - at;
            off = vec2(odd ? off.y / 0.6 : -off.y / 0.6, off.x) / 1.2;  // lies on the ground, toes to the left
            size = min(1.0, left * 7.0);
        } else {
            at.y -= 54.0 + (dice.x - 0.5) * 48.0 + (kind == 1 ? age * 0.45 : kind == 2 ? -age * 0.75 : 0.0);
            at.x += (dice.y - 0.5) * 10.0;
            off = pixel - floor(at);
            if (kind == 2) {
                float angle = (dice.z - 0.5) * age * 0.12 + dice.w * CORE_TURN;
                off = vec2(off.x * cos(angle) + off.y * sin(angle), off.y * cos(angle) - off.x * sin(angle));
            }
        }
        vec2 cell = floor(off / max(size, 0.05) + 8.0);
        if (cell.x < 0.0 || cell.y < 0.0 || cell.x > 15.0 || cell.y > 15.0) continue;
        int picture = byAge ? int(min(7.0, age / life * 8.0)) : int(mod(order, 8.0));
        vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(1 + picture * 16, 1) + ivec2(cell), 0);
        if (paint.a > 0.1) return paint;
    }
    discard;
}

/** A pixel of a pet's sheet as three bytes: see pack/PetGlyphs for what is where. */
ivec3 corePetData(int index) {
    return ivec3(texelFetch(Sampler0, coreSkinOrigin + ivec2(index & 127, index >> 7), 0).rgb * 255.0 + 0.5);
}

/** Three 16 bit numbers. */
vec3 corePetThree(int index) {
    ivec3 a = corePetData(index), b = corePetData(index + 1);
    return vec3(float(a.r * 256 + a.g), float(a.b * 256 + b.r), float(b.g * 256 + b.b));
}

vec4 corePetTurn(int index) {
    ivec3 a = corePetData(index), b = corePetData(index + 1);
    return vec4(float(a.r * 16 + (a.g >> 4)), float((a.g & 15) * 256 + a.b), float(b.r * 16 + (b.g >> 4)), float((b.g & 15) * 256 + b.b)) / 2047.0 - 1.0;
}

/** v turned back by the unit quaternion q. */
vec3 corePetBack(vec4 q, vec3 v) {
    vec3 t = 2.0 * cross(v, q.xyz);
    return v + q.w * t + cross(t, q.xyz);
}

/** A pet's boxes, in model pixels with the feet at 0 and facing z; lit and turned as the bodies are. */
vec4 corePet(bool icon, float time) {
    ivec3 head = corePetData(0), loop = corePetData(1), scale = corePetData(2), x = corePetData(3), y = corePetData(4), edge = corePetData(5) * 2;
    if (!icon && (coreStretchPos.x < float(edge.r) || coreStretchPos.x > float(edge.g) || coreStretchPos.y < float(edge.b))) discard;
    vec2 origin = vec2(float(x.r * 256 + x.g), float(y.r * 256 + y.g)) / 128.0 - 64.0;
    vec2 view = vec2(coreStretchPos.x - origin.x, origin.y - coreStretchPos.y) * 256.0 / float(scale.r * 256 + scale.g);
    float ticks = float(loop.r * 256 + loop.g);
    float frame = icon ? 0.0 : mod(time, ticks) / ticks * float(head.g);
    int now = int(frame) % head.g, next = (now + 1) % head.g;
    float between = fract(frame);
    mat3 turn = coreTurnX(0.24) * coreTurnY(icon ? -0.42 : -0.30 + 0.62 * sin(time * CORE_TURN / 300.0));
    vec3 from = transpose(turn) * vec3(view, 200.0), along = transpose(turn) * vec3(0.0, 0.0, -1.0);
    CoreHit hit = CoreHit(1e6, vec3(0.0));
    int moving = 128 + head.r * 18;
    for (int i = 0; i < head.r; i++) {
        int at = moving + (now * head.r + i) * 8;
        ivec3 a = corePetData(at), b = corePetData(at + 1);
        vec3 to = vec3(float((a.r << 5) | (a.g >> 3)), float(((a.g & 7) << 10) | (a.b << 2) | (b.r >> 6)), float(((b.r & 63) << 7) | (b.g >> 1))) / 64.0 - 64.0 - from;
        float radius = float(((b.g & 1) << 8) | b.b) * 0.25, middle = dot(to, along);
        if (dot(to, to) - middle * middle > radius * radius || middle - radius > hit.far) continue;
        vec3 centre = corePetThree(at + 2), extent = corePetThree(at + 6);
        vec4 q = corePetTurn(at + 4);
        if (next != now) {
            int then = moving + (next * head.r + i) * 8;
            vec4 p = corePetTurn(then + 4);
            centre = mix(centre, corePetThree(then + 2), between);
            extent = mix(extent, corePetThree(then + 6), between);
            q = mix(q, dot(p, q) < 0.0 ? -p : p, between);
        }
        extent /= 512.0;
        if (extent.x + extent.y + extent.z < 0.05) continue;
        q = normalize(q);
        vec3 start = corePetBack(q, from - centre / 512.0 + 64.0), way = corePetBack(q, along) + vec3(1e-5);
        vec3 low = (-sign(way) * extent - start) / way, high = (sign(way) * extent - start) / way;
        float enter = max(max(low.x, low.y), low.z);
        if (enter > min(min(high.x, high.y), high.z) || enter >= hit.far) continue;
        vec3 p = clamp((start + way * enter) / extent * 0.5 + 0.5, vec3(0.001), vec3(0.999)), normal = vec3(0.0);
        vec2 cell;
        int face;
        if (low.z >= low.x && low.z >= low.y) {
            normal.z = -sign(way.z);
            face = normal.z < 0.0 ? 0 : 2;
            cell = vec2(normal.z < 0.0 ? 1.0 - p.x : p.x, 1.0 - p.y);
        } else if (low.x >= low.y) {
            normal.x = -sign(way.x);
            face = normal.x > 0.0 ? 1 : 3;
            cell = vec2(normal.x > 0.0 ? 1.0 - p.z : p.z, 1.0 - p.y);
        } else {
            normal.y = -sign(way.y);
            face = normal.y > 0.0 ? 4 : 5;
            cell = vec2(p.x, normal.y > 0.0 ? p.z : 1.0 - p.z);
        }
        ivec3 c = corePetData(128 + i * 18 + face * 3), d = corePetData(129 + i * 18 + face * 3), e = corePetData(130 + i * 18 + face * 3);
        if ((e.b & 4) == 0) continue;
        int quarter = e.b & 3;
        if (quarter == 1) cell = vec2(cell.y, 1.0 - cell.x);
        else if (quarter == 2) cell = 1.0 - cell;
        else if (quarter == 3) cell = vec2(1.0 - cell.y, cell.x);
        vec2 uv = mix(vec2(float(c.r * 256 + c.g), float(c.b * 256 + d.r)), vec2(float(d.g * 256 + d.b), float(e.r * 256 + e.g)), cell) / 256.0;
        vec4 skin = texelFetch(Sampler0, coreSkinOrigin + ivec2(0, head.b) + ivec2(floor(uv)), 0);
        if (skin.a < 0.1) continue;
        // The box's normal turned forward again: back by the opposite rotation.
        vec3 facing = turn * corePetBack(vec4(-q.xyz, q.w), normal);
        hit.far = enter;
        hit.color = skin.rgb * (0.56 + 0.5 * max(0.0, dot(facing, vec3(-0.35, 0.62, 0.70))));
    }
    if (hit.far > 1e5) discard;
    return vec4(min(hit.color, vec3(1.0)), 1.0);
}

vec4 coreDollPaint() {
    int bits = coreStretchIndex - CORE_DOLL_INDEX;
    int part = bits & 7, kind = (bits >> 3) & 7, variant = (bits >> 6) & 3;
    if (part == 0) return coreBody(kind & 3, (kind & 4) != 0 ? 3.0 : 4.0, variant == 0 ? 4.2 : variant == 1 ? 3.3 : 3.8, corePopupOpacity);
    if (part == 3) return corePet(variant == 1, corePopupOpacity);
    if (part == 1) return coreTrail(kind, variant == 1, corePopupOpacity);
    vec4 paint = texelFetch(Sampler0, coreSkinOrigin + ivec2(floor(coreStretchPos)), 0);
    if (paint.a < 0.1) discard;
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
    if (coreStretchIndex >= CORE_DOLL_INDEX) {
        coreEmit(coreDollPaint());
        return;
    }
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

