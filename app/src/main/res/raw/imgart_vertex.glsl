#version 300 es
layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aTexCoord;

uniform mat4 uPerspectiveMatrix;
out vec2 vUv;

void main() {
    vUv = aTexCoord;
    gl_Position = uPerspectiveMatrix * vec4(aPosition, 0.0, 1.0);
}
