#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uTex;
uniform float uPaper;
out vec4 o;
void main() { o = uPaper > 0.5 ? vec4(1.0) : texture(uTex, vUv); }
