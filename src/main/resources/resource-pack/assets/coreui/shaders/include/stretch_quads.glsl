#ifndef CORE_LOCATION
#define CORE_LOCATION(n)
#endif

const int CORE_STRETCH_FIRST = 1;
const int CORE_STRETCH_LAST = 16;
const int CORE_MOVING_FIRST = 17;
const int CORE_MOVING_LAST = 88;
const float CORE_MOVING_TICKS = 4.0;
const float CORE_CLOCK_TICKS = 24000.0;

uniform sampler2D Sampler0;

CORE_LOCATION(10) out vec2 coreStretchPos;
CORE_LOCATION(11) flat out int coreStretchIndex;
CORE_LOCATION(12) out vec2 coreStretchSize;
CORE_LOCATION(13) flat out float corePopupOpacity;
CORE_LOCATION(14) flat out ivec2 coreSkinOrigin;
/** Size (px) of the glyph whose corner coreGlyphCorner found, for markers that carry it (kind 4). */
ivec2 coreMarkerSize = ivec2(0);

float corePopupFade(ivec4 data, int mode) {
    float start = float((data.g >> 1) | (data.b << 7));
    float elapsed = mod(GameTime * CORE_CLOCK_TICKS - start + CORE_CLOCK_TICKS, CORE_CLOCK_TICKS);
    if (elapsed > CORE_CLOCK_TICKS / 2.0) elapsed = 0.0;
    float progress = clamp(elapsed / 4.0, 0.0, 1.0);
    float eased = progress * progress * (3.0 - 2.0 * progress);
    float from = float(mode & 15) / 15.0;
    return mix(from, (mode & 16) == 0 ? 1.0 : 0.0, eased);
}

bool corePopupTextMarker() {
    ivec2 atlasSize = textureSize(Sampler0, 0);
    vec2 pixelPosition = UV0 * vec2(atlasSize);
    for (int x = -1; x <= 1; x += 2) {
        for (int y = -1; y <= 1; y += 2) {
            ivec2 texel = ivec2(floor(pixelPosition + vec2(x, y) * 0.25));
            if (any(lessThan(texel, ivec2(0))) || any(greaterThanEqual(texel, atlasSize))) continue;
            ivec4 marker = ivec4(texelFetch(Sampler0, texel, 0) * 255.0 + 0.5);
            if (marker.g == 239 && ((marker.r == 167 && (marker.a == 0 || marker.a == 1))
                    || (marker.r == 165 && marker.a == 1))) return true;
        }
    }
    return false;
}

bool corePositionedGlyph() {
    ivec2 atlasSize = textureSize(Sampler0, 0);
    vec2 pixelPosition = UV0 * vec2(atlasSize);
    for (int x = -1; x <= 1; x += 2) {
        for (int y = -1; y <= 1; y += 2) {
            ivec2 texel = ivec2(floor(pixelPosition + vec2(x, y) * 0.25));
            if (any(lessThan(texel, ivec2(0))) || any(greaterThanEqual(texel, atlasSize))) continue;
            if (corePositionMarker(ivec4(round(texelFetch(Sampler0, texel, 0) * 255.0)))) return true;
        }
    }
    return false;
}

