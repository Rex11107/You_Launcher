// Pianeta: un grande mondo a fasce che ruota piano nell'angolo in basso, con l'atmosfera accesa sul bordo.
void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 p = (fragCoord - 0.5 * uRes) / uRes.y;
    p.x += uShift * 0.03;
    vec3 col = stars(p + 6.0, 120.0) + stars(p * 1.8 + 2.0, 85.0) * 0.55;
    col += vec3(0.035, 0.02, 0.07) * fbm3(p * 2.6 + 8.0);
    vec2 c = vec2(-0.10, -0.40);
    const float R = 0.36;
    vec2 q = (p - c) / R;
    float r2 = dot(q, q), r = sqrt(r2);
    vec3 sun = normalize(vec3(0.62, 0.66, 0.34));
    float px = 1.4 / (uRes.y * R);                                  // un pixel e mezzo, in raggi: bordo morbido
    {
        float side = smoothstep(-0.35, 0.8, dot(q / max(r, 0.001), sun.xy));
        col += vec3(0.32, 0.48, 1.0) * exp(-max(r - 1.0, 0.0) * 20.0) * side * 0.75;
    }
    if (r < 1.0 + px) {
        vec3 n = vec3(q, sqrt(max(1.0 - r2, 0.0)));
        float cs = 0.927, sn = 0.375;                               // asse inclinato di 22 gradi
        vec3 m = vec3(n.x * cs + n.y * sn, -n.x * sn + n.y * cs, n.z);
        float lon = atan(m.x, m.z) + uTime * 0.045;                 // un giro in poco più di due minuti
        float swirl = fbm(vec2(lon * 2.2 + 0.6 * sin(m.y * 9.0 + uTime * 0.02), m.y * 9.0)) - 0.45;
        float band = m.y * 7.5 + swirl * 0.85;
        float t = 0.5 + 0.5 * sin(band * 2.4);
        vec3 land = mix(vec3(0.30, 0.30, 0.52), vec3(0.74, 0.54, 0.58), t);
        land = mix(land, vec3(0.95, 0.80, 0.70), smoothstep(0.35, 1.0, 0.5 + 0.5 * sin(band * 5.3 + 1.0)) * 0.42);
        float lit = smoothstep(-0.12, 0.85, dot(n, sun));
        vec2 eye = vec2(mod(lon, 6.2832) - 3.0, m.y + 0.22) * vec2(1.0, 2.4);              // una tempesta che passa con la rotazione
        land = mix(land, vec3(0.93, 0.62, 0.54), smoothstep(0.36, 0.20, length(eye)) * (0.65 + 0.35 * sin(length(eye) * 46.0 + atan(eye.y, eye.x))));
        vec3 globe = land * lit * 1.05 + vec3(0.006, 0.008, 0.02);
        globe += vec3(0.36, 0.52, 1.0) * pow(1.0 - n.z, 2.6) * smoothstep(-0.25, 0.6, dot(n, sun)) * 0.9;
        col = mix(col, globe, smoothstep(1.0 + px, 1.0 - px, r));
    }
    // una piccola luna in orbita: passa davanti al pianeta, poi gli sparisce dietro
    float o = uTime * 0.028 + 0.9;
    vec2 s = p - (c + vec2(cos(o) * 0.56, sin(o) * 0.10 + cos(o) * 0.20 + 0.34));
    float ls = length(s) / 0.024, mp = px * R / 0.024;
    if (ls < 1.0 + mp && (r > 1.0 || sin(o) < 0.0)) {
        vec3 n = vec3(s / 0.024, sqrt(max(1.0 - ls * ls, 0.0)));
        vec3 rock = vec3(0.80, 0.78, 0.82) * smoothstep(-0.05, 0.9, dot(n, sun)) * (0.82 + 0.25 * noise(s * 230.0));
        col = mix(col, rock, smoothstep(1.0 + mp, 1.0 - mp, ls));
    }
    col = 1.0 - exp(-col * 1.5);
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 220.0, 1.0);
}
