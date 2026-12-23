// Curve di livello: una mappa in rilievo che cambia lentissimamente, in linee sottili su fondo quasi nero.
float land(vec2 p) {
    float t = uTime * 0.012;
    return (noise(p + vec2(t, 4.0)) * 0.62 + noise(p * 2.1 + vec2(7.0, -t * 1.3)) * 0.27 + noise(p * 4.3 + 2.0) * 0.06) * 21.0;
}

void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 p = (fragCoord - 0.5 * uRes) / uRes.y * 2.3;
    p.x += uShift * 0.08;
    float e = 2.3 / uRes.y, h = land(p);
    float slope = length(vec2(land(p + vec2(e, 0.0)) - h, land(p + vec2(0.0, e)) - h)) + 0.0004;
    float px = abs(fract(h) - 0.5);
    px = (0.5 - px) / slope / max(uRes.y / 1750.0, 0.6);                                        // distanza dalla curva, in pixel
    float idx = floor(h + 0.5);
    float major = step(mod(idx, 5.0), 0.5);                         // una curva ogni cinque è più marcata
    float line = 1.0 - smoothstep(0.35 + major * 0.45, 1.35 + major * 0.75, px);
    vec3 tint = max(uAccent, vec3(0.08));
    vec3 col = tint * 0.05 * smoothstep(4.0, 17.0, h) + vec3(0.008, 0.009, 0.013);
    col += tint * line * (0.34 + 0.46 * major) * (0.45 + 0.75 * smoothstep(4.0, 17.0, h));
    fragColor = vec4(col, 1.0);
}