bool coreGlyphCorner(out vec2 corner, out float layerOffset, out int kind, out ivec2 skinOrigin) {
    ivec2 atlasSize = textureSize(Sampler0, 0);
    vec2 pixelPosition = UV0 * vec2(atlasSize);
    corner = vec2(0.0);
    layerOffset = 0.0;
    kind = -1;
    skinOrigin = ivec2(0);
    for (int candidate = 0; candidate < 4; candidate++) {
        vec2 inward = vec2(candidate < 2 ? 0.25 : -0.25, candidate == 0 || candidate == 3 ? 0.25 : -0.25);
        ivec2 texel = ivec2(floor(pixelPosition + inward));
        if (texel.x < 0 || texel.y < 0 || texel.x >= atlasSize.x || texel.y >= atlasSize.y) {
            continue;
        }
        ivec4 marker = ivec4(texelFetch(Sampler0, texel, 0) * 255.0 + 0.5);
        if (marker.r == 250 && marker.a == 1) {
            // Hover glyph: the corner is the one this candidate looks inward from; g, b = width - 1, height - 1.
            kind = 4;
            corner = vec2(candidate >= 2 ? 1.0 : 0.0, candidate == 1 || candidate == 2 ? 1.0 : 0.0);
            coreMarkerSize = ivec2(marker.g + 1, marker.b + 1);
            return true;
        }
        if (marker.r == 249 && marker.a == 1) {
            // Blacksmith's hammer blow: same corner marks as kind 4.
            kind = 5;
            corner = vec2(candidate >= 2 ? 1.0 : 0.0, candidate == 1 || candidate == 2 ? 1.0 : 0.0);
            coreMarkerSize = ivec2(marker.g + 1, marker.b + 1);
            skinOrigin = texel - ivec2(corner) * (coreMarkerSize - 1);
            return true;
        }
        if (marker.r == 248 && marker.a == 1) {
            // Dressing room pictures (wear/*, damage/pop/*): same corner marks as kind 4.
            kind = 6;
            corner = vec2(candidate >= 2 ? 1.0 : 0.0, candidate == 1 || candidate == 2 ? 1.0 : 0.0);
            coreMarkerSize = ivec2(marker.g + 1, marker.b + 1);
            skinOrigin = texel - ivec2(corner) * (coreMarkerSize - 1);
            return true;
        }
        if (marker.r == 252 && marker.g == 239 && marker.a == 1
                && (marker.b == 1 || marker.b == 2 || marker.b == 4 || marker.b == 8)) {
            kind = 2;
            corner = vec2(
                marker.b == 2 || marker.b == 8 ? 1.0 : 0.0,
                marker.b == 4 || marker.b == 8 ? 1.0 : 0.0
            );
            skinOrigin = texel - ivec2(corner * 21.0) + ivec2(1);
            return true;
        }
        if (marker.r == 251 && marker.g == 239 && marker.a == 1
                && (marker.b == 1 || marker.b == 2 || marker.b == 4 || marker.b == 8)) {
            kind = 3;
            corner = vec2(
                marker.b == 2 || marker.b == 8 ? 1.0 : 0.0,
                marker.b == 4 || marker.b == 8 ? 1.0 : 0.0
            );
            return true;
        }
        if (marker.r == 253 && marker.g >= 195 && marker.g <= 239 && marker.a == 1) {
            kind = 0;
            layerOffset = float(239 - marker.g) * 9.0;
            corner = vec2(
                marker.b == 2 || marker.b == 8 ? 1.0 : 0.0,
                marker.b == 4 || marker.b == 8 ? 1.0 : 0.0
            );
            skinOrigin = texel - ivec2(corner * 17.0) + ivec2(1);
            return true;
        }
        if (marker.r == 254 && marker.a == 1 && marker.b < 8) {
            kind = 1;
            layerOffset = float(marker.g | ((marker.b & 4) << 6));
            corner = vec2(float(marker.b & 1), float((marker.b >> 1) & 1));
            skinOrigin = texel - ivec2(corner * 17.0) + ivec2(1);
            return true;
        }
    }
    return false;
}

/*
 * "Screen too small" banner (font coreui:screen_warning, MenuRenderer.screenWarning). Only the shadow copy draws it;
 * its colour carries the menu's needed GUI size (r = width / 4, g = height / 4) and b = rows from its line up to the
 * top of the menu canvas. Hidden while the GUI-scaled screen fits the menu, else moved to the top-left of the
 * visible canvas (the dialog's scroll area clips anything above it). Size must match tools/screen_warning.py.
 */
const vec2 CORE_SCREEN_WARNING_SIZE = vec2(216.0, 44.0);
const int CORE_SCREEN_WARNING_ALPHA = 250;
const float CORE_DIALOG_HEADER = 33.0;

vec2 coreScreenWarning(ivec4 data, vec2 corner) {
    if (data.a != CORE_SCREEN_WARNING_ALPHA) return vec2(0.0);
    vec2 screen = 2.0 / abs(vec2(ProjMat[0][0], ProjMat[1][1]));
    vec2 needed = vec2(float(data.r), float(data.g)) * 4.0;
    if (screen.x >= needed.x && screen.y >= needed.y) return vec2(0.0);
    // The shadow copy sits one pixel right and down of the glyph.
    vec2 topLeft = Position.xy - vec2(1.0) - corner * CORE_SCREEN_WARNING_SIZE;
    float canvasTop = topLeft.y - float(data.b & 127) * 9.0;
    vec2 target = vec2(max(topLeft.x, 0.0), max(canvasTop, CORE_DIALOG_HEADER)) + vec2(4.0);
    coreStretchIndex = 67;
    return target - topLeft - vec2(1.0);
}

