#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

out vec3 viewDir;

// Full-screen triangle; the view ray of every pixel is recovered from the frame's own projection, so camera
// rotation, FOV changes and view bobbing move the sky exactly like the world.
void main() {
    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    vec2 ndc = uv * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);

    mat4 inverseViewProjection = inverse(ProjMat * ModelViewMat);
    vec4 nearPoint = inverseViewProjection * vec4(ndc, -1.0, 1.0);
    vec4 farPoint = inverseViewProjection * vec4(ndc, 1.0, 1.0);
    viewDir = farPoint.xyz / farPoint.w - nearPoint.xyz / nearPoint.w;
}
