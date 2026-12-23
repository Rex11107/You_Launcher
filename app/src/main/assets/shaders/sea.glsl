// Mare e luna: una luna piena sull'orizzonte e la sua scia che trema sull'acqua.
void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 uv = fragCoord / uRes;
    float x = (fragCoord.x - 0.5 * uRes.x) / uRes.y + uShift * 0.015;
    const float H = 0.40;
    vec2 moon = vec2(0.035, 0.63);
    vec3 col;
    if (uv.y > H) {
        float k = (uv.y - H) / (1.0 - H);
        col = mix(vec3(0.10, 0.20, 0.31), vec3(0.012, 0.024, 0.07), smoothstep(0.0, 0.75, k));
        vec2 q = vec2(x, uv.y) - moon;
        float d = length(q);
        col += stars(vec2(x, uv.y) + 5.0, 125.0) * smoothstep(0.1, 0.5, k) * smoothstep(0.05, 0.2, d);
        float face = 0.86 + 0.14 * smoothstep(0.35, 0.6, fbm3(q * 34.0 + 9.0));
        col = mix(col, vec3(1.0, 0.95, 0.83) * face, smoothstep(0.0535, 0.0515, d));
        col += vec3(0.50, 0.58, 0.66) * exp(-max(d - 0.052, 0.0) * 13.0) * 0.36 * step(0.052, d);
        float veil = fbm(vec2(x * 2.6 + uTime * 0.006, uv.y * 9.0));   // nuvole basse e sottili
        col = mix(col, vec3(0.12, 0.20, 0.29), smoothstep(0.48, 0.8, veil) * smoothstep(0.42, 0.0, k) * 0.7);
    } else {
        float z = 0.055 / (H - uv.y + 0.006);                       // più vicino all'orizzonte = più lontano
        vec2 w = vec2(x * (z * 5.0 + 4.0), z * 7.0 - (H - uv.y) * 26.0);   // anche da vicino le onde restano fitte
        float a = noise(vec2(w.x * 2.2 + uTime * 0.10, w.y * 3.0 + uTime * 0.34));
        float b = noise(vec2(w.x * 5.1 - uTime * 0.13, w.y * 7.0 + uTime * 0.52));
        float wave = a * 0.6 + b * 0.4;
        float down = (H - uv.y) / H;
        col = mix(vec3(0.075, 0.155, 0.235), vec3(0.008, 0.022, 0.052), smoothstep(0.0, 0.7, down));
        col += vec3(0.03, 0.06, 0.085) * (wave - 0.5);
        float path = exp(-pow((x - moon.x) / (0.035 + down * 0.085), 2.0));
        float glint = smoothstep(0.52 + down * 0.10, 0.80, wave);
        col += vec3(1.0, 0.91, 0.74) * path * glint * (0.95 - 0.45 * down);
        col += vec3(0.33, 0.40, 0.45) * path * 0.20 * (1.0 - down);
    }
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 200.0, 1.0);
}
