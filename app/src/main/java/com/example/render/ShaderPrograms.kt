package com.example.render

import android.opengl.GLES20
import android.util.Log

class ShaderProgram(vertexCode: String, fragmentCode: String) {
    val programId: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentCode)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e("ShaderProgram", "Link error: ${GLES20.glGetProgramInfoLog(programId)}")
            GLES20.glDeleteProgram(programId)
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
    }

    fun use() = GLES20.glUseProgram(programId)
    fun attr(name: String): Int = GLES20.glGetAttribLocation(programId, name)
    fun uniform(name: String): Int = GLES20.glGetUniformLocation(programId, name)

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("ShaderProgram", "Compile error ($type): ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}

object Shaders {

    const val SHADOW_DEPTH_VERTEX = """
        uniform mat4 uLightMVP;
        attribute vec3 aPos;
        varying float vDepth;
        void main() {
            vec4 pos = uLightMVP * vec4(aPos, 1.0);
            vDepth = pos.z * 0.5 + 0.5;
            gl_Position = pos;
        }
    """

    const val SHADOW_DEPTH_FRAGMENT = """
        precision highp float;
        varying float vDepth;
        void main() {
            float d = clamp(vDepth, 0.0, 1.0);
            float hi = floor(d * 255.0) / 255.0;
            float lo = fract(d * 255.0);
            gl_FragColor = vec4(hi, lo, 0.0, 1.0);
        }
    """

    const val PLANE_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        attribute vec3 aPos;
        varying vec3 vWorldPos;
        varying vec4 vShadowCoord;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vShadowCoord = uLightVP * wp;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val PLANE_FRAGMENT = """
        precision highp float;
        varying vec3 vWorldPos;
        varying vec4 vShadowCoord;
        uniform vec3 uCamPos;
        uniform vec3 uFogColor;
        uniform vec3 uGroundTint;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform float uFogDensity;
        uniform float uShadowMode;
        uniform float uShadowTexel;
        uniform sampler2D uShadowMap;
        uniform float uDynLightEnabled;
        uniform vec3 uCarPos;
        uniform vec3 uCarFwd;
        uniform vec3 uCarRight;
        uniform float uCarRearZ;
        uniform float uCarTailX;
        uniform float uBrakeGlow;
        uniform vec3 uPatrolColor;
        uniform float uWorldStyle;
        uniform vec3 uZenithColor;
        uniform float uRoadReflection;
        uniform float uSurfaceDetail;
        uniform float uVolumetricAtmo;
        uniform float uRealisticPbr;
        uniform float uRainIntensity;
        uniform float uTime;
        uniform float uConditionMode;
        uniform float uLightningBoost;
        uniform float uTerrainClip;

        float gridLine(vec2 coord, float spacing, float thickness, float distFade) {
            vec2 p = abs(fract(coord / spacing - 0.5) - 0.5) * spacing;
            float d = min(p.x, p.y);
            float aa = max(thickness, distFade);
            return 1.0 - smoothstep(thickness * 0.4, aa, d);
        }

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        // Single-pass analytic gradient noise: .x = value, .yz = (d/dx, d/dz)
        vec3 noiseGrad(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            vec2 du = 6.0 * f * (1.0 - f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            float k0 = a;
            float k1 = b - a;
            float k2 = c - a;
            float k4 = a - b - c + d;
            return vec3(
                k0 + k1 * u.x + k2 * u.y + k4 * u.x * u.y,
                du.x * (k1 + k4 * u.y),
                du.y * (k2 + k4 * u.x)
            );
        }

        float sampleDepth(vec2 uv) {
            vec4 p = texture2D(uShadowMap, uv);
            return p.r + p.g / 255.0;
        }

        float computeShadow() {
            if (uShadowMode < 0.5) return 1.0;
            vec3 sc = vShadowCoord.xyz * 0.5 + 0.5;
            if (sc.x <= 0.02 || sc.x >= 0.98 || sc.y <= 0.02 || sc.y >= 0.98 || sc.z >= 0.99) {
                return 1.0;
            }
            float curDepth = sc.z - 0.0042;
            float occ = 0.0;
            if (uShadowMode < 1.5) {
                float d = sampleDepth(sc.xy);
                occ = curDepth > d ? 1.0 : 0.0;
            } else {
                float t = uShadowTexel;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t,  t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t,  t)) ? 0.25 : 0.0;
            }
            float edgeFade = smoothstep(0.02, 0.14, min(min(sc.x, 1.0 - sc.x), min(sc.y, 1.0 - sc.y)));
            return 1.0 - occ * edgeFade * 0.68;
        }

        void main() {
            vec2 xz = vWorldPos.xz;
            if (uTerrainClip > 0.5 && abs(xz.x) < 358.5 && abs(xz.y) < 358.5) {
                discard;
            }
            float camDist = length(vWorldPos - uCamPos);
            vec3 viewDir = (vWorldPos - uCamPos) / max(camDist, 0.001);
            vec3 V = -viewDir;
            vec3 L = normalize(uSunDir);

            float nearFade = 1.0 - smoothstep(18.0, 88.0, camDist);
            float detailStrength = mix(0.65, 1.15, uSurfaceDetail);
            vec3 surfN = vec3(0.0, 1.0, 0.0);
            vec3 macroG = vec3(0.5, 0.0, 0.0);
            float microGrain = 0.0;

            if (nearFade > 0.01) {
                macroG = noiseGrad(xz * 1.35);
                float fine = hash21(floor(xz * 9.0)) - 0.5;
                microGrain = ((macroG.x - 0.5) * 0.055 + fine * 0.042) * nearFade * detailStrength;
                surfN = normalize(vec3(macroG.y * 0.055 * nearFade, 1.0, macroG.z * 0.055 * nearFade));
            }

            float distAA2 = 0.03 + camDist * 0.0022;
            float distAA10 = 0.06 + camDist * 0.0035;
            float distAA50 = 0.14 + camDist * 0.0055;

            vec3 col = uGroundTint * (1.0 + microGrain * 1.45);
            if (uWorldStyle < 0.5) {
                // Realistic Test Track Asphalt: worn rubber tracks, slab patchwork, subtle telemetry grid
                float patchTone = (valueNoise(xz * 0.09) - 0.5) * 0.055;
                float slabJoint = gridLine(xz, 24.0, 0.045, distAA10) * clamp(1.0 - camDist / 160.0, 0.0, 1.0);
                float tireGroove = exp(-abs(abs(xz.x) - 2.6) * 0.55) * 0.065;
                col = uGroundTint * (1.0 + patchTone + microGrain * 1.65 - tireGroove) - vec3(slabJoint * 0.035);

                float g2 = gridLine(xz, 2.0, 0.026, distAA2) * clamp(1.0 - camDist / 68.0, 0.0, 1.0);
                float g10 = gridLine(xz, 10.0, 0.058, distAA10) * clamp(1.0 - camDist / 180.0, 0.0, 1.0);
                float g50 = gridLine(xz, 50.0, 0.14, distAA50) * clamp(1.0 - camDist / 400.0, 0.0, 1.0);

                col = mix(col, uGroundTint + vec3(0.05, 0.06, 0.08), g2 * 0.34);
                col = mix(col, uGroundTint + vec3(0.13, 0.16, 0.21), g10 * 0.56);
                col = mix(col, vec3(0.95, 0.45, 0.18), g50 * 0.46);

                float rOrigin = length(xz);
                float ring = 1.0 - smoothstep(0.06, 0.18, abs(rOrigin - 8.0));
                col = mix(col, vec3(0.05, 0.78, 0.90), ring * 0.42 * clamp(1.0 - camDist / 160.0, 0.0, 1.0));
            } else {
                float patch = (valueNoise(xz * 0.11) - 0.5) * 0.055;
                col = (uGroundTint * vec3(0.88, 1.03, 0.88)) * (1.0 + patch + microGrain * 0.75);
                if (uWorldStyle > 1.5) {
                    float g10 = gridLine(xz, 10.0, 0.055, distAA10) * clamp(1.0 - camDist / 210.0, 0.0, 1.0);
                    col = mix(col, uGroundTint + vec3(0.12, 0.18, 0.22), g10 * 0.42);
                }
            }

            // Directional sunlight & shadow map
            float shadow = computeShadow();
            float sunNdotL = max(dot(surfN, L), 0.0);
            vec3 directSun = (uSunColor * uSunIntensity + vec3(0.55, 0.65, 0.85) * uLightningBoost) * (sunNdotL * 0.82) * shadow;
            vec3 refl = reflect(-V, surfN);
            float glintDot = max(dot(refl, L), 0.0);
            float glintPow = glintDot * glintDot;
            glintPow = glintPow * glintPow;
            glintPow = glintPow * glintPow * glintPow; // ^12 fast specular
            float sunGlint = glintPow * glintDot * glintDot * mix(0.26, 0.48, uRealisticPbr) * uSunIntensity * shadow;
            vec3 skyFill = mix(uGroundTint * 1.45, uZenithColor * 0.55 + uFogColor * 0.42, 0.52) * 0.72;

            float nightDarken = step(3.5, uConditionMode);
            float nonPbrFloor = mix(0.52, 0.08, nightDarken);
            if (uRealisticPbr > 0.5) {
                float omt = 1.0 - max(dot(surfN, V), 0.0);
                float dryFres = omt * omt * omt;
                col = col * (skyFill * mix(0.85, 0.95, nightDarken) + directSun * 1.15)
                    + mix(uFogColor, uZenithColor, 0.35) * dryFres * mix(0.16, 0.06, nightDarken)
                    + uSunColor * sunGlint * 0.62;
            } else {
                col = col * (nonPbrFloor + skyFill * mix(0.28, 0.72, nightDarken) + directSun) + uSunColor * sunGlint * 0.55;
            }

            // Under-Car Ground Contact AO (always subtle, deeper when surface detail enabled)
            vec2 rel = xz - uCarPos.xz;
            float fwdD = dot(rel, uCarFwd.xz);
            float sideD = dot(rel, uCarRight.xz);
            if (abs(fwdD) < 3.4 && abs(sideD) < 2.2) {
                float ao = exp(-sideD * sideD * 1.15 - fwdD * fwdD * 0.28);
                col *= (1.0 - ao * mix(0.28, 0.48, uSurfaceDetail));
            }

            // Wet Tarmac Puddles, Raindrop Ripples, Sky & Streetlamp Reflections
            float puddle = 0.0;
            if (uRoadReflection > 0.01) {
                float pN = valueNoise(xz * 0.13) * 0.65 + valueNoise(xz * 0.34) * 0.35;
                puddle = smoothstep(0.32, 0.70, pN);
                float dampRing = smoothstep(0.22, 0.42, pN) * (1.0 - puddle * 0.5);
                col *= mix(1.0, 0.58, uRoadReflection * max(puddle * 0.82, dampRing * 0.48));

                vec2 wetPerturb = macroG.yz * mix(0.16, 0.032, puddle) * nearFade;
                // Animated concentric raindrop splash ripples in puddles during rain/storms
                if (uRainIntensity > 0.02 && camDist < 62.0 && puddle > 0.22) {
                    float rainFade = (1.0 - smoothstep(18.0, 62.0, camDist)) * uRainIntensity * puddle;
                    vec2 dropCell = floor(xz * 1.65);
                    vec2 dropLocal = fract(xz * 1.65) - 0.5;
                    float seed = hash21(dropCell);
                    float phase = fract(uTime * 1.55 + seed);
                    vec2 offset = vec2(seed - 0.5, fract(seed * 17.3) - 0.5) * 0.42;
                    vec2 dVec = dropLocal - offset;
                    float dLen = length(dVec);
                    float ringDist = abs(dLen - phase * 0.46);
                    float ripple = sin(ringDist * 48.0) * exp(-ringDist * 18.0) * (1.0 - phase) * smoothstep(0.95, 0.2, dLen * 2.0);
                    vec2 rDir = dVec / max(dLen, 0.001);
                    wetPerturb += rDir * ripple * 0.32 * rainFade;
                }

                vec3 wetN = normalize(vec3(wetPerturb.x, 1.0, wetPerturb.y));
                vec3 wetRefl = reflect(-V, wetN);

                float omw = 1.0 - max(dot(wetN, V), 0.0);
                float fres = omw * omw * sqrt(max(omw, 0.001));
                float reflWeight = clamp(uRoadReflection * mix(0.28, 0.94, puddle) * mix(0.32, 0.98, fres), 0.0, 0.92);

                vec3 skyRefl = mix(uFogColor * 1.08, uZenithColor * 1.32, smoothstep(0.0, 0.48, max(wetRefl.y, 0.0)));
                // Subtle night/wet distant streetlamp shimmer reflected in puddles
                if (uConditionMode > 3.5 || uConditionMode < 0.5) {
                    float lampPhase = sin(wetRefl.x * 11.0 + xz.x * 0.14) * cos(wetRefl.z * 9.0 + xz.y * 0.14);
                    float lampGlow = smoothstep(0.84, 0.99, lampPhase) * smoothstep(0.02, 0.25, wetRefl.y);
                    skyRefl += vec3(1.0, 0.72, 0.34) * lampGlow * (uConditionMode > 3.5 ? 0.55 : 0.24);
                }
                skyRefl += vec3(0.65, 0.78, 1.0) * uLightningBoost * 0.55;
                col = mix(col, skyRefl, reflWeight * 0.78);

                float rDotL = max(dot(wetRefl, L), 0.0);
                float streakPow = pow(rDotL, mix(24.0, 110.0, puddle));
                float sunStreak = streakPow * uSunIntensity * shadow * uRoadReflection * mix(0.42, 1.75, puddle);
                col += uSunColor * sunStreak;
            }

            // Dynamic Lighting: Dual Red Tail/Brake Ground Glow + Police Strobe (white headlight cone omitted)
            if (uDynLightEnabled > 0.5) {
                float wetBoost = 1.0 + uRoadReflection * mix(0.35, 1.65, puddle);
                float rearEdge = max(uCarRearZ, 1.8) - 0.18;

                if (fwdD < -rearEdge && fwdD > -(rearEdge + 9.5) && uBrakeGlow > 0.05) {
                    float tailDist = max(0.0, -fwdD - rearEdge);
                    float tailLong = exp(-tailDist * 0.56);
                    float tx = max(uCarTailX, 0.45);
                    float dL = sideD + tx;
                    float dR = sideD - tx;
                    float leftPool = exp(-dL * dL * 2.2);
                    float rightPool = exp(-dR * dR * 2.2);
                    float tailAtt = tailLong * max(leftPool + rightPool, exp(-sideD * sideD * 0.75) * 0.65);
                    col += vec3(1.0, 0.11, 0.08) * tailAtt * uBrakeGlow * 0.54 * wetBoost;
                }

                float carDist2 = dot(rel, rel);
                if (carDist2 < 78.0) {
                    float sirenAtt = exp(-carDist2 * 0.11);
                    col += uPatrolColor * sirenAtt * 0.28 * wetBoost;
                }
            }

            float fogScale = (0.0038 + uRainIntensity * 0.0024) * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5 || uRainIntensity > 0.05) {
                float sunMie = max(dot(viewDir, L), 0.0);
                sunMie = sunMie * sunMie * sunMie * sunMie;
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.16),
                    mix(uFogColor, uSunColor, 0.48),
                    sunMie * clamp(uSunIntensity * 0.60, 0.0, 0.85) * (1.0 - uRainIntensity * 0.65)
                );
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale * 0.92, 1.42));
                col = mix(col, aerialFog, clamp(fogFactor, 0.0, 1.0));
            } else {
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale, 1.55));
                col = mix(col, uFogColor, clamp(fogFactor, 0.0, 1.0));
            }

            gl_FragColor = vec4(col, 1.0);
        }
    """

    const val TERRAIN_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec2 aUV;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUV = aUV;
            vShadowCoord = uLightVP * wp;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val TERRAIN_FRAGMENT = """
        precision highp float;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        uniform vec3 uCamPos;
        uniform vec3 uFogColor;
        uniform vec3 uGroundTint;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform float uFogDensity;
        uniform float uShadowMode;
        uniform float uShadowTexel;
        uniform sampler2D uShadowMap;
        uniform float uDynLightEnabled;
        uniform vec3 uCarPos;
        uniform vec3 uCarFwd;
        uniform vec3 uCarRight;
        uniform float uCarRearZ;
        uniform float uCarTailX;
        uniform float uBrakeGlow;
        uniform vec3 uPatrolColor;
        uniform float uWorldStyle;
        uniform vec3 uZenithColor;
        uniform float uRoadReflection;
        uniform float uSurfaceDetail;
        uniform float uVolumetricAtmo;
        uniform float uRealisticPbr;
        uniform float uRainIntensity;
        uniform float uTime;
        uniform float uConditionMode;
        uniform float uLightningBoost;

        float gridLine(vec2 coord, float spacing, float thickness, float distFade) {
            vec2 p = abs(fract(coord / spacing - 0.5) - 0.5) * spacing;
            float d = min(p.x, p.y);
            float aa = max(thickness, distFade);
            return 1.0 - smoothstep(thickness * 0.4, aa, d);
        }

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        vec3 noiseGrad(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            vec2 du = 6.0 * f * (1.0 - f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            float k0 = a;
            float k1 = b - a;
            float k2 = c - a;
            float k4 = a - b - c + d;
            return vec3(
                k0 + k1 * u.x + k2 * u.y + k4 * u.x * u.y,
                du.x * (k1 + k4 * u.y),
                du.y * (k2 + k4 * u.x)
            );
        }

        float sampleDepth(vec2 uv) {
            vec4 p = texture2D(uShadowMap, uv);
            return p.r + p.g / 255.0;
        }

        float computeShadow() {
            if (uShadowMode < 0.5) return 1.0;
            vec3 sc = vShadowCoord.xyz * 0.5 + 0.5;
            if (sc.x <= 0.02 || sc.x >= 0.98 || sc.y <= 0.02 || sc.y >= 0.98 || sc.z >= 0.99) {
                return 1.0;
            }
            float curDepth = sc.z - 0.0046;
            float occ = 0.0;
            if (uShadowMode < 1.5) {
                float d = sampleDepth(sc.xy);
                occ = curDepth > d ? 1.0 : 0.0;
            } else {
                float t = uShadowTexel;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t,  t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t,  t)) ? 0.25 : 0.0;
            }
            float edgeFade = smoothstep(0.02, 0.14, min(min(sc.x, 1.0 - sc.x), min(sc.y, 1.0 - sc.y)));
            return 1.0 - occ * edgeFade * 0.68;
        }

        void main() {
            vec2 xz = vWorldPos.xz;
            float elev = vWorldPos.y;
            float camDist = length(vWorldPos - uCamPos);
            vec3 viewDir = (vWorldPos - uCamPos) / max(camDist, 0.001);
            vec3 V = -viewDir;
            vec3 L = normalize(uSunDir);

            vec3 baseN = normalize(vWorldNormal);
            float nearFade = 1.0 - smoothstep(24.0, 110.0, camDist);
            float detailStrength = mix(0.65, 1.15, uSurfaceDetail);
            vec3 surfN = baseN;
            vec3 macroG = vec3(0.5, 0.0, 0.0);
            float microGrain = 0.0;

            if (nearFade > 0.01) {
                macroG = noiseGrad(xz * 1.15);
                float fine = hash21(floor(xz * 7.5)) - 0.5;
                microGrain = ((macroG.x - 0.5) * 0.065 + fine * 0.045) * nearFade * detailStrength;
                surfN = normalize(baseN + vec3(macroG.y, 0.0, macroG.z) * (0.065 * nearFade));
            }

            // Multi-biome GTA-style elevation + slope strata shading
            float patchNoise = valueNoise(xz * 0.085);
            float rockNoise = valueNoise(xz * 0.24 + vec2(elev * 0.18, elev * 0.12));
            vec3 valleyGrass = (uGroundTint * vec3(0.86, 1.05, 0.84)) * (0.94 + patchNoise * 0.16);
            vec3 midSoil = mix(uGroundTint * vec3(1.06, 0.96, 0.78), vec3(0.32, 0.28, 0.21), 0.32);
            vec3 rockStrata = vec3(0.33, 0.31, 0.28) * (0.82 + rockNoise * 0.36);
            vec3 alpinePeak = vec3(0.46, 0.44, 0.41) * (0.86 + rockNoise * 0.28);

            // Height bands: sunken damp basin -> meadow grass -> warm highland earth -> rocky ridge
            float meadowToSoil = smoothstep(4.5, 16.0, elev + (patchNoise - 0.5) * 4.0);
            float soilToAlpine = smoothstep(18.0, 42.0, elev + (rockNoise - 0.5) * 5.0);
            vec3 col = mix(valleyGrass, midSoil, meadowToSoil);
            col = mix(col, alpinePeak, soilToAlpine);

            // Steep slope granite rock cliff strata
            float cliffFactor = smoothstep(0.88, 0.62, baseN.y);
            float strataBand = 0.88 + 0.20 * sin(elev * 2.1 + rockNoise * 3.0);
            col = mix(col, rockStrata * strataBand, cliffFactor);

            // Valley bottom darker damp silt
            float valleyDepth = smoothstep(-0.8, -8.5, elev);
            col = mix(col, col * vec3(0.76, 0.80, 0.74), valleyDepth * 0.65);
            col *= (1.0 + microGrain * 1.15);

            // Builder 10m grid projection over sculpted hills & valleys
            if (uWorldStyle > 1.5) {
                float distAA10 = 0.06 + camDist * 0.0038;
                float g10 = gridLine(xz, 10.0, 0.065, distAA10) * clamp(1.0 - camDist / 260.0, 0.0, 1.0);
                col = mix(col, col + vec3(0.14, 0.22, 0.26), g10 * 0.46);
            }

            // Directional sunlight & shadow map
            float shadow = computeShadow();
            float sunNdotL = max(dot(surfN, L), 0.0);
            vec3 directSun = (uSunColor * uSunIntensity + vec3(0.55, 0.65, 0.85) * uLightningBoost) * (sunNdotL * 0.88) * shadow;
            vec3 skyFill = mix(uGroundTint * 1.35, uZenithColor * 0.58 + uFogColor * 0.42, 0.52) * 0.72;

            float nightDarken = step(3.5, uConditionMode);
            float nonPbrFloor = mix(0.48, 0.08, nightDarken);
            if (uRealisticPbr > 0.5) {
                float omt = 1.0 - max(dot(surfN, V), 0.0);
                float dryFres = omt * omt * omt;
                col = col * (skyFill * mix(0.82, 0.95, nightDarken) + directSun * 1.18)
                    + mix(uFogColor, uZenithColor, 0.35) * dryFres * mix(0.14, 0.05, nightDarken);
            } else {
                col = col * (nonPbrFloor + skyFill * mix(0.30, 0.72, nightDarken) + directSun);
            }

            // Wet puddles & rain sheen on gentle terrain slopes
            float puddle = 0.0;
            if (uRoadReflection > 0.01 && baseN.y > 0.82) {
                float flatMask = smoothstep(0.82, 0.96, baseN.y);
                float pN = valueNoise(xz * 0.14) * 0.65 + valueNoise(xz * 0.34) * 0.35;
                puddle = smoothstep(0.42, 0.78, pN) * flatMask;
                col *= mix(1.0, 0.64, uRoadReflection * puddle * 0.72);
                vec3 wetRefl = reflect(-V, surfN);
                float omw = 1.0 - max(dot(surfN, V), 0.0);
                float fres = omw * omw;
                vec3 skyRefl = mix(uFogColor * 1.05, uZenithColor * 1.25, smoothstep(0.0, 0.5, max(wetRefl.y, 0.0)));
                col = mix(col, skyRefl, clamp(uRoadReflection * puddle * fres * 0.55, 0.0, 0.72));
            }

            // Dynamic Lighting: Dual Red Tail/Brake Glow + Police Strobe on terrain slopes
            if (uDynLightEnabled > 0.5) {
                vec2 rel = xz - uCarPos.xz;
                float fwdD = dot(rel, uCarFwd.xz);
                float sideD = dot(rel, uCarRight.xz);
                float dy = abs(elev - uCarPos.y);
                if (dy < 4.5) {
                    float wetBoost = 1.0 + uRoadReflection * mix(0.25, 1.1, puddle);
                    float rearEdge = max(uCarRearZ, 1.8) - 0.18;
                    if (fwdD < -rearEdge && fwdD > -(rearEdge + 9.5) && uBrakeGlow > 0.05) {
                        float tailDist = max(0.0, -fwdD - rearEdge);
                        float tailLong = exp(-tailDist * 0.56);
                        float tx = max(uCarTailX, 0.45);
                        float dL = sideD + tx;
                        float dR = sideD - tx;
                        float tailAtt = tailLong * max(exp(-dL * dL * 2.2) + exp(-dR * dR * 2.2), exp(-sideD * sideD * 0.75) * 0.65);
                        col += vec3(1.0, 0.11, 0.08) * tailAtt * uBrakeGlow * 0.50 * wetBoost;
                    }
                    float carDist2 = dot(rel, rel);
                    if (carDist2 < 78.0) {
                        col += uPatrolColor * exp(-carDist2 * 0.11) * 0.25 * wetBoost;
                    }
                }
            }

            float fogScale = (0.0038 + uRainIntensity * 0.0024) * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5 || uRainIntensity > 0.05) {
                float sunMie = max(dot(viewDir, L), 0.0);
                sunMie = sunMie * sunMie * sunMie * sunMie;
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.16),
                    mix(uFogColor, uSunColor, 0.48),
                    sunMie * clamp(uSunIntensity * 0.60, 0.0, 0.85) * (1.0 - uRainIntensity * 0.65)
                );
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale * 0.92, 1.42));
                col = mix(col, aerialFog, clamp(fogFactor, 0.0, 1.0));
            } else {
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale, 1.55));
                col = mix(col, uFogColor, clamp(fogFactor, 0.0, 1.0));
            }

            gl_FragColor = vec4(col, 1.0);
        }
    """

    const val F50_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec2 aUV;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        varying vec3 vLocalPos;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUV = aUV;
            vShadowCoord = uLightVP * wp;
            vLocalPos = aPos;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val F50_FRAGMENT = """
        precision highp float;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        varying vec3 vLocalPos;
        uniform vec3 uCamPos;
        uniform vec4 uBaseColor;
        uniform vec3 uEmissive;
        uniform float uShininess;
        uniform float uSpecStrength;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform float uUseTex;
        uniform vec2 uUvScale;
        uniform sampler2D uTex;
        uniform float uShadowMode;
        uniform float uShadowTexel;
        uniform sampler2D uShadowMap;
        uniform float uDynLightEnabled;
        uniform vec3 uPatrolColor;
        uniform float uIsRoadSurface;
        uniform float uRoadReflection;
        uniform vec3 uZenithColor;
        uniform vec3 uCarPos;
        uniform vec3 uCarFwd;
        uniform vec3 uCarRight;
        uniform float uCarRearZ;
        uniform float uCarTailX;
        uniform float uBrakeGlow;
        uniform float uBrakeMinZ;
        uniform vec3 uBrakeEmissive;
        uniform float uRealisticPbr;
        uniform float uVolumetricAtmo;
        uniform float uSurfaceDetail;
        uniform float uIsCarBody;
        uniform float uRainIntensity;
        uniform float uTime;
        uniform float uConditionMode;
        uniform float uLightningBoost;
        uniform float uIsBuilding;
        uniform float uBuildingNightGlow;
        uniform vec3 uBuildingSeed;

        float roadHash(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float roadNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(roadHash(i), roadHash(i + vec2(1.0, 0.0)), f.x),
                mix(roadHash(i + vec2(0.0, 1.0)), roadHash(i + vec2(1.0, 1.0)), f.x),
                f.y
            );
        }

        vec3 roadNoiseGrad(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            vec2 du = 6.0 * f * (1.0 - f);
            float a = roadHash(i);
            float b = roadHash(i + vec2(1.0, 0.0));
            float c = roadHash(i + vec2(0.0, 1.0));
            float d = roadHash(i + vec2(1.0, 1.0));
            float k1 = b - a;
            float k2 = c - a;
            float k4 = a - b - c + d;
            return vec3(
                a + k1 * u.x + k2 * u.y + k4 * u.x * u.y,
                du.x * (k1 + k4 * u.y),
                du.y * (k2 + k4 * u.x)
            );
        }

        // Forza Horizon style procedural HDR environment reflection varying by time-of-day & weather
        vec3 sampleForzaEnv(vec3 R, float specHint, float rainAmt, float cond) {
            float skyT = smoothstep(-0.02, 0.56, R.y);
            vec3 skyDome = mix(uFogColor * 1.12, uZenithColor * 1.38, skyT);

            // Crisp sunlit horizon glow band (separates dark ground bounce from bright sky)
            float horLine = exp(-abs(R.y) * 15.0);
            vec3 horGlow = mix(uFogColor, uSunColor, 0.42) * horLine * (0.45 + 0.35 * uSunIntensity);

            // Procedural drifting cloud / bright sky ribbons for Day, Sunrise, Sunset, Dusk
            if (R.y > 0.02 && cond < 3.5) {
                vec2 clUV = R.xz / (R.y + 0.32) * 1.35 + vec2(uTime * 0.015, 0.0);
                float cl = roadNoise(clUV);
                float clBand = smoothstep(0.46, 0.78, cl) * smoothstep(0.02, 0.24, R.y);
                vec3 clTint = mix(uFogColor * 1.15, uSunColor * 1.28 + vec3(0.22), 0.58);
                skyDome = mix(skyDome, clTint, clBand * mix(0.55, 0.20, rainAmt * 0.8));
            }

            // Night & Dusk gliding city streetlamp / neon reflections across car curves
            if (cond > 3.5 || cond < 0.5) {
                float nightBias = cond > 3.5 ? 1.0 : 0.38;
                vec2 spCoord = R.xz * 7.5 + uCamPos.xz * 0.09;
                float s1 = smoothstep(0.82, 0.99, sin(spCoord.x + spCoord.y * 0.5));
                float s2 = smoothstep(0.84, 0.99, cos(spCoord.x * 0.6 - spCoord.y * 1.15));
                float bandMask = smoothstep(0.01, 0.22, R.y) * (1.0 - smoothstep(0.32, 0.75, R.y));
                vec3 amberLamp = vec3(1.00, 0.70, 0.30) * s1;
                vec3 coolLed = vec3(0.56, 0.84, 1.00) * s2;
                skyDome += (amberLamp + coolLed) * bandMask * nightBias * 0.95;
            }

            // Ground tarmac bounce below horizon
            vec3 groundRefl = mix(uAmbientGround * 0.72, uFogColor * 0.46, smoothstep(-0.35, -0.02, R.y));
            float horizonSplit = smoothstep(-0.045, 0.045, R.y);
            vec3 env = mix(groundRefl, skyDome, horizonSplit) + horGlow * (1.0 - rainAmt * 0.45);
            env += vec3(0.65, 0.78, 1.0) * uLightningBoost * 0.75;
            return env;
        }

        float sampleDepth(vec2 uv) {
            vec4 p = texture2D(uShadowMap, uv);
            return p.r + p.g / 255.0;
        }

        float computeSelfShadow() {
            if (uShadowMode < 0.5) return 1.0;
            vec3 sc = vShadowCoord.xyz * 0.5 + 0.5;
            if (sc.x <= 0.02 || sc.x >= 0.98 || sc.y <= 0.02 || sc.y >= 0.98 || sc.z >= 0.99) return 1.0;
            float curDepth = sc.z - 0.0085;
            if (uRealisticPbr > 0.5 && uShadowMode > 1.5) {
                float t = uShadowTexel;
                float occ = 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t,  t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t,  t)) ? 0.25 : 0.0;
                return 1.0 - occ * 0.52;
            }
            float d = sampleDepth(sc.xy);
            return curDepth > d ? 0.58 : 1.0;
        }

        void main() {
            vec3 N = normalize(vWorldNormal);
            vec3 L = normalize(uSunDir);
            float camDist = length(uCamPos - vWorldPos);
            vec3 V = (uCamPos - vWorldPos) / max(camDist, 0.001);
            vec3 H = normalize(L + V);

            bool isBld = uIsBuilding > 0.5;
            bool isShowroomGlass = isBld && vUV.x < -0.5 && vUV.x > -2.5;
            bool isNeonAccent = isBld && vUV.x <= -2.5;
            bool isFacadeTex = isBld && vUV.x >= -0.5;

            vec4 texCol = vec4(1.0);
            float isFacadeWindow = 0.0;
            vec3 albedo;
            float alpha = uBaseColor.a;

            if (isShowroomGlass) {
                vec2 bayUV = vec2(vUV.x + 2.0, vUV.y);
                float frameMask = step(0.05, fract(bayUV.x * 3.0)) * step(0.04, fract(bayUV.y * 4.0));
                vec3 glassCol = vec3(0.08, 0.13, 0.21);
                vec3 mullionCol = vec3(0.18, 0.20, 0.24);
                albedo = mix(mullionCol, glassCol, frameMask);
                alpha = 1.0;
            } else if (isNeonAccent) {
                albedo = vec3(0.76, 0.80, 0.86);
                alpha = 1.0;
            } else {
                texCol = uUseTex > 0.5 ? texture2D(uTex, vUV * uUvScale) : vec4(1.0);
                albedo = texCol.rgb * uBaseColor.rgb;
                alpha = isBld ? 1.0 : (texCol.a * uBaseColor.a);
                if (isFacadeTex && (abs(vUV.x) + abs(vUV.y)) > 0.01) {
                    isFacadeWindow = smoothstep(0.10, 0.24, texCol.b - texCol.r);
                }
            }

            float nearFade = 1.0 - smoothstep(16.0, 78.0, camDist);
            vec3 roadG = vec3(0.5, 0.0, 0.0);
            if (uIsRoadSurface > 0.5 && nearFade > 0.01) {
                roadG = roadNoiseGrad(vWorldPos.xz * 2.2);
                float aggStrength = mix(0.065, 0.115, uSurfaceDetail);
                float fine = roadHash(floor(vWorldPos.xz * 12.0)) - 0.5;
                albedo *= (1.0 + ((roadG.x - 0.5) * aggStrength + fine * 0.045) * nearFade);
                N = normalize(vec3(roadG.y * 0.055 * nearFade, 1.0, roadG.z * 0.055 * nearFade));
            }

            // Raindrop water beading shimmer on wet car paint panels
            if (uIsCarBody > 0.5 && uRainIntensity > 0.05 && camDist < 42.0 && uSpecStrength > 0.22) {
                float bead = roadHash(floor(vLocalPos.xz * 48.0 + vec2(0.0, floor(uTime * 3.0) * 0.37)));
                if (bead > 0.88) {
                    N = normalize(N + vec3((bead - 0.93) * 1.4, 0.12, (fract(bead * 31.0) - 0.5) * 0.18) * uRainIntensity);
                }
            }

            float hemi = N.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi);

            float effSpecStrength = uSpecStrength;
            float effShininess = uShininess;
            if (isShowroomGlass || isFacadeWindow > 0.25) {
                effSpecStrength = max(uSpecStrength, 0.62);
                effShininess = max(uShininess, 54.0);
            } else if (isNeonAccent) {
                effSpecStrength = max(uSpecStrength, 0.72);
                effShininess = max(uShininess, 68.0);
            }

            float shadow = computeSelfShadow();
            float NdotL = max(dot(N, L), 0.0);
            float diffKey = NdotL * shadow * uSunIntensity;
            float fillScale = isBld ? clamp(uSunIntensity * 0.70, 0.04, 0.24) : clamp(uSunIntensity * 0.85, 0.08, 0.28);
            float diffFill = max(dot(N, normalize(vec3(-L.x, 0.45, -L.z))), 0.0) * fillScale;

            float spec = pow(max(dot(N, H), 0.0), effShininess) * effSpecStrength * shadow * uSunIntensity;
            float NdotV = max(dot(N, V), 0.0);
            float omv = 1.0 - NdotV;
            float omv2 = omv * omv;
            float fresnel = omv2 * omv * mix(0.28, 0.12, step(3.5, uConditionMode));

            vec3 dynBounce = uDynLightEnabled > 0.5 ? uPatrolColor * max(N.y, 0.0) * 0.14 : vec3(0.0);
            float inRearBrake = step(uBrakeMinZ, vLocalPos.z);
            vec3 rearBrakeGlow = uBrakeEmissive * inRearBrake;
            if (inRearBrake > 0.5 && uBrakeEmissive.r > 0.15) {
                albedo = mix(albedo, vec3(max(albedo.r, 0.85), albedo.g * 0.28, albedo.b * 0.22), clamp(uBrakeEmissive.r * 0.55, 0.0, 0.88));
            }

            // Exclusive Nighttime Building Lights (windows, showroom bays, neon accents & aviation beacons)
            vec3 buildingEmit = vec3(0.0);
            if (isBld && uBuildingNightGlow > 0.5) {
                if (isFacadeWindow > 0.05) {
                    vec2 winGrid = vUV * uUvScale * vec2(2.0, 2.0);
                    vec2 winCell = floor(winGrid);
                    vec2 winF = fract(winGrid);
                    float roomRnd = roadHash(winCell + vec2(uBuildingSeed.x * 0.73, floor(uBuildingSeed.y) * 0.19));
                    float occThresh = vLocalPos.y < 0.22 ? 0.18 : (uBuildingSeed.z > 0.5 ? 0.30 : 0.42);
                    if (roomRnd > occThresh) {
                        float tintPick = fract(roomRnd * 17.3);
                        vec3 roomCol;
                        if (uBuildingSeed.z > 1.5) {
                            roomCol = mix(vec3(0.45, 0.88, 1.00), vec3(0.96, 0.74, 0.42), step(0.62, tintPick));
                        } else if (uBuildingSeed.z > 0.5) {
                            roomCol = mix(vec3(0.82, 0.93, 1.00), vec3(1.00, 0.78, 0.44), step(0.45, tintPick));
                        } else {
                            roomCol = mix(vec3(1.00, 0.76, 0.40), vec3(1.00, 0.60, 0.26), tintPick);
                        }
                        float blindGrad = 0.58 + 0.48 * (1.0 - winF.y);
                        float edgeSoft = smoothstep(0.0, 0.16, winF.x) * smoothstep(1.0, 0.84, winF.x);
                        float lvlBoost = 0.78 + 0.42 * fract(roomRnd * 7.1);
                        buildingEmit += roomCol * (isFacadeWindow * blindGrad * (0.45 + 0.55 * edgeSoft) * lvlBoost * 1.15);
                    }
                } else if (isShowroomGlass) {
                    vec2 bayUV = vec2(vUV.x + 2.0, vUV.y);
                    float mullions = step(0.05, fract(bayUV.x * 3.0)) * step(0.04, fract(bayUV.y * 4.0));
                    float rib = 0.80 + 0.20 * sin(bayUV.y * 28.0);
                    vec3 bayCol = uBuildingSeed.z < 0.5
                        ? vec3(1.00, 0.78, 0.44)
                        : (uBuildingSeed.z > 1.5 ? vec3(0.42, 0.90, 1.00) : vec3(0.94, 0.96, 1.00));
                    buildingEmit += bayCol * (mullions * rib * 1.24);
                } else if (isNeonAccent) {
                    float styleRnd = fract(uBuildingSeed.x * 0.37);
                    vec3 neonCol;
                    if (uBuildingSeed.z > 1.5) {
                        neonCol = mix(vec3(0.10, 0.90, 1.00), vec3(0.90, 0.26, 1.00), step(0.5, styleRnd));
                    } else if (uBuildingSeed.z > 0.5) {
                        neonCol = mix(vec3(0.22, 0.86, 1.00), vec3(1.00, 0.66, 0.20), step(0.5, styleRnd));
                    } else {
                        neonCol = vec3(1.00, 0.78, 0.38);
                    }
                    float pulse = 0.90 + 0.10 * sin(uTime * 2.2 + uBuildingSeed.x);
                    buildingEmit += neonCol * (1.28 * pulse);
                }

                // Rooftop red aviation beacon on tall skyscrapers (>= 26m)
                if (uBuildingSeed.y >= 26.0 && vLocalPos.y > 0.968) {
                    float blink = smoothstep(0.10, 0.90, sin(uTime * 3.1 + uBuildingSeed.x) * 0.5 + 0.5);
                    buildingEmit += vec3(1.00, 0.10, 0.08) * blink * 1.38;
                }
            }

            vec3 lit;
            bool isGlossyCarSurface = (uIsCarBody > 0.5 && effSpecStrength > 0.22);
            if (uRealisticPbr > 0.5 || isGlossyCarSurface) {
                float pbrScale = max(uRealisticPbr, isGlossyCarSurface ? 0.92 : 0.0);
                float wetBoost = isGlossyCarSurface ? (uRainIntensity * 0.24) : 0.0;
                float schlick = mix(0.05 + wetBoost * 0.4, 1.0, omv2 * omv2);
                vec3 R = reflect(-V, N);
                vec3 envRefl = sampleForzaEnv(R, effSpecStrength, uRainIntensity, uConditionMode);

                float envSun = pow(max(dot(R, L), 0.0), mix(24.0, 108.0, clamp(effSpecStrength, 0.0, 1.0)))
                             * 0.65 * uSunIntensity * shadow;
                float clearcoat = pow(max(dot(N, H), 0.0), mix(42.0, 150.0, clamp(effSpecStrength, 0.0, 1.0)))
                                * (0.34 + 0.66 * schlick) * shadow * uSunIntensity * smoothstep(0.10, 0.52, effSpecStrength);

                float baseGloss = isGlossyCarSurface
                    ? (effSpecStrength * 0.64 + 0.12 + wetBoost)
                    : (isBld ? mix(0.04, 0.42, max(isFacadeWindow, isShowroomGlass ? 1.0 : 0.0)) : (effSpecStrength * 0.48 + 0.05));
                float iblWeight = clamp(baseGloss * schlick, 0.0, 0.86);
                if (uIsRoadSurface > 0.5) iblWeight *= 0.30;

                vec3 lightMix = ambient * 0.90 + diffKey * (uSunColor + vec3(0.45, 0.55, 0.78) * uLightningBoost) * 1.06 + diffFill * uAmbientSky + dynBounce;
                vec3 baseDiffuse = albedo * lightMix;
                float blendAmt = isGlossyCarSurface ? mix(0.55, 0.84, schlick) : 0.52 * pbrScale;
                lit = mix(baseDiffuse, envRefl, iblWeight * blendAmt)
                    + uSunColor * (spec * 0.82 + clearcoat * (0.95 + wetBoost) + envSun * effSpecStrength)
                    + uEmissive + rearBrakeGlow + buildingEmit;
            } else {
                lit = albedo * (ambient + diffKey * (uSunColor + vec3(0.45, 0.55, 0.78) * uLightningBoost) + diffFill * uAmbientSky + dynBounce)
                    + uSunColor * spec
                    + mix(uAmbientSky, uSunColor, 0.45) * fresnel
                    + uEmissive + rearBrakeGlow + buildingEmit;
            }

            if (uIsRoadSurface > 0.5) {
                vec2 xz = vWorldPos.xz;
                vec2 rel = xz - uCarPos.xz;
                float fwdD = dot(rel, uCarFwd.xz);
                float sideD = dot(rel, uCarRight.xz);

                if (abs(fwdD) < 3.4 && abs(sideD) < 2.2) {
                    float ao = exp(-sideD * sideD * 1.15 - fwdD * fwdD * 0.28);
                    lit *= (1.0 - ao * mix(0.28, 0.48, uSurfaceDetail));
                }

                if (uRoadReflection > 0.01) {
                    float pN = roadNoise(xz * 0.15) * 0.65 + roadNoise(xz * 0.38) * 0.35;
                    float puddle = smoothstep(0.32, 0.70, pN);
                    float dampRing = smoothstep(0.22, 0.42, pN) * (1.0 - puddle * 0.5);
                    lit *= mix(1.0, 0.58, uRoadReflection * max(puddle * 0.82, dampRing * 0.48));

                    vec2 wetPerturb = roadG.yz * mix(0.16, 0.032, puddle) * nearFade;
                    if (uRainIntensity > 0.02 && camDist < 62.0 && puddle > 0.22) {
                        float rainFade = (1.0 - smoothstep(18.0, 62.0, camDist)) * uRainIntensity * puddle;
                        vec2 dropCell = floor(xz * 1.65);
                        vec2 dropLocal = fract(xz * 1.65) - 0.5;
                        float seed = roadHash(dropCell);
                        float phase = fract(uTime * 1.55 + seed);
                        vec2 offset = vec2(seed - 0.5, fract(seed * 17.3) - 0.5) * 0.42;
                        vec2 dVec = dropLocal - offset;
                        float dLen = length(dVec);
                        float ringDist = abs(dLen - phase * 0.46);
                        float ripple = sin(ringDist * 48.0) * exp(-ringDist * 18.0) * (1.0 - phase) * smoothstep(0.95, 0.2, dLen * 2.0);
                        vec2 rDir = dVec / max(dLen, 0.001);
                        wetPerturb += rDir * ripple * 0.32 * rainFade;
                    }

                    vec3 wetN = normalize(vec3(wetPerturb.x, 1.0, wetPerturb.y));
                    vec3 wetRefl = reflect(-V, wetN);

                    float omw = 1.0 - max(dot(wetN, V), 0.0);
                    float wetFres = omw * omw * sqrt(max(omw, 0.001));
                    float reflW = clamp(uRoadReflection * mix(0.28, 0.94, puddle) * mix(0.32, 0.98, wetFres), 0.0, 0.92);
                    vec3 skyRefl = mix(uFogColor * 1.08, uZenithColor * 1.32, smoothstep(0.0, 0.48, max(wetRefl.y, 0.0)));
                    if (uConditionMode > 3.5 || uConditionMode < 0.5) {
                        float lampPhase = sin(wetRefl.x * 11.0 + xz.x * 0.14) * cos(wetRefl.z * 9.0 + xz.y * 0.14);
                        float lampGlow = smoothstep(0.84, 0.99, lampPhase) * smoothstep(0.02, 0.25, wetRefl.y);
                        skyRefl += vec3(1.0, 0.72, 0.34) * lampGlow * (uConditionMode > 3.5 ? 0.55 : 0.24);
                    }
                    skyRefl += vec3(0.65, 0.78, 1.0) * uLightningBoost * 0.55;
                    lit = mix(lit, skyRefl, reflW * 0.78);

                    float sunStreak = pow(max(dot(wetRefl, L), 0.0), mix(24.0, 110.0, puddle))
                                    * uSunIntensity * shadow * uRoadReflection * mix(0.42, 1.75, puddle);
                    lit += uSunColor * sunStreak;

                    if (uDynLightEnabled > 0.5) {
                        float wetBoost = 1.0 + uRoadReflection * mix(0.35, 1.65, puddle);
                        float rearEdge = max(uCarRearZ, 1.8) - 0.18;
                        if (fwdD < -rearEdge && fwdD > -(rearEdge + 9.5) && uBrakeGlow > 0.05) {
                            float tailDist = max(0.0, -fwdD - rearEdge);
                            float tailLong = exp(-tailDist * 0.56);
                            float tx = max(uCarTailX, 0.45);
                            float dL = sideD + tx;
                            float dR = sideD - tx;
                            float leftPool = exp(-dL * dL * 2.2);
                            float rightPool = exp(-dR * dR * 2.2);
                            float tailAtt = tailLong * max(leftPool + rightPool, exp(-sideD * sideD * 0.75) * 0.65);
                            lit += vec3(1.0, 0.11, 0.08) * tailAtt * uBrakeGlow * 0.52 * wetBoost;
                        }
                        float carDist2 = dot(rel, rel);
                        if (carDist2 < 78.0) {
                            lit += uPatrolColor * exp(-carDist2 * 0.11) * 0.26 * wetBoost;
                        }
                    }
                }
            }

            float fogScale = (0.0038 + uRainIntensity * 0.0024) * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5 || uRainIntensity > 0.05) {
                vec3 viewDir = -V;
                float sunMie = max(dot(viewDir, L), 0.0);
                sunMie = sunMie * sunMie * sunMie * sunMie;
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.16),
                    mix(uFogColor, uSunColor, 0.48),
                    sunMie * clamp(uSunIntensity * 0.60, 0.0, 0.85) * (1.0 - uRainIntensity * 0.65)
                );
                float heightMist = exp(-max(vWorldPos.y, 0.0) * 0.032) * 0.34 + 0.66;
                float fogFactor = (1.0 - exp(-pow(camDist * fogScale * 0.92, 1.42))) * heightMist;
                lit = mix(lit, aerialFog, clamp(fogFactor, 0.0, 1.0));
            } else {
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale, 1.55));
                lit = mix(lit, uFogColor, clamp(fogFactor, 0.0, 1.0));
            }

            gl_FragColor = vec4(lit, alpha);
        }
    """

    const val CAR_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec4 vShadowCoord;
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vShadowCoord = uLightVP * wp;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val CAR_FRAGMENT = """
        precision mediump float;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec4 vShadowCoord;
        uniform vec3 uCamPos;
        uniform vec3 uBaseColor;
        uniform vec3 uEmissive;
        uniform float uShininess;
        uniform float uSpecStrength;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform float uShadowMode;
        uniform float uShadowTexel;
        uniform sampler2D uShadowMap;
        uniform float uDynLightEnabled;
        uniform vec3 uCarPos;
        uniform vec3 uCarFwd;
        uniform vec3 uZenithColor;
        uniform float uRealisticPbr;
        uniform float uVolumetricAtmo;
        uniform float uRainIntensity;
        uniform float uLightningBoost;

        float sampleDepth(vec2 uv) {
            vec4 p = texture2D(uShadowMap, uv);
            return p.r + p.g / 255.0;
        }

        float computeShadow() {
            if (uShadowMode < 0.5) return 1.0;
            vec3 sc = vShadowCoord.xyz * 0.5 + 0.5;
            if (sc.x <= 0.02 || sc.x >= 0.98 || sc.y <= 0.02 || sc.y >= 0.98 || sc.z >= 0.99) return 1.0;
            float curDepth = sc.z - 0.0058;
            if (uShadowMode < 1.5) {
                return curDepth > sampleDepth(sc.xy) ? 0.52 : 1.0;
            }
            float t = uShadowTexel;
            float occ = 0.0;
            occ += curDepth > sampleDepth(sc.xy + vec2(-t, -t)) ? 0.25 : 0.0;
            occ += curDepth > sampleDepth(sc.xy + vec2( t, -t)) ? 0.25 : 0.0;
            occ += curDepth > sampleDepth(sc.xy + vec2(-t,  t)) ? 0.25 : 0.0;
            occ += curDepth > sampleDepth(sc.xy + vec2( t,  t)) ? 0.25 : 0.0;
            return 1.0 - occ * 0.52;
        }

        void main() {
            vec3 N = normalize(vWorldNormal);
            vec3 L = normalize(uSunDir);
            float camDist = length(uCamPos - vWorldPos);
            vec3 V = (uCamPos - vWorldPos) / max(camDist, 0.001);
            vec3 H = normalize(L + V);

            float hemi = N.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi);
            float shadow = computeShadow();
            float diffKey = max(dot(N, L), 0.0) * shadow * uSunIntensity;
            float diffFill = max(dot(N, normalize(vec3(-L.x, 0.35, -L.z))), 0.0) * clamp(uSunIntensity * 0.85, 0.05, 0.25);
            float spec = pow(max(dot(N, H), 0.0), uShininess) * uSpecStrength * shadow * uSunIntensity;
            float NdotV = max(dot(N, V), 0.0);
            float omv = 1.0 - NdotV;
            float fresnel = omv * omv * omv * 0.24;

            vec3 lit;
            if (uRealisticPbr > 0.5 || uSpecStrength > 0.35) {
                float schlick = mix(0.04, 1.0, omv * omv * omv * omv);
                vec3 R = reflect(-V, N);
                vec3 envSky = mix(uFogColor * 1.08, uZenithColor * 1.30, smoothstep(-0.02, 0.55, R.y));
                vec3 envRefl = mix(uAmbientGround * 1.0, envSky, smoothstep(-0.06, 0.06, R.y))
                             + vec3(0.65, 0.78, 1.0) * uLightningBoost * 0.65;
                float iblWeight = clamp((uSpecStrength * 0.45 + 0.05 + uRainIntensity * 0.14) * schlick, 0.0, 0.70);
                vec3 baseLit = uBaseColor * (ambient * 0.92 + diffKey * (uSunColor + vec3(0.45, 0.55, 0.78) * uLightningBoost) * 1.08 + diffFill * uAmbientSky);
                lit = mix(baseLit, envRefl, iblWeight * 0.52)
                    + uSunColor * spec * (0.9 + schlick * 0.5)
                    + uEmissive;
            } else {
                lit = uBaseColor * (ambient + diffKey * uSunColor + diffFill * uAmbientSky)
                    + uSunColor * spec
                    + uAmbientSky * fresnel
                    + uEmissive;
            }

            float fogScale = (0.0038 + uRainIntensity * 0.0024) * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5 || uRainIntensity > 0.05) {
                vec3 viewDir = -V;
                float sunMie = max(dot(viewDir, L), 0.0);
                sunMie = sunMie * sunMie * sunMie * sunMie;
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.14),
                    mix(uFogColor, uSunColor, 0.52),
                    sunMie * clamp(uSunIntensity * 0.65, 0.0, 0.85) * (1.0 - uRainIntensity * 0.65)
                );
                float heightMist = exp(-max(vWorldPos.y, 0.0) * 0.032) * 0.34 + 0.66;
                float fogFactor = (1.0 - exp(-pow(camDist * fogScale * 0.92, 1.42))) * heightMist;
                lit = mix(lit, aerialFog, clamp(fogFactor, 0.0, 1.0));
            } else {
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale, 1.55));
                lit = mix(lit, uFogColor, clamp(fogFactor, 0.0, 1.0));
            }

            gl_FragColor = vec4(lit, 1.0);
        }
    """

    const val SKY_VERTEX = """
        uniform mat4 uMVP;
        attribute vec3 aPos;
        varying vec3 vDir;
        void main() {
            vDir = aPos;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val SKY_FRAGMENT = """
        precision highp float;
        varying vec3 vDir;
        uniform vec3 uSunDir;
        uniform vec3 uHorizonColor;
        uniform vec3 uMidColor;
        uniform vec3 uZenithColor;
        uniform vec3 uSunColor;
        uniform vec3 uCloudColor;
        uniform float uSunIntensity;
        uniform float uCloudDensity;
        uniform float uTime;
        uniform float uOvercast;
        uniform float uLightningBoost;

        float hash2(vec2 p) {
            p = fract(p * vec2(127.1, 311.7));
            p += dot(p, p + 43.27);
            return fract(p.x * p.y);
        }

        float noise2(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash2(i);
            float b = hash2(i + vec2(1.0, 0.0));
            float c = hash2(i + vec2(0.0, 1.0));
            float d = hash2(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float fbmClouds(vec2 p) {
            float v = 0.0;
            float amp = 0.52;
            for (int i = 0; i < 3; i++) {
                v += amp * noise2(p);
                p = p * 2.12 + vec2(13.4, 7.9);
                amp *= 0.48;
            }
            return v;
        }

        void main() {
            vec3 d = normalize(vDir);
            vec3 sun = normalize(uSunDir);
            float h = clamp(d.y, 0.0, 1.0);

            // Smooth 3-stop Rayleigh sky gradient
            vec3 col = mix(uHorizonColor, uMidColor, smoothstep(0.0, 0.24, h));
            col = mix(col, uZenithColor, smoothstep(0.18, 0.82, h));

            float zenithLuma = dot(uZenithColor, vec3(0.299, 0.587, 0.114));
            float isNight = smoothstep(0.055, 0.018, zenithLuma);
            float nightMask = smoothstep(0.14, 0.03, zenithLuma) * (1.0 - uOvercast);

            // Azimuthal horizon & Mie scattering glow (dramatically subdued for nighttime moon)
            float sunDot = max(dot(d, sun), 0.0);
            float horizonBand = exp(-h * 4.5);
            float sunBoost = mix(1.0, 0.28, uOvercast);
            col += uSunColor * pow(sunDot, 2.4) * horizonBand * mix(0.58, 0.06, isNight) * uSunIntensity * sunBoost;

            // Night / twilight starfield (fades out cleanly under storm overcast)
            if (d.y > 0.06 && nightMask > 0.02) {
                vec2 starUV = d.xz / (d.y + 0.28) * 105.0;
                vec2 cell = floor(starUV);
                vec2 cellF = fract(starUV) - 0.5;
                float rnd = hash2(cell);
                if (rnd > 0.964) {
                    float starDist = length(cellF);
                    float twinkle = 0.65 + 0.35 * sin(uTime * 2.6 + rnd * 120.0);
                    float starCore = smoothstep(0.32, 0.03, starDist) * twinkle;
                    float skyVis = smoothstep(0.06, 0.38, d.y);
                    col += vec3(0.84, 0.90, 1.0) * starCore * nightMask * skyVis * 1.05;
                }
            }

            // Drifting cumulus + storm cloud layer
            float effCloud = clamp(uCloudDensity + uOvercast * 0.44, 0.0, 0.96);
            if (d.y > 0.015 && effCloud > 0.02) {
                vec2 cloudUV = d.xz / (d.y + 0.14) * 1.15 + vec2(uTime * (0.012 + uOvercast * 0.024), uTime * 0.005);
                float n = fbmClouds(cloudUV);
                float nTop = fbmClouds(cloudUV + sun.xz * 0.045);
                float cloudMask = smoothstep(0.46 - effCloud * 0.22, 0.78, n);
                float horizonFade = smoothstep(0.015, 0.17, d.y);
                float rimThickness = clamp((n - nTop) * 3.2 + 0.45, 0.0, 1.0);
                float sunRim = pow(sunDot, 5.0) * 0.72 + rimThickness * 0.28;
                vec3 cloudShadow = mix(uZenithColor * 0.62, uMidColor * 0.85, 0.55);
                cloudShadow = mix(cloudShadow, vec3(0.06, 0.08, 0.12), uOvercast * 0.72);
                vec3 cloudLit = uCloudColor * 1.24 + uSunColor * (0.36 * pow(sunDot, 3.0) + 0.14) * sunBoost * mix(1.0, 0.35, isNight);
                cloudLit = mix(cloudLit, vec3(0.14, 0.17, 0.24), uOvercast * 0.68);
                vec3 shadedCloud = mix(cloudShadow, cloudLit, clamp(sunRim, 0.18, 1.0));
                shadedCloud += vec3(0.68, 0.80, 1.0) * (n * uLightningBoost * 1.25);
                col = mix(col, shadedCloud, cloudMask * horizonFade * mix(0.74, 0.94, uOvercast));
            }

            // Radiant Sun / Compact Silver Moon Corona + Disc (attenuated under storm clouds)
            col += uSunColor * pow(sunDot, mix(9.0, 18.0, isNight)) * mix(0.46, 0.045, isNight) * uSunIntensity * sunBoost;
            col += uSunColor * pow(sunDot, mix(84.0, 130.0, isNight)) * mix(0.90, 0.16, isNight) * mix(uSunIntensity, 0.45, isNight) * sunBoost;
            float discIn = mix(0.9982, 0.99948, isNight);
            float discOut = mix(0.9993, 0.99974, isNight);
            float sunDisc = smoothstep(discIn, discOut, dot(d, sun));
            vec3 discCol = mix(uSunColor * 1.65 + vec3(0.55), vec3(0.76, 0.82, 0.94), isNight);
            float discPow = mix(max(uSunIntensity, 0.65), 0.72, isNight);
            col += discCol * sunDisc * discPow * sunBoost;
            col += vec3(0.56, 0.70, 0.98) * uLightningBoost * 0.48;

            // Layered distant mountain/coastal silhouette grounded in horizon mist
            float az = atan(d.z, d.x);
            float ridgeH = 0.015 + 0.010 * sin(az * 5.0 + 0.4) + 0.006 * sin(az * 13.0 - 1.2) + 0.003 * cos(az * 27.0);
            if (d.y > 0.0 && d.y < ridgeH) {
                vec3 ridgeCol = mix(uZenithColor * 0.42, uHorizonColor * 0.62, 0.58);
                col = mix(ridgeCol, uHorizonColor, smoothstep(0.0, ridgeH, d.y) * 0.58);
            }

            gl_FragColor = vec4(col, 1.0);
        }
    """

    const val FX_VERTEX = """
        uniform mat4 uMVP;
        attribute vec3 aPos;
        attribute vec4 aColor;
        varying vec4 vColor;
        void main() {
            vColor = aColor;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val FX_FRAGMENT = """
        precision mediump float;
        varying vec4 vColor;
        void main() {
            gl_FragColor = vColor;
        }
    """

    const val RAIN_VERTEX = """
        uniform mat4 uMVP;
        attribute vec3 aPos;
        attribute vec4 aColor;
        varying vec4 vColor;
        void main() {
            vColor = aColor;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val RAIN_FRAGMENT = """
        precision mediump float;
        varying vec4 vColor;
        void main() {
            gl_FragColor = vColor;
        }
    """

    const val SMOKE_VERTEX = """
        uniform mat4 uMVP;
        attribute vec3 aPos;
        attribute vec4 aColor;
        attribute vec4 aShape;
        varying vec4 vColor;
        varying vec4 vShape;
        void main() {
            vColor = aColor;
            vShape = aShape;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val SMOKE_FRAGMENT = """
        precision mediump float;
        varying vec4 vColor;
        varying vec4 vShape;
        uniform vec3 uSunColor;
        uniform vec3 uAmbientSky;
        uniform vec3 uFogColor;

        float smokeHash(vec2 p) {
            p = fract(p * vec2(127.1, 311.7));
            p += dot(p, p + 34.23);
            return fract(p.x * p.y);
        }

        float smokeNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = smokeHash(i);
            float b = smokeHash(i + vec2(1.0, 0.0));
            float c = smokeHash(i + vec2(0.0, 1.0));
            float d = smokeHash(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        void main() {
            vec2 uv = vShape.xy;
            float seed = vShape.z;
            float age = vShape.w;
            float r = length(uv);
            if (r >= 0.98) discard;

            // Mode < 0: Muzzle flash / explosion radial core glow (no square edges)
            if (seed < 0.0) {
                float core = exp(-r * r * 5.2);
                float rays = 0.72 + 0.28 * sin(atan(uv.y, uv.x) * 6.0 + age * 12.0);
                float alpha = clamp(core * rays * vColor.a, 0.0, 1.0);
                if (alpha < 0.01) discard;
                vec3 hotCol = mix(vColor.rgb, vec3(1.0, 0.98, 0.88), core * 0.65);
                gl_FragColor = vec4(hotCol, alpha);
                return;
            }

            // Volumetric wispy tire smoke, road dust & wet tire water spray
            float s = seed * 19.37;
            vec2 p1 = uv * 2.15 + vec2(s, age * 1.15);
            vec2 p2 = uv * 4.35 + vec2(s * 1.7 + 4.1, -age * 1.65);
            float n = smokeNoise(p1) * 0.64 + smokeNoise(p2) * 0.36;

            float warpedR = r + (n - 0.5) * 0.36 * (0.45 + 0.55 * age);
            float mask = smoothstep(0.96, 0.14, warpedR);
            float wispDensity = mix(0.62, 1.18, n);
            float alpha = clamp(mask * wispDensity * vColor.a, 0.0, 0.85);
            if (alpha < 0.008) discard;

            float shade = smoothstep(-0.75, 0.80, uv.y * 0.85 + (n - 0.45) * 0.65);
            vec3 shadowTint = mix(uAmbientSky * 0.68, uFogColor * 0.78, 0.55) * 0.90;
            vec3 sunLitTint = mix(vColor.rgb, vColor.rgb * 0.75 + uSunColor * 0.32, 0.42);
            vec3 col = mix(shadowTint, sunLitTint, shade);

            gl_FragColor = vec4(col, alpha);
        }
    """

    // Fullscreen post-processing shaders (Bloom + Sun Shafts + Motion Blur + CAS Sharpen + ACES Filmic)
    const val POST_VERTEX = """
        attribute vec2 aPos;
        attribute vec2 aUV;
        varying vec2 vUV;
        void main() {
            vUV = aUV;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """

    const val BLOOM_EXTRACT_FRAGMENT = """
        precision mediump float;
        varying vec2 vUV;
        uniform sampler2D uSceneTex;
        uniform vec2 uTexelSize;

        void main() {
            vec3 c = texture2D(uSceneTex, vUV).rgb;
            c = max(c, texture2D(uSceneTex, vUV + vec2(uTexelSize.x, 0.0)).rgb * 0.5 +
                       texture2D(uSceneTex, vUV - vec2(uTexelSize.x, 0.0)).rgb * 0.5);
            float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
            float soft = clamp((luma - 0.68) / 0.42, 0.0, 1.0);
            gl_FragColor = vec4(c * soft, 1.0);
        }
    """

    const val BLOOM_BLUR_FRAGMENT = """
        precision mediump float;
        varying vec2 vUV;
        uniform sampler2D uTex;
        uniform vec2 uOffset;

        void main() {
            vec3 sum = texture2D(uTex, vUV).rgb * 0.24;
            sum += texture2D(uTex, vUV + uOffset * 1.2).rgb * 0.20;
            sum += texture2D(uTex, vUV - uOffset * 1.2).rgb * 0.20;
            sum += texture2D(uTex, vUV + uOffset * 2.6).rgb * 0.12;
            sum += texture2D(uTex, vUV - uOffset * 2.6).rgb * 0.12;
            sum += texture2D(uTex, vUV + uOffset * 4.2).rgb * 0.06;
            sum += texture2D(uTex, vUV - uOffset * 4.2).rgb * 0.06;
            gl_FragColor = vec4(sum, 1.0);
        }
    """

    const val POST_COMPOSITE_FRAGMENT = """
        precision mediump float;
        varying vec2 vUV;
        uniform sampler2D uSceneTex;
        uniform sampler2D uBloomTex;
        uniform float uBloomEnabled;
        uniform float uBloomStrength;
        uniform float uMotionBlurStrength;
        uniform vec2 uBlurSweep;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uExposure;
        uniform float uVignette;
        uniform vec2 uTexelSize;
        uniform vec2 uSunScreenPos;
        uniform vec3 uSunColor;
        uniform float uSunShafts;
        uniform float uSharpness;
        uniform float uChromatic;
        uniform float uFilmic;

        void main() {
            vec2 radial = vUV - vec2(0.5, 0.54);
            float radLen = length(radial);
            vec3 col;

            if (uMotionBlurStrength > 0.005 || length(uBlurSweep) > 0.0008) {
                float distMask = smoothstep(0.11, 0.58, radLen);
                vec2 vel = radial * (uMotionBlurStrength * 0.095 * distMask)
                         + uBlurSweep * (0.45 + 0.55 * distMask);
                float velLen = length(vel);
                if (velLen > 0.085) {
                    vel *= (0.085 / velLen);
                }

                col = texture2D(uSceneTex, vUV).rgb * 0.24;
                col += texture2D(uSceneTex, clamp(vUV - vel * 0.20, 0.002, 0.998)).rgb * 0.19;
                col += texture2D(uSceneTex, clamp(vUV - vel * 0.42, 0.002, 0.998)).rgb * 0.16;
                col += texture2D(uSceneTex, clamp(vUV - vel * 0.66, 0.002, 0.998)).rgb * 0.13;
                col += texture2D(uSceneTex, clamp(vUV - vel * 0.92, 0.002, 0.998)).rgb * 0.10;
                col += texture2D(uSceneTex, clamp(vUV + vel * 0.18, 0.002, 0.998)).rgb * 0.10;
                col += texture2D(uSceneTex, clamp(vUV + vel * 0.38, 0.002, 0.998)).rgb * 0.08;
            } else {
                col = texture2D(uSceneTex, vUV).rgb;
            }

            if (uSharpness > 0.01 && uMotionBlurStrength < 0.35) {
                vec3 n = texture2D(uSceneTex, clamp(vUV + vec2(0.0, uTexelSize.y), 0.001, 0.999)).rgb;
                vec3 s = texture2D(uSceneTex, clamp(vUV - vec2(0.0, uTexelSize.y), 0.001, 0.999)).rgb;
                vec3 e = texture2D(uSceneTex, clamp(vUV + vec2(uTexelSize.x, 0.0), 0.001, 0.999)).rgb;
                vec3 w = texture2D(uSceneTex, clamp(vUV - vec2(uTexelSize.x, 0.0), 0.001, 0.999)).rgb;
                vec3 highPass = col * 4.0 - (n + s + e + w);
                col = clamp(col + clamp(highPass, vec3(-0.16), vec3(0.16)) * (uSharpness * 0.55), 0.0, 1.0);
            }

            if (uChromatic > 0.01) {
                float edgeMask = smoothstep(0.28, 0.85, radLen);
                vec2 caShift = radial * (0.0022 * uChromatic * edgeMask);
                float rCh = texture2D(uSceneTex, clamp(vUV + caShift, 0.002, 0.998)).r;
                float bCh = texture2D(uSceneTex, clamp(vUV - caShift, 0.002, 0.998)).b;
                col.r = mix(col.r, rCh, 0.72 * edgeMask);
                col.b = mix(col.b, bCh, 0.72 * edgeMask);
            }

            if (uBloomEnabled > 0.5) {
                vec3 bloom = texture2D(uBloomTex, vUV).rgb;
                vec3 anam = (texture2D(uBloomTex, clamp(vUV + vec2(0.036, 0.0), 0.002, 0.998)).rgb
                          +  texture2D(uBloomTex, clamp(vUV - vec2(0.036, 0.0), 0.002, 0.998)).rgb) * 0.22;
                col += bloom * uBloomStrength + anam * (uBloomStrength * 0.35);
            }

            if (uSunShafts > 0.01) {
                vec2 deltaUV = (uSunScreenPos - vUV) * (0.68 / 6.0);
                vec2 scUV = vUV;
                float illum = 1.0;
                vec3 shafts = vec3(0.0);
                for (int i = 0; i < 6; i++) {
                    scUV += deltaUV;
                    vec3 sampleB = texture2D(uBloomTex, clamp(scUV, 0.002, 0.998)).rgb;
                    shafts += sampleB * illum;
                    illum *= 0.82;
                }
                col += shafts * uSunColor * (uSunShafts * 0.14);
            }

            col *= uExposure;
            vec3 aces = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
            col = mix(col, clamp(aces, 0.0, 1.0), mix(0.55, 0.92, uFilmic));

            float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
            col = mix(vec3(luma), col, uSaturation);
            col = (col - 0.5) * uContrast + 0.5;
            col = clamp(col, 0.0, 1.0);

            if (uVignette > 0.005) {
                float d = length(vUV - vec2(0.5));
                col *= 1.0 - smoothstep(0.36, 0.88, d) * uVignette;
            }

            gl_FragColor = vec4(col, 1.0);
        }
    """

    const val SKINNED_SHADOW_VERTEX = """
        uniform mat4 uLightMVP;
        uniform mat4 uBones[22];
        attribute vec3 aPos;
        attribute vec4 aJoints;
        attribute vec4 aWeights;
        varying float vDepth;
        void main() {
            mat4 skin = uBones[int(aJoints.x)] * aWeights.x
                      + uBones[int(aJoints.y)] * aWeights.y
                      + uBones[int(aJoints.z)] * aWeights.z
                      + uBones[int(aJoints.w)] * aWeights.w;
            vec4 pos = uLightMVP * (skin * vec4(aPos, 1.0));
            vDepth = pos.z * 0.5 + 0.5;
            gl_Position = pos;
        }
    """

    const val SKINNED_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        uniform mat4 uBones[22];
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec2 aUV;
        attribute vec4 aJoints;
        attribute vec4 aWeights;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        void main() {
            mat4 skin = uBones[int(aJoints.x)] * aWeights.x
                      + uBones[int(aJoints.y)] * aWeights.y
                      + uBones[int(aJoints.z)] * aWeights.z
                      + uBones[int(aJoints.w)] * aWeights.w;
            vec4 localPos = skin * vec4(aPos, 1.0);
            vec3 localNrm = (skin * vec4(aNormal, 0.0)).xyz;
            vec4 wp = uModel * localPos;
            vWorldPos = wp.xyz;
            vWorldNormal = normalize((uModel * vec4(localNrm, 0.0)).xyz);
            vUV = aUV;
            vShadowCoord = uLightVP * wp;
            gl_Position = uMVP * localPos;
        }
    """

    const val SKINNED_FRAGMENT = """
        precision mediump float;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform float uSunIntensity;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform sampler2D uTex;
        uniform float uShadowMode;
        uniform float uShadowTexel;
        uniform sampler2D uShadowMap;
        uniform float uDynLightEnabled;
        uniform vec3 uCarPos;
        uniform vec3 uCarFwd;
        uniform vec3 uPatrolColor;
        uniform vec3 uZenithColor;
        uniform float uRealisticPbr;
        uniform float uVolumetricAtmo;

        float sampleDepth(vec2 uv) {
            vec4 p = texture2D(uShadowMap, uv);
            return p.r + p.g / 255.0;
        }

        float computeSelfShadow() {
            if (uShadowMode < 0.5) return 1.0;
            vec3 sc = vShadowCoord.xyz * 0.5 + 0.5;
            if (sc.x <= 0.02 || sc.x >= 0.98 || sc.y <= 0.02 || sc.y >= 0.98) return 1.0;
            float curDepth = sc.z - 0.008;
            if (uRealisticPbr > 0.5 && uShadowMode > 1.5) {
                float t = uShadowTexel;
                float occ = 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t, -t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2(-t,  t)) ? 0.25 : 0.0;
                occ += curDepth > sampleDepth(sc.xy + vec2( t,  t)) ? 0.25 : 0.0;
                return 1.0 - occ * 0.45;
            }
            return curDepth > sampleDepth(sc.xy) ? 0.60 : 1.0;
        }

        void main() {
            vec3 N = normalize(vWorldNormal);
            vec3 L = normalize(uSunDir);
            float camDist = length(uCamPos - vWorldPos);
            vec3 V = (uCamPos - vWorldPos) / max(camDist, 0.001);
            vec3 H = normalize(L + V);

            vec4 texCol = texture2D(uTex, vUV);
            if (texCol.a < 0.1) discard;
            vec3 albedo = texCol.rgb;

            float hemi = N.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi);

            float shadow = computeSelfShadow();
            float rawDot = dot(N, L);
            float diffKey = (uRealisticPbr > 0.5 ? max((rawDot + 0.28) / 1.28, 0.0) : max(rawDot, 0.0)) * shadow * uSunIntensity;
            float diffFill = max(dot(N, normalize(vec3(-L.x, 0.45, -L.z))), 0.0) * 0.30;
            float spec = pow(max(dot(N, H), 0.0), 18.0) * 0.14 * shadow * uSunIntensity;
            float omv = 1.0 - max(dot(N, V), 0.0);
            float rim = omv * omv * omv * mix(0.18, 0.30, uRealisticPbr);

            vec3 patrolLit = vec3(0.0);
            if (uDynLightEnabled > 0.5) {
                vec3 toObj = vWorldPos - uCarPos;
                float d = length(toObj);
                if (d < 26.0) {
                    patrolLit = uPatrolColor * exp(-d * 0.25) * 0.20;
                }
            }

            vec3 lit = albedo * (ambient + diffKey * uSunColor + diffFill * uAmbientSky + patrolLit)
                     + uSunColor * spec
                     + mix(uAmbientSky, uSunColor, 0.45) * rim;

            float fogScale = 0.0038 * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5) {
                vec3 viewDir = -V;
                float sunMie = max(dot(viewDir, L), 0.0);
                sunMie = sunMie * sunMie * sunMie * sunMie;
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.14),
                    mix(uFogColor, uSunColor, 0.52),
                    sunMie * clamp(uSunIntensity * 0.65, 0.0, 0.85)
                );
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale * 0.92, 1.42));
                lit = mix(lit, aerialFog, clamp(fogFactor, 0.0, 1.0));
            } else {
                float fogFactor = 1.0 - exp(-pow(camDist * fogScale, 1.55));
                lit = mix(lit, uFogColor, clamp(fogFactor, 0.0, 1.0));
            }

            gl_FragColor = vec4(lit, 1.0);
        }
    """
}