/*
 * Hover highlight (font glyphs emote/hover/*, EmoteMenu): a glyph in a tooltip (an item tooltip whose style has no
 * background, so only the glyph shows) is moved from the mouse to a fixed place on the dialog canvas. Only the shadow
 * copy draws it (alpha 247); its colour carries the canvas x (9 bits: r + b bit 0), y (9 bits: g + b bit 7) and the
 * canvas rows (b bits 1-6). MenuRenderer also frames every click area this way (render/HoverFrame). The canvas origin follows the vanilla dialog layout for MenuRenderer's 480 px canvas (plain message
 * 511 wide, dialog list without buttons): body column = text (rows * 9 + 8) + 10, scroll area 20 px wider than the
 * text, placed at y = min(header 33 + 30, height - footer 5 - its height), centred; the text line starts 15 px into
 * the widget, 4 px down, and glyphs with ascent 8 draw 1 px above their line. A menu higher than the scroll area can be
 * scrolled, which the shader cannot know: then nothing is drawn rather than something in the wrong place.
 */
const int CORE_HOVER_ALPHA = 247;

vec2 coreHoverGlyph(ivec4 data, vec2 corner) {
    if (data.a != CORE_HOVER_ALPHA) return vec2(0.0);
    vec2 screen = floor(2.0 / abs(vec2(ProjMat[0][0], ProjMat[1][1])) + 0.5);
    float rows = float((data.b >> 1) & 63);
    float scrollHeight = rows * 9.0 + 18.0;
    if (scrollHeight > screen.y - 38.0) return vec2(0.0);
    float textTop = min(63.0, screen.y - 5.0 - scrollHeight) + 4.0;
    float left = float(int((screen.x - 531.0) * 0.5)) + 25.0;
    vec2 target = vec2(left + float(data.r | ((data.b & 1) << 8)), textTop - 1.0 + float(data.g | ((data.b & 128) << 1)));
    coreStretchIndex = 67;
    return target + corner * vec2(coreMarkerSize) - Position.xy;
}

/*
 * The blacksmith's hammer blow (font glyphs smithy/fx/*, menu/smithy/SmithyFx): the server sends each part once and the
 * client plays it at its own frame rate. Only the shadow copy draws (alpha 246); its colour is the start tick (15 bits),
 * the part (3), the outcome (3) and an extra number (3). quad_paint.glsl coreSmithyPaint draws the pixels.
 * Ticks since the start: 0-4 the hammer rises and falls, 4 it hits, 6 the result shows, CORE_SMITHY_TICKS all is over but
 * the word across the gear, which goes at CORE_SMITHY_WORD.
 */
const int CORE_SMITHY_ALPHA = 246;
const float CORE_SMITHY_TICKS = 36.0;
const float CORE_SMITHY_WORD = 56.0;
const float CORE_SMITHY_HIT = 4.0;
const float CORE_SMITHY_RESULT = 6.0;
/** Side of the level ring's image, and how far above their text line the sheet and the hammer are drawn: on the last
 *  line of the ring, so that they cover everything in it. */
const float CORE_SMITHY_RING = 165.0;
const float CORE_SMITHY_LIFT = 158.0;

