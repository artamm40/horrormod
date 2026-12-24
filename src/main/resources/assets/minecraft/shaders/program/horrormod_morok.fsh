#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 fromCenter = texCoord - 0.5;
    float edge = dot(fromCenter, fromCenter) * 2.0;           // 0 in the middle, 1 in the corners
    vec2 step = oneTexel * (2.0 + 7.0 * edge);                // blur grows towards the edges

    vec3 sum = vec3(0.0);
    for (int x = -2; x <= 2; x++) {
        for (int y = -2; y <= 2; y++) {
            sum += texture(DiffuseSampler, texCoord + vec2(x, y) * step).rgb;
        }
    }
    vec3 color = sum / 25.0;
    vec3 ghost = texture(DiffuseSampler, texCoord - fromCenter * 0.05).rgb;   // double vision
    color = mix(color, ghost, 0.3);
    color *= 1.0 - clamp(edge * 0.8, 0.0, 0.75);              // dark rim
    fragColor = vec4(color, 1.0);
}
