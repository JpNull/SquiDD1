#version 300 es
precision highp float;
in vec2 vUv;
in vec2 vPaper;
uniform vec4 uColor;
uniform float uBristle, uLoad;
out vec4 o;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
  float a = uColor.a * (1.0 - smoothstep(0.75, 1.0, length(vUv)));
  if (uBristle > 0.5) {
    float hair = hash(vec2(floor(vUv.y * 18.0), 3.0));
    a *= step(1.0 - uLoad, hair) * (0.5 + 0.5 * hair);
    a *= 0.75 + 0.25 * hash(floor(vPaper / 3.0));
  }
  o = vec4(uColor.rgb * a, a);
}
