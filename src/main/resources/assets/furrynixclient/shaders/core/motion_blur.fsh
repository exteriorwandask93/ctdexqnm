#version 330

uniform sampler2D History;
layout(std140) uniform BlurParams {
    vec4 Decay;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(History, texCoord).rgb, Decay.x);
}
