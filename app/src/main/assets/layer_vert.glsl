#version 300 es
layout(location=0) in vec2 aPos;
uniform mat3 uView;
uniform vec2 uSize, uScreen;
out vec2 vUv;
void main() {
  vUv = aPos * 0.5 + 0.5;
  vec2 p = (uView * vec3(vUv * uSize, 1.0)).xy / uScreen * 2.0 - 1.0;
  gl_Position = vec4(p.x, -p.y, 0.0, 1.0);
}
