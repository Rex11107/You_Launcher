// Seta: pieghe lucide che si muovono piano, nel colore d'accento.
float cloth(vec2 p) {
    float t = uTime * 0.05;
    p += 0.32 * vec2(sin(p.y * 1.9 + t), cos(p.x * 1.6 - t * 0.8));
    p += 0.17 * vec2(sin(p.y * 3.7 - t * 1.4 + 1.0), cos(p.x * 3.1 + t + 2.0));
    return sin(p.x * 2.7 + p.y * 1.5 + 0.9 * sin(p.y * 2.1 - t)) * 0.5 + sin(p.x * 5.2 - p.y * 2.4 + t * 1.2) * 0.21;
}

void mainImage(out vec4 fragColor, vec2 fragCoord) {
    vec2 p = (fragCoord - 0.5 * uRes) / uRes.y * 3.3;
    p.x += uShift * 0.10;
    float e = 0.012, h = cloth(p);
    vec3 n = normalize(vec3((h - cloth(p + vec2(e, 0.0))) / e, (h - cloth(p + vec2(0.0, e))) / e, 1.55));
    vec3 l = normalize(vec3(-0.45, 0.62, 0.66));
    float diff = max(dot(n, l), 0.0), spec = pow(max(dot(n, normalize(l + vec3(0.0, 0.0, 1.0))), 0.0), 26.0);
    vec3 base = max(uAccent, vec3(0.06));
    vec3 col = base * (0.07 + 0.60 * diff * diff) + mix(base, vec3(1.0), 0.45) * spec * 0.26;
    col += base.zxy * 0.05 * (0.5 + 0.5 * h);                       // una vena di un'altra tinta nelle ombre
    fragColor = vec4(col + (hash(fragCoord) - 0.5) / 160.0, 1.0);
}
