// Luci della città: punti luminosi sfocati che galleggiano nella sera, come da una finestra.
vec3 lamp(float n) {
    if (n < 0.42) return vec3(1.0, 0.62, 0.26);
    if (n < 0.62) return vec3(1.0, 0.34, 0.24);
    if (n < 0.80) return vec3(0.24, 0.74, 0.86);
    return vec3(0.92, 0.88, 0.78);
}

vec3 lights(vec2 p, float cells, float id, float soft) {
    vec2 g = p * cells + vec2(id * 7.3, id * 3.1);
    vec2 c = floor(g), f = fract(g) - 0.5;
    float n = hash(c + id * 11.0);
    if (n < 0.42) return vec3(0.0);
    vec2 o = (vec2(hash(c + 2.4), hash(c + 5.9)) - 0.5) * 0.34;
    o += 0.04 * vec2(sin(uTime * 0.23 + n * 40.0), cos(uTime * 0.19 + n * 31.0));
    float r = 0.15 + 0.15 * hash(c + 8.2), d = length(f - o);
    float disc = smoothstep(r, r * (1.0 - soft), d);
    float rim = smoothstep(r * 0.62, r * 0.97, d) * disc;          // l'orlo di una luce fuori fuoco è più chiaro
    float glow = 0.7 + 0.3 * sin(uTime * (0.3 + n * 0.5) + n * 60.0);
    return lamp(hash(c + 4.6)) * (disc * 0.42 + rim * 0.34) * glow;
}

void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 uv = fragCoord / uRes;
    vec2 p = vec2((fragCoord.x - 0.5 * uRes.x) / uRes.y, uv.y);
    vec3 col = mix(vec3(0.045, 0.035, 0.085), vec3(0.012, 0.018, 0.05), smoothstep(0.05, 0.8, uv.y));
    float low = smoothstep(0.80, 0.22, uv.y);                       // in alto resta buio e tranquillo
    col += vec3(0.085, 0.045, 0.05) * exp(-pow((uv.y - 0.26) * 4.2, 2.0));
    p.x += uShift * 0.02;
    col += lights(p + vec2(uTime * 0.0012, 0.0), 13.0, 1.0, 0.5) * low * low * 0.85;
    p.x += uShift * 0.03;
    col += lights(p - vec2(uTime * 0.0018, 0.0), 7.5, 2.0, 0.3) * low * 0.85;
    p.x += uShift * 0.05;
    col += lights(p + vec2(uTime * 0.0025, 0.0), 4.2, 3.0, 0.2) * low * 0.6;
    col = 1.0 - exp(-col * 1.7);
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 200.0, 1.0);
}
