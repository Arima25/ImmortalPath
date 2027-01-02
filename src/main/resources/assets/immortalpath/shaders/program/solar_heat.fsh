#version 150
uniform sampler2D DiffuseSampler;
uniform float AshTime;
uniform float Intensity;
in vec2 uv;
out vec4 fragColor;
void main() {
    float a=sin(uv.x*62.0+uv.y*36.0-AshTime*2.8);
    float b=cos(uv.y*123.0+uv.x*11.0+2.2*a-AshTime*4.0);
    float heat=(1.0-smoothstep(.42,.86,uv.y))*Intensity;
    vec2 offset=vec2(b*.0018,a*.0014)*heat;
    vec3 color=texture(DiffuseSampler,clamp(uv+offset,vec2(.001),vec2(.999))).rgb;
    float rim=max(0.0,texture(DiffuseSampler,uv+vec2(-.001,.002)).r-color.r);
    fragColor=vec4(color+vec3(.35,.21,.06)*rim,1.0);
}