vec2 coreSmithy(ivec4 data, vec2 corner, ivec2 origin) {
    if (data.a != CORE_SMITHY_ALPHA) return vec2(0.0);
    int bits = (data.r << 16) | (data.g << 8) | data.b;
    float elapsed = mod(GameTime * CORE_CLOCK_TICKS - float(bits & 32767) + CORE_CLOCK_TICKS, CORE_CLOCK_TICKS);
    if (elapsed > CORE_CLOCK_TICKS - 40.0) elapsed = 0.0;  // the client's clock may run a little behind the server's
    int part = (bits >> 15) & 7;
    int outcome = (bits >> 18) & 7;
    int extra = (bits >> 21) & 7;
    float last = part == 6 ? CORE_SMITHY_WORD : CORE_SMITHY_TICKS;
    elapsed = min(elapsed, last);
    if (part >= 2 && elapsed >= last) return vec2(0.0);  // light, sparks, hammer and word are gone
    vec2 size = vec2(coreMarkerSize);
    vec2 topLeft = Position.xy - corner * size - vec2(1.0);  // of the glyph itself, without the shadow's offset
    coreStretchIndex = 1000 + (bits >> 15);
    coreSkinOrigin = origin;
    corePopupOpacity = elapsed;
    float after = elapsed - CORE_SMITHY_HIT;
    if (part <= 1) {
        // 0 the gear, 1 the gear in pieces: both jump back from the blow, the pieces fly apart.
        coreStretchPos = corner * size;
        vec2 jolt = after <= 0.0 ? vec2(0.0) : vec2(-1.5, 2.0) * exp(-after * 0.7) * cos(after * 2.4);
        float grow = part == 1 ? 1.0 - 0.2 * exp(-max(0.0, elapsed - CORE_SMITHY_RESULT) * 0.8) : 1.0;
        return topLeft + jolt + size * 0.5 + (corner - 0.5) * size * grow - Position.xy;
    }
    if (part == 4) {
        // The hammer, three times its size: back a little, down on the gear, a short rest, and away.
        coreStretchPos = corner * size;
        float back = smoothstep(0.0, 2.2, elapsed);
        float down = clamp((elapsed - 2.2) / (CORE_SMITHY_HIT - 2.2), 0.0, 1.0);
        float away = 1.0 - pow(1.0 - clamp((elapsed - CORE_SMITHY_HIT - 0.8) / 6.0, 0.0, 1.0), 3.0);
        vec3 pose = mix(vec3(30.0, -28.0, 38.0), vec3(37.0, -35.0, 70.0), back);
        pose = mix(pose, vec3(11.0, -9.0, -14.0), down * down * down);
        pose = mix(pose, vec3(32.0, -34.0, 48.0), away);
        float angle = -radians(pose.z);
        vec2 arm = (corner - 0.5) * size * 3.0;
        vec2 at = topLeft - vec2(0.0, CORE_SMITHY_LIFT) + vec2(100.0, 58.0) + pose.xy;
        return at + vec2(arm.x * cos(angle) - arm.y * sin(angle), arm.x * sin(angle) + arm.y * cos(angle)) - Position.xy;
    }
    if (part == 6) {
        // The word on its band, its middle on the ring's.
        if (elapsed < CORE_SMITHY_RESULT) return vec2(0.0);
        coreStretchPos = corner * size;
        coreStretchSize = size;
        return topLeft - vec2(0.0, CORE_SMITHY_LIFT - floor(CORE_SMITHY_RING * 0.5) + floor(size.y * 0.5)) + coreStretchPos - Position.xy;
    }
    if (part == 5) {
        // The light on a level pip that has just been reached: 39 px around the glyph's centre.
        coreStretchPos = corner * 39.0;
        return topLeft - vec2(15.0) + coreStretchPos - Position.xy;
    }
    // 2 sparks and smoke over the ring, 3 the glow behind it.
    coreStretchPos = corner * CORE_SMITHY_RING;
    return topLeft - vec2(0.0, part == 2 ? CORE_SMITHY_LIFT : 0.0) + coreStretchPos - Position.xy;
}

/*
 * The dressing room (menu/kokonut/DressingRoom): a player's whole body in 3D, drawn from the skin the client already has.
 * The client binds the full 64 x 64 skin for a player head in text, so the head's quad is made large and quad_paint.glsl
 * coreDollPaint casts a ray per pixel at the body's boxes. Only the shadow copy draws (alpha 245); the head itself has
 * the text colour CORE_DOLL_HIDDEN and is dropped. Glyphs marked 248 are used the same way: a mob's skin, the trail of a
 * move effect, a damage number, a pet's boxes (pack/PetGlyphs, coreDollPaint reads them from the glyph's pixels). Colour
 * bits: 0-2 part (0 body, 1 trail, 2 number, 3 pet), 3-5 its kind, 6-7 a size or variant (a pet: 0 stage, 1 icon),
 * 8-15 how far above its own text line it is drawn. Everything loops on the game clock, so a redrawn menu does not jump.
 */
const int CORE_DOLL_ALPHA = 245;
const ivec3 CORE_DOLL_HIDDEN = ivec3(1, 2, 3);
const int CORE_DOLL_INDEX = 1 << 25;
const vec2 CORE_DOLL_SIZE = vec2(150.0, 170.0);
const vec2 CORE_TRAIL_SIZE = vec2(140.0, 150.0);
/** Room under the feet in both. */
const float CORE_DOLL_GROUND = 14.0;
/** A pet on the stage, with the ground 14 px over the lower edge, and one in a list. */
const vec2 CORE_PET_SIZE = vec2(200.0, 124.0);
const float CORE_PET_ICON = 24.0;
/** Length of one blow; the number it leaves shows from CORE_BLOW_HIT for CORE_NUMBER_TICKS (as kokonut_damage does). */
const float CORE_BLOW_TICKS = 40.0;
const float CORE_BLOW_HIT = 8.0;
const float CORE_NUMBER_TICKS = 20.0;

