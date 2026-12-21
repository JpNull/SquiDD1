#version 300 es
layout(location=0) in vec2 aPos;
uniform vec2 uCenter, uRadius, uSize;
uniform float uAngle;
out vec2 vUv;
out vec2 vPaper;
void main() {
  vUv = aPos;
  float c = cos(uAngle), s = sin(uAngle);
  vPaper = uCenter + mat2(c, s, -s, c) * (aPos * uRadius);
  gl_Position = vec4(vPaper / uSize * 2.0 - 1.0, 0.0, 1.0);
}
