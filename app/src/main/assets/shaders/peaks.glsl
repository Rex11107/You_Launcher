// Vette nella nebbia: cinque catene di monti al crepuscolo, con la foschia che scorre tra l'una e l'altra.
void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 uv = fragCoord / uRes;
    float x = (fragCoord.x - 0.5 * uRes.x) / uRes.y;
    vec3 haze = vec3(0.86, 0.50, 0.42);
    vec3 col = mix(haze, vec3(0.30, 0.22, 0.40), smoothstep(0.42, 0.68, uv.y));
    col = mix(col, vec3(0.06, 0.08, 0.19), smoothstep(0.6, 1.0, uv.y));
    vec2 sun = vec2(x + 0.07 + uShift * 0.01, uv.y - 0.56);
    float ds = length(sun);
    col += vec3(1.0, 0.62, 0.36) * (exp(-ds * 7.0) * 0.42 + smoothstep(0.0375, 0.035, ds) * 0.5);
    if (uv.y > 0.7) col += stars(vec2(x, uv.y) + 3.0, 130.0) * smoothstep(0.7, 0.95, uv.y) * 0.8;
    for (int i = 0; i < 5; i++) {
        float k = float(i) / 4.0;                                   // 0 = catena più lontana, 1 = più vicina
        float px = x * (1.6 + k * 1.1) + k * 13.7 + uShift * (0.02 + 0.07 * k);
        float ridge = 0.50 - k * 0.40 + (0.20 + 0.05 * k) * (fbm(vec2(px * 2.4, k * 9.0 + 1.0)) - 0.42);
        float under = ridge - uv.y;                                 // quanto siamo sotto la cresta
        if (under < -0.004) continue;
        vec3 rock = mix(vec3(0.50, 0.31, 0.40), vec3(0.025, 0.035, 0.085), pow(k, 0.65));
        // la foschia ristagna nelle valli: dipende dalla quota, non dalla forma della cresta
        float valley = smoothstep(0.50 - k * 0.38, 0.36 - k * 0.38, uv.y);
        float mist = fbm3(vec2(x * 3.4 + uTime * (0.012 + 0.012 * k) + k * 5.0, uv.y * 15.0 + k * 3.0));
        rock = mix(rock, mix(haze, vec3(0.40, 0.34, 0.50), k), valley * (0.25 + 0.75 * mist) * (0.92 - 0.60 * k));
        col = mix(col, rock, smoothstep(-0.0015, 0.0015, under));
    }
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 200.0, 1.0);
}