/** Whether this is the face (or hat) quad of a player head: exactly that part of a 64 x 64 texture. */
bool coreSkinQuad(out vec2 corner, out bool hat) {
    vec2 at = UV0 * 64.0;
    hat = at.x > 24.0;
    corner = step(vec2(hat ? 44.0 : 12.0, 12.0), at);
    return all(equal(textureSize(Sampler0, 0), ivec2(64)))
            && abs(abs(at.x - (hat ? 44.0 : 12.0)) - 4.0) < 0.1 && abs(abs(at.y - 12.0) - 4.0) < 0.1;
}

vec2 coreDoll(ivec4 data, vec2 corner, vec2 size, ivec2 origin) {
    if (data.a != CORE_DOLL_ALPHA) return vec2(0.0);
    int bits = (data.r << 16) | (data.g << 8) | data.b;
    int part = bits & 7;
    float time = GameTime * CORE_CLOCK_TICKS;
    vec2 topLeft = Position.xy - corner * size - vec2(1.0, 1.0 + float((bits >> 8) & 255));  // without the shadow's offset
    coreStretchIndex = CORE_DOLL_INDEX | bits;
    coreSkinOrigin = part == 0 && size.x > 8.0 || part == 3 ? origin + 1 : origin;  // a marked skin lies inside its border
    corePopupOpacity = time;
    if (part == 3) {
        // The glyph is drawn as high as its box; on the stage the box is wider and centred on it.
        bool icon = ((bits >> 6) & 3) == 1;
        vec2 box = icon ? vec2(CORE_PET_ICON) : CORE_PET_SIZE, drawn = size * (box.y / size.y);
        topLeft = Position.xy - corner * drawn - vec2(1.0, 1.0 + float((bits >> 8) & 255));
        coreStretchPos = corner * box;
        return topLeft + vec2((drawn.x - box.x) * 0.5, 0.0) + coreStretchPos - Position.xy;
    }
    if (part == 2) {
        // One of three numbers in turn; it rises half a block and is gone.
        float shown = mod(time, CORE_BLOW_TICKS) - CORE_BLOW_HIT;
        if (shown < 0.0 || shown >= CORE_NUMBER_TICKS || int(mod(time, CORE_BLOW_TICKS * 3.0) / CORE_BLOW_TICKS) != ((bits >> 3) & 7)) {
            coreStretchIndex = -2;
            return vec2(0.0);
        }
        coreStretchPos = corner * size;
        return topLeft + coreStretchPos - vec2(0.0, shown * 1.3) - Position.xy;
    }
    // Both stand on the glyph's bottom edge: the body centred on it, the trail to its right.
    vec2 box = part == 0 ? CORE_DOLL_SIZE : CORE_TRAIL_SIZE;
    coreStretchPos = corner * box;
    vec2 at = topLeft + vec2(part == 0 ? (size.x - box.x) * 0.5 : 0.0, size.y - box.y + CORE_DOLL_GROUND);
    return at + coreStretchPos - Position.xy;
}

/**
 * The rim round a name too dark for the screen (menu/kokonut/TitleMenu.Canvas.rimmed): its letters eight times in this light
 * grey, whose blue says which way each copy moves. Large letters move one pixel, ordinary ones half of one, in whole screen
 * pixels.
 */
const ivec2 CORE_RIM = ivec2(180, 192);

vec2 coreRim(int code) {
    int way = code & 7;
    if (way > 3) way++;
    float zoom = max(1.0, abs(ProjMat[0][0]) * ScreenSize.x * 0.5);
    float reach = (code & 8) != 0 ? 1.0 : max(1.0, floor(zoom * 0.5 + 0.01)) / zoom;
    return vec2(float(way % 3 - 1), float(way / 3 - 1)) * reach;
}

