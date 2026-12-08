package com.akshaykadam.pixelboard.extension.rambler;

/** GLES 3 translation of the PixelBoard 1.4.0 fmb shader.
 * Requires a 256x1 CLAMP_TO_EDGE, LINEAR-filtered stock gradient texture.
 * Output uses premultiplied alpha; blend with ONE, ONE_MINUS_SRC_ALPHA.
 * Experimental: not yet connected to the keyboard renderer.
 */
final class GboardStockGlowShader {
    private GboardStockGlowShader() {}
    static final String FRAGMENT =
        "#version 300 es\n" +
        "precision highp float;\n" +
        "precision highp int;\n" +
        "out vec4 fragColor;\n" +
        "uniform vec2 in_size;\n" +
        "uniform vec4 in_color_start;\n" +
        "uniform vec4 in_color_end;\n" +
        "uniform float in_Inset;\n" +
        "uniform float in_CornerRadius;\n" +
        "uniform float in_FeatherRadius;\n" +
        "uniform float in_OffsetY;\n" +
        "\n" +
        "uniform int in_use_turbulence;\n" +
        "uniform int in_single_noise;\n" +
        "uniform float in_gridNum;\n" +
        "uniform vec3 in_noiseMove;\n" +
        "uniform float in_noise_threshold_min;\n" +
        "uniform float in_noise_threshold_max;\n" +
        "uniform float in_warpAmplitude;\n" +
        "uniform float in_noiseRatio;\n" +
        "uniform float in_gradient_alpha;\n" +
        "uniform sampler2D in_gradient_lut;\n" +
        "\n" +
        "float dist_to_range(float x, float x1, float x2) {\n" +
        "  float d1 = x - x1;\n" +
        "  float d2 = x - x2;\n" +
        "  return min(abs(d1), abs(d2)) * sign(d1 * d2);\n" +
        "}\n" +
        "\n" +
        "float dist_to_rect(vec2 n, float x1, float y1, float x2, float y2) {\n" +
        "  float dx = dist_to_range(n.x, x1, x2);\n" +
        "  float dy = dist_to_range(n.y, y1, y2);\n" +
        "  float out_x = step(0.0, dx);\n" +
        "  float out_y = step(0.0, dy);\n" +
        "  float in_rect = step(2.0, 2.0 - out_x - out_y);\n" +
        "  float dist_out = length(vec2(dx * out_x, dy * out_y));\n" +
        "  float dist_in = max(dx, dy);\n" +
        "  return dist_in * in_rect + dist_out * (1.0 - in_rect);\n" +
        "}\n" +
        "\n" +
        "float feather(float x, float noiseVal) {\n" +
        "  float xx = x;\n" +
        "  float a = 1. / (1.0 + exp(-xx/.5/(1.+noiseVal*2.)));\n" +
        "  return a;\n" +
        "}\n" +
        "\n" +
        "float getColorTurbulenceMask(float luma) {\n" +
        "  luma = luma * 0.5 + 0.5;\n" +
        "  return clamp(luma, 0.0, 1.0);\n" +
        "}\n" +
        "\n" +
        "int imod(int a, int b) {\n" +
        "  return a - (b * (a / b));\n" +
        "}\n" +
        "\n" +
        "ivec3 imod(ivec3 a, int b) {\n" +
        "  return ivec3(imod(a.x, b), imod(a.y, b), imod(a.z, b));\n" +
        "}\n" +
        "\n" +
        "vec3 hash(vec3 p) {\n" +
        "  ivec3 v = ivec3(p);\n" +
        "  v = v * 1671731 + 10139267;\n" +
        "  v.x += v.y * v.z;\n" +
        "  v.y += v.z * v.x;\n" +
        "  v.z += v.x * v.y;\n" +
        "  ivec3 v2 = v / 65536;\n" +
        "  v = imod((10 - imod((v + v2), 10)), 10);\n" +
        "  v.x += v.y * v.z;\n" +
        "  v.y += v.z * v.x;\n" +
        "  v.z += v.x * v.y;\n" +
        "  return vec3(sin(float(v.x)), cos(float(v.y)), sin(float(v.z)));\n" +
        "}\n" +
        "\n" +
        "const float SKEW = 0.3333333;\n" +
        "const float UNSKEW = 0.1666667;\n" +
        "\n" +
        "float simplex3d(vec3 p) {\n" +
        "  vec3 s = floor(p + (p.x + p.y + p.z) * SKEW);\n" +
        "  vec3 u = s - (s.x + s.y + s.z) * UNSKEW;\n" +
        "  vec3 c0 = p - u;\n" +
        "  vec3 en = c0 - c0.yzx;\n" +
        "  en = step(vec3(0.0), en);\n" +
        "  vec3 offset1 = en * (1.0 - en.zxy);\n" +
        "  vec3 offset2 = 1.0 - en.zxy * (1.0 - en);\n" +
        "  vec3 offset3 = vec3(1.0);\n" +
        "  vec3 c1 = c0 - offset1 + UNSKEW;\n" +
        "  vec3 c2 = c0 - offset2 + UNSKEW * 2.0;\n" +
        "  vec3 c3 = c0 - offset3 + UNSKEW * 3.0;\n" +
        "  vec4 w;\n" +
        "  w.x = dot(c0, c0);\n" +
        "  w.y = dot(c1, c1);\n" +
        "  w.z = dot(c2, c2);\n" +
        "  w.w = dot(c3, c3);\n" +
        "  w = max(0.6 - w, 0.0);\n" +
        "  vec4 nc;\n" +
        "  nc.x = dot(hash(s), c0);\n" +
        "  nc.y = dot(hash(s + offset1), c1);\n" +
        "  nc.z = dot(hash(s + offset2), c2);\n" +
        "  nc.w = dot(hash(s + offset3), c3);\n" +
        "  nc *= w*w*w*w;\n" +
        "  return dot(vec4(32.0), nc);\n" +
        "}\n" +
        "\n" +
        "float turbulenceNoise(vec2 p) {\n" +
        "  vec2 uv = p / in_size.yy;\n" +
        "  vec3 noiseP = vec3(uv + in_noiseMove.xy, in_noiseMove.z) * in_gridNum;\n" +
        "  return getColorTurbulenceMask(simplex3d(noiseP));\n" +
        "}\n" +
        "\n" +
        "float featuredRoundedRect(vec2 n) {\n" +
        "  float inset = in_Inset + in_CornerRadius + in_FeatherRadius;\n" +
        "  float d = dist_to_rect(n - vec2(0.0, in_OffsetY), inset, inset, in_size.x - inset, in_size.y - inset);\n" +
        "\n" +
        "  float noiseVal = 0.0;\n" +
        "  noiseVal = turbulenceNoise(n);\n" +
        "\n" +
        "  float noiseVal1D = in_single_noise != 0\n" +
        "      ? noiseVal\n" +
        "      : turbulenceNoise(vec2(n.x, in_size.y * 0.5));\n" +
        "  d += (noiseVal1D - 0.5) * in_warpAmplitude; // Warp distance symmetrically\n" +
        "\n" +
        "  return feather((d - in_CornerRadius - in_FeatherRadius) / in_FeatherRadius, noiseVal);\n" +
        "}\n" +
        "\n" +
        "vec4 shade(vec2 p) {\n" +
        "  float alpha = featuredRoundedRect(p);\n" +
        "  if (alpha <= 0.0 && in_color_end.a <= 0.0) {\n" +
        "    return vec4(0.0);\n" +
        "  }\n" +
        "  vec4 currentColor = mix(in_color_end, in_color_start, alpha);\n" +
        "\n" +
        "  float t = in_size.x > 0.0 ? clamp(p.x / in_size.x, 0.0, 1.0) : 0.0;\n" +
        "  vec3 gradientRgb = texture(in_gradient_lut, vec2((t * 255.0 + 0.5) / 256.0, 0.5)).rgb;\n" +
        "  vec4 gradientColor = vec4(gradientRgb, alpha);\n" +
        "\n" +
        "  vec4 color = mix(currentColor, gradientColor, clamp(in_gradient_alpha, 0.0, 1.0));\n" +
        "  return vec4(color.rgb * color.a, color.a);\n" +
        "}\n" +
        "void main() { fragColor = shade(vec2(gl_FragCoord.x, in_size.y - gl_FragCoord.y)); }\n";
}