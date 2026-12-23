// Nevicata: fiocchi su più piani davanti a un bosco di abeti, in una sera blu.
float flakes(vec2 p, float cells, float speed, float id) {
    p.y += uTime * speed;
    p.x += 0.02 * sin(uTime * 0.35 + p.y * 5.0 + id);
    vec2 g = p * cells + id * 17.3, c = floor(g), f = fract(g) - 0.5;
    float n = hash(c);
    if (n < 0.45) return 0.0;
    vec2 o = (vec2(hash(c + 3.3), hash(c + 6.1)) - 0.5) * 0.7;
    float r = 0.05 + 0.07 * hash(c + 9.4);
    return smoothstep(r, r * 0.25, length(f - o)) * (0.5 + 0.5 * n);
}

// abete della cella: sagoma a triangoli sovrapposti; restituisce l'altezza coperta in quel punto
float pine(float x, float cells, float id, float tall) {
    float g = x * cells + id * 5.7, c = floor(g), f = abs(fract(g) - 0.5 - 0.22 * (hash(vec2(c, id)) - 0.5));
    float h = tall * (0.55 + 0.45 * hash(vec2(c + 4.0, id + 2.0)));
    float k = clamp(f / 0.42, 0.0, 1.0);
    return h * (1.0 - k) * (0.88 + 0.12 * step(0.5, fract(k * 5.0)));
}

void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 uv = fragCoord / uRes;
    float x = (fragCoord.x - 0.5 * uRes.x) / uRes.y;
    vec3 col = mix(vec3(0.30, 0.42, 0.58), vec3(0.055, 0.095, 0.20), smoothstep(0.2, 0.95, uv.y));
    for (int i = 0; i < 3; i++) {
        float k = float(i) / 2.0, sx = x + uShift * (0.01 + 0.03 * k);
        float ground = 0.30 - 0.125 * k + 0.05 * (noise(vec2(sx * 3.2 + k * 7.0, k)) - 0.5);
        float top = ground + pine(sx, 15.0 - 5.5 * k, 1.0 + k, 0.085 + 0.075 * k);
        vec3 tree = mix(vec3(0.20, 0.30, 0.44), vec3(0.035, 0.065, 0.125), k);
        vec3 snowy = mix(vec3(0.40, 0.51, 0.66), vec3(0.62, 0.72, 0.86), k);
        col = mix(col, tree, smoothstep(top + 0.0015, top - 0.0015, uv.y));
        col = mix(col, snowy * (0.72 + 0.28 * smoothstep(ground - 0.16, ground, uv.y)), smoothstep(ground + 0.002, ground - 0.002, uv.y));
    }
    vec2 p = vec2(x + uShift * 0.02, uv.y);
    float s = flakes(p, 34.0, 0.018, 1.0) * 0.30 + flakes(p + 1.0, 20.0, 0.030, 2.0) * 0.42;
    s += flakes(p + 2.0, 11.0, 0.046, 3.0) * 0.50 + flakes(p + 3.0, 6.0, 0.068, 4.0) * 0.26;
    col += vec3(0.86, 0.92, 1.0) * s;
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 200.0, 1.0);
}