vec2 coreOffset(ivec4 data) {
    if (data.a == 255 && all(equal(data.rg, CORE_RIM)) && data.b >= 192 && data.b < 208) return coreRim(data.b - 192);
    vec2 corner;
    bool hat;
    if (coreSkinQuad(corner, hat)) {
        bool hidden = data.a == 255 && all(equal(data.rgb, CORE_DOLL_HIDDEN));
        if (hidden || hat && data.a == CORE_DOLL_ALPHA) {
            coreStretchIndex = -2;
            return vec2(0.0);
        }
        if (data.a == CORE_DOLL_ALPHA) return coreDoll(data, corner, vec2(8.0), ivec2(0));
    }
    float layerOffset;
    int kind;
    ivec2 skinOrigin;
    bool marked = coreGlyphCorner(corner, layerOffset, kind, skinOrigin);
    if (marked) coreStretchIndex = -2;
    if (marked && kind == 3) return coreScreenWarning(data, corner);
    if (marked && kind == 4) return coreHoverGlyph(data, corner);
    if (marked && kind == 5) return coreSmithy(data, corner, skinOrigin);
    if (marked && kind == 6) return coreDoll(data, corner, vec2(coreMarkerSize), skinOrigin);
    if (marked && kind == 0 && data.a >= CORE_STRETCH_FIRST && data.a <= CORE_STRETCH_LAST) {
        int width = data.r | ((data.g & 1) << 8);
        int height = ((data.g >> 1) & 127) | ((data.b & 3) << 7);
        vec2 target = vec2(float(width), float(height));
        int yOffset = (data.b >> 4) & 15;
        coreStretchPos = corner * target;
        coreStretchSize = target;
        coreStretchIndex = 0;
        coreSkinOrigin = skinOrigin;
        return corner * (target - vec2(8.0)) - vec2(1.0) + vec2(0.0, float(yOffset) - layerOffset);
    }
    if (marked && kind == 2 && data.a >= CORE_MOVING_FIRST && data.a <= CORE_MOVING_LAST) {
        int state = (data.a - CORE_MOVING_FIRST) % 8;
        int yOffset = (data.a - CORE_MOVING_FIRST) / 8;
        bool slider = state == 3 || state == 4 || state == 5 || state == 7;
        vec2 target = slider ? vec2(10.0, 18.0) : vec2(14.0, 20.0);
        coreStretchPos = corner * target;
        coreStretchSize = target;
        coreStretchIndex = 64;
        coreSkinOrigin = skinOrigin;
        float start = float(data.r | ((data.g & 127) << 8));
        float elapsed = mod(GameTime * CORE_CLOCK_TICKS - start + CORE_CLOCK_TICKS, CORE_CLOCK_TICKS);
        if (elapsed > CORE_CLOCK_TICKS / 2.0) {
            elapsed = 0.0;
        }
        float remaining = 1.0 - clamp(elapsed / CORE_MOVING_TICKS, 0.0, 1.0);
        float distance = float(data.b - 128) * remaining * remaining * remaining;
        return corner * (target - vec2(8.0))
                + ((data.g & 128) != 0 ? vec2(0.0, distance) : vec2(distance, 0.0)) - vec2(1.0) + vec2(0.0, float(yOffset));
    }
    if (marked && kind == 1 && data.a >= 26 && data.a <= 249) {
        int popupPaint = (data.a - 26) >> 5;
        vec2 target = vec2(float(data.r | ((data.g & 1) << 8)), popupPaint == 6 ? 22.0 : 24.0);
        coreStretchPos = corner * target;
        coreStretchSize = target;
        coreStretchIndex = 0;
        coreSkinOrigin = skinOrigin;
        corePopupOpacity = corePopupFade(data, (data.a - 26) & 31);
        return corner * (target - vec2(8.0)) - vec2(1.0) - vec2(0.0, layerOffset + 12.0 * (1.0 - corePopupOpacity));
    }
    if (marked) return vec2(0.0);
    bool positioned = corePositionedGlyph();
    if (positioned && data.a == 255 && all(equal(data.rgb, ivec3(252, 253, 239)))) {
        coreStretchIndex = -2;
        return vec2(0.0);
    }
    if (positioned && data.a >= 128 && data.a <= 136) {
        coreStretchIndex = 66;
        return vec2(-1.0, float(data.a - 128) - 1.0);
    }
    if ((data.a == 255 || data.a == 25 || data.a >= 58 && data.a <= 121) && corePopupTextMarker()) {
        coreStretchIndex = -2;
        if (data.a == 25) {
            coreStretchIndex = 65;
            return vec2(-1.0, -1.0 - float(data.r | (data.g << 8)));
        }
        if (data.a >= 58 && data.a <= 121) {
            coreStretchIndex = 65;
            corePopupOpacity = corePopupFade(data, (data.a - 58) & 31);
            return vec2(-1.0, -1.0 - float(data.r | ((data.g & 1) << 8)) - 12.0 * (1.0 - corePopupOpacity));
        }
        return vec2(0.0);
    }
    if (data.a == 25) {
        return vec2(-1.0, -1.0 - float(data.r | (data.g << 8)));
    }
    return vec2(0.0);
}

