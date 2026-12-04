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
        uniform float uBrakeGlow;
        uniform vec3 uPatrolColor;
        uniform float uWorldStyle;
        uniform vec3 uZenithColor;
        uniform float uRoadReflection;
        uniform float uSurfaceDetail;
        uniform float uVolumetricAtmo;
        uniform float uRealisticPbr;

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
            return 1.0 - occ * edgeFade * 0.66;
        }

        void main() {
            vec2 xz = vWorldPos.xz;
            float camDist = length(vWorldPos - uCamPos);
            vec3 viewDir = (vWorldPos - uCamPos) / max(camDist, 0.001);
            vec3 V = -viewDir;
            vec3 L = normalize(uSunDir);

            float grain = hash21(floor(xz * 4.0)) * 0.026;
            vec3 baseColor = uGroundTint + vec3(grain);

            // Settings-only AAA Asphalt / Ground Micro-Detail & Relief
            float microGrain = 0.0;
            vec3 surfN = vec3(0.0, 1.0, 0.0);
            if (uSurfaceDetail > 0.5) {
                float nearFade = 1.0 - smoothstep(18.0, 85.0, camDist);
                float coarse = valueNoise(xz * 1.35) - 0.5;
                float fine = valueNoise(xz * 8.5) - 0.5;
                microGrain = (coarse * 0.045 + fine * 0.032) * nearFade;
                baseColor *= (1.0 + microGrain * 1.6);
                surfN = normalize(vec3(coarse * 0.07 * nearFade, 1.0, fine * 0.07 * nearFade));
            }

            float distAA2 = 0.03 + camDist * 0.0022;
            float distAA10 = 0.06 + camDist * 0.0035;
            float distAA50 = 0.14 + camDist * 0.0055;

            vec3 col = baseColor;
            if (uWorldStyle < 0.5) {
                float g2 = gridLine(xz, 2.0, 0.032, distAA2) * clamp(1.0 - camDist / 75.0, 0.0, 1.0);
                float g10 = gridLine(xz, 10.0, 0.065, distAA10) * clamp(1.0 - camDist / 190.0, 0.0, 1.0);
                float g50 = gridLine(xz, 50.0, 0.15, distAA50) * clamp(1.0 - camDist / 420.0, 0.0, 1.0);

                col = mix(col, uGroundTint + vec3(0.06, 0.07, 0.09), g2 * 0.45);
                col = mix(col, uGroundTint + vec3(0.14, 0.17, 0.22), g10 * 0.65);
                col = mix(col, vec3(0.95, 0.45, 0.18), g50 * 0.50);

                float rOrigin = length(xz);
                float ring = 1.0 - smoothstep(0.06, 0.18, abs(rOrigin - 8.0));
                col = mix(col, vec3(0.05, 0.78, 0.90), ring * 0.42 * clamp(1.0 - camDist / 160.0, 0.0, 1.0));
            } else {
                float patch = hash21(floor(xz * 0.18)) * 0.022;
                col = (uGroundTint * vec3(0.88, 1.02, 0.88)) + vec3(grain + patch + microGrain * 0.5);
                if (uWorldStyle > 1.5) {
                    float g10 = gridLine(xz, 10.0, 0.055, distAA10) * clamp(1.0 - camDist / 210.0, 0.0, 1.0);
                    col = mix(col, uGroundTint + vec3(0.12, 0.18, 0.22), g10 * 0.42);
                }
            }

            // Directional sunlight & real shadow map
            float shadow = computeShadow();
            float sunNdotL = max(dot(surfN, L), 0.0);
            vec3 directSun = uSunColor * (sunNdotL * 0.78 * uSunIntensity) * shadow;
            vec3 refl = reflect(-V, surfN);
            float sunGlint = pow(max(dot(refl, L), 0.0), mix(26.0, 42.0, uRealisticPbr))
                           * mix(0.32, 0.56, uRealisticPbr) * uSunIntensity * shadow;
            vec3 skyFill = mix(uGroundTint * 1.4, uZenithColor * 0.55 + uFogColor * 0.35, 0.5) * 0.68;

            if (uRealisticPbr > 0.5) {
                float dryFres = pow(1.0 - max(dot(surfN, V), 0.0), 3.6);
                col = col * (skyFill * 0.85 + directSun * 1.15)
                    + mix(uFogColor, uZenithColor, 0.35) * dryFres * 0.16
                    + uSunColor * sunGlint * 0.62;
            } else {
                col = col * (0.55 + directSun) + uSunColor * sunGlint * 0.55;
            }

            // Enhanced Graphics: Under-Car Ground Contact AO (plants car chassis onto tarmac)
            vec2 rel = xz - uCarPos.xz;
            float fwdD = dot(rel, uCarFwd.xz);
            float sideD = dot(rel, uCarRight.xz);
            if (uSurfaceDetail > 0.5 && abs(fwdD) < 3.4 && abs(sideD) < 2.2) {
                float ao = exp(-sideD * sideD * 1.15 - fwdD * fwdD * 0.28);
                col *= (1.0 - ao * 0.46);
            }

            // Enhanced Graphics: Wet-tarmac puddles, capillary edge darkening, sky Fresnel & solar specular streaks
            float puddle = 0.0;
            if (uRoadReflection > 0.01) {
                float pN = valueNoise(xz * 0.13) * 0.65 + valueNoise(xz * 0.37) * 0.35;
                puddle = smoothstep(0.36, 0.72, pN);
                float dampRing = smoothstep(0.26, 0.44, pN) * (1.0 - puddle * 0.5);
                col *= mix(1.0, 0.64, uRoadReflection * max(puddle * 0.78, dampRing * 0.45));

                float nx = valueNoise(xz * 1.55 + vec2(0.08, 0.0)) - valueNoise(xz * 1.55 - vec2(0.08, 0.0));
                float nz = valueNoise(xz * 1.55 + vec2(0.0, 0.08)) - valueNoise(xz * 1.55 - vec2(0.0, 0.08));
                float rippleAmt = mix(0.24, 0.045, puddle);
                vec3 wetN = normalize(vec3(nx * rippleAmt, 1.0, nz * rippleAmt));
                vec3 wetRefl = reflect(-V, wetN);

                float fres = pow(1.0 - max(dot(wetN, V), 0.0), 2.35);
                float reflWeight = clamp(uRoadReflection * mix(0.24, 0.90, puddle) * mix(0.28, 0.96, fres), 0.0, 0.90);
                vec3 skyRefl = mix(uFogColor * 1.08, uZenithColor * 1.32, smoothstep(0.0, 0.50, max(wetRefl.y, 0.0)));
                col = mix(col, skyRefl, reflWeight * 0.76);

                float sunStreak = pow(max(dot(wetRefl, L), 0.0), mix(26.0, 128.0, puddle))
                                * uSunIntensity * shadow * uRoadReflection * mix(0.45, 1.75, puddle);
                col += uSunColor * sunStreak;
            }

            // Dynamic Lighting: Dual Ferrari Headlights + Brake Tail Glow + Police Strobe
            if (uDynLightEnabled > 0.5) {
                float wetBoost = 1.0 + uRoadReflection * mix(0.35, 1.55, puddle);

                if (fwdD > 1.3 && fwdD < 34.0) {
                    float beamRange = 1.0 - smoothstep(4.0, 34.0, fwdD);
                    float beamWidth = 0.72 + fwdD * 0.24;
                    float leftBeam = exp(-pow((sideD + 0.66) / beamWidth, 2.0) * 2.4);
                    float rightBeam = exp(-pow((sideD - 0.66) / beamWidth, 2.0) * 2.4);
                    float headPool = (leftBeam + rightBeam) * beamRange;
                    col += vec3(0.86, 0.91, 1.0) * headPool * 0.48 * wetBoost;
                }

                if (fwdD < -1.2 && fwdD > -11.0 && uBrakeGlow > 0.05) {
                    float tailDist = max(0.0, -fwdD - 1.4);
                    float tailAtt = exp(-tailDist * 0.52) * exp(-sideD * sideD * 0.85);
                    col += vec3(1.0, 0.14, 0.10) * tailAtt * uBrakeGlow * 0.54 * wetBoost;
                }

                float carDist2 = dot(rel, rel);
                if (carDist2 < 78.0) {
                    float sirenAtt = exp(-carDist2 * 0.11);
                    col += uPatrolColor * sirenAtt * 0.26 * wetBoost;
                }
            }

            float fogScale = 0.0038 * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5) {
                float sunMie = pow(max(dot(viewDir, L), 0.0), 5.0);
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.14),
                    mix(uFogColor, uSunColor, 0.52),
                    sunMie * clamp(uSunIntensity * 0.65, 0.0, 0.85)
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
        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUV = aUV;
            vShadowCoord = uLightVP * wp;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val F50_FRAGMENT = """
        precision highp float;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying vec2 vUV;
        varying vec4 vShadowCoord;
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
        uniform float uBrakeGlow;
        uniform float uRealisticPbr;
        uniform float uVolumetricAtmo;
        uniform float uSurfaceDetail;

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

            vec4 texCol = uUseTex > 0.5 ? texture2D(uTex, vUV * uUvScale) : vec4(1.0);
            vec3 albedo = texCol.rgb * uBaseColor.rgb;
            float alpha = texCol.a * uBaseColor.a;

            if (uIsRoadSurface > 0.5 && uSurfaceDetail > 0.5) {
                float nearFade = 1.0 - smoothstep(16.0, 75.0, camDist);
                float agg = (roadNoise(vWorldPos.xz * 7.5) - 0.5) * 0.095 * nearFade;
                albedo *= (1.0 + agg);
            }

            float hemi = N.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi);

            float shadow = computeSelfShadow();
            float NdotL = max(dot(N, L), 0.0);
            float diffKey = NdotL * shadow * uSunIntensity;
            float diffFill = max(dot(N, normalize(vec3(-L.x, 0.45, -L.z))), 0.0) * 0.28;

            float spec = pow(max(dot(N, H), 0.0), uShininess) * uSpecStrength * shadow * uSunIntensity;
            float NdotV = max(dot(N, V), 0.0);
            float fresnel = pow(1.0 - NdotV, 3.4) * 0.34;

            vec3 dynBounce = uDynLightEnabled > 0.5 ? uPatrolColor * max(N.y, 0.0) * 0.14 : vec3(0.0);

            vec3 lit;
            if (uRealisticPbr > 0.5) {
                float schlick = mix(0.04, 1.0, pow(1.0 - NdotV, 4.2));
                vec3 R = reflect(-V, N);
                vec3 envSky = mix(uFogColor * 1.05, uZenithColor * 1.25, smoothstep(-0.02, 0.58, R.y));
                vec3 envRefl = mix(uAmbientGround * 1.15, envSky, smoothstep(-0.18, 0.06, R.y));
                float envSun = pow(max(dot(R, L), 0.0), mix(18.0, 96.0, clamp(uSpecStrength, 0.0, 1.0)))
                             * 0.58 * uSunIntensity * shadow;
                float clearcoat = pow(max(dot(N, H), 0.0), mix(36.0, 140.0, clamp(uSpecStrength, 0.0, 1.0)))
                                * (0.28 + 0.72 * schlick) * shadow * uSunIntensity * smoothstep(0.10, 0.55, uSpecStrength);
                float iblWeight = clamp((uSpecStrength * 0.52 + 0.06) * schlick, 0.0, 0.78);
                if (uIsRoadSurface > 0.5) iblWeight *= 0.35;

                vec3 baseDiffuse = albedo * (ambient * 0.92 + diffKey * uSunColor * 1.08 + diffFill * uAmbientSky + dynBounce);
                lit = mix(baseDiffuse, envRefl, iblWeight * 0.55)
                    + uSunColor * (spec * 0.85 + clearcoat * 0.95 + envSun * uSpecStrength)
                    + uEmissive;
            } else {
                lit = albedo * (ambient + diffKey * uSunColor + diffFill * uAmbientSky + dynBounce)
                    + uSunColor * spec
                    + mix(uAmbientSky, uSunColor, 0.45) * fresnel
                    + uEmissive;
            }

            if (uIsRoadSurface > 0.5) {
                vec2 xz = vWorldPos.xz;
                vec2 rel = xz - uCarPos.xz;
                float fwdD = dot(rel, uCarFwd.xz);
                float sideD = dot(rel, uCarRight.xz);

                if (uSurfaceDetail > 0.5 && abs(fwdD) < 3.4 && abs(sideD) < 2.2) {
                    float ao = exp(-sideD * sideD * 1.15 - fwdD * fwdD * 0.28);
                    lit *= (1.0 - ao * 0.48);
                }

                if (uRoadReflection > 0.01) {
                    float pN = roadNoise(xz * 0.15) * 0.65 + roadNoise(xz * 0.42) * 0.35;
                    float puddle = smoothstep(0.35, 0.72, pN);
                    float dampRing = smoothstep(0.25, 0.42, pN) * (1.0 - puddle * 0.5);
                    lit *= mix(1.0, 0.64, uRoadReflection * max(puddle * 0.78, dampRing * 0.45));

                    float nx = roadNoise(xz * 1.55 + vec2(0.08, 0.0)) - roadNoise(xz * 1.55 - vec2(0.08, 0.0));
                    float nz = roadNoise(xz * 1.55 + vec2(0.0, 0.08)) - roadNoise(xz * 1.55 - vec2(0.0, 0.08));
                    float rippleAmt = mix(0.24, 0.045, puddle);
                    vec3 wetN = normalize(vec3(nx * rippleAmt, 1.0, nz * rippleAmt));
                    vec3 wetRefl = reflect(-V, wetN);

                    float wetFres = pow(1.0 - max(dot(wetN, V), 0.0), 2.35);
                    float reflW = clamp(uRoadReflection * mix(0.24, 0.90, puddle) * mix(0.28, 0.96, wetFres), 0.0, 0.90);
                    vec3 skyRefl = mix(uFogColor * 1.08, uZenithColor * 1.32, smoothstep(0.0, 0.50, max(wetRefl.y, 0.0)));
                    lit = mix(lit, skyRefl, reflW * 0.76);

                    float sunStreak = pow(max(dot(wetRefl, L), 0.0), mix(26.0, 128.0, puddle))
                                    * uSunIntensity * shadow * uRoadReflection * mix(0.45, 1.75, puddle);
                    lit += uSunColor * sunStreak;

                    if (uDynLightEnabled > 0.5) {
                        float wetBoost = 1.0 + uRoadReflection * mix(0.35, 1.55, puddle);
                        if (fwdD > 1.3 && fwdD < 34.0) {
                            float beamRange = 1.0 - smoothstep(4.0, 34.0, fwdD);
                            float beamWidth = 0.72 + fwdD * 0.24;
                            float leftBeam = exp(-pow((sideD + 0.66) / beamWidth, 2.0) * 2.4);
                            float rightBeam = exp(-pow((sideD - 0.66) / beamWidth, 2.0) * 2.4);
                            lit += vec3(0.86, 0.91, 1.0) * (leftBeam + rightBeam) * beamRange * 0.46 * wetBoost;
                        }
                        if (fwdD < -1.2 && fwdD > -11.0 && uBrakeGlow > 0.05) {
                            float tailDist = max(0.0, -fwdD - 1.4);
                            float tailAtt = exp(-tailDist * 0.52) * exp(-sideD * sideD * 0.85);
                            lit += vec3(1.0, 0.14, 0.10) * tailAtt * uBrakeGlow * 0.50 * wetBoost;
                        }
                        float carDist2 = dot(rel, rel);
                        if (carDist2 < 78.0) {
                            lit += uPatrolColor * exp(-carDist2 * 0.11) * 0.24 * wetBoost;
                        }
                    }
                }
            }

            float fogScale = 0.0038 * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5) {
                vec3 viewDir = -V;
                float sunMie = pow(max(dot(viewDir, L), 0.0), 5.0);
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.14),
                    mix(uFogColor, uSunColor, 0.52),
                    sunMie * clamp(uSunIntensity * 0.65, 0.0, 0.85)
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
            float diffFill = max(dot(N, normalize(vec3(-L.x, 0.35, -L.z))), 0.0) * 0.25;
            float spec = pow(max(dot(N, H), 0.0), uShininess) * uSpecStrength * shadow * uSunIntensity;
            float NdotV = max(dot(N, V), 0.0);
            float fresnel = pow(1.0 - NdotV, 3.2) * 0.22;

            vec3 headLit = vec3(0.0);
            if (uDynLightEnabled > 0.5) {
                vec3 toObj = vWorldPos - uCarPos;
                float d = length(toObj);
                if (d < 28.0) {
                    float align = max(dot(normalize(toObj), uCarFwd), 0.0);
                    float cone = pow(align, 5.0) * (1.0 - smoothstep(4.0, 28.0, d));
                    headLit = vec3(0.90, 0.94, 1.0) * cone * 0.65;
                }
            }

            vec3 lit;
            if (uRealisticPbr > 0.5) {
                float schlick = mix(0.04, 1.0, pow(1.0 - NdotV, 4.0));
                vec3 R = reflect(-V, N);
                vec3 envSky = mix(uFogColor * 1.05, uZenithColor * 1.25, smoothstep(-0.02, 0.55, R.y));
                vec3 envRefl = mix(uAmbientGround * 1.1, envSky, smoothstep(-0.15, 0.05, R.y));
                float iblWeight = clamp((uSpecStrength * 0.45 + 0.05) * schlick, 0.0, 0.68);
                vec3 baseLit = uBaseColor * (ambient * 0.92 + diffKey * uSunColor * 1.08 + diffFill * uAmbientSky + headLit);
                lit = mix(baseLit, envRefl, iblWeight * 0.48)
                    + uSunColor * spec * (0.9 + schlick * 0.5)
                    + uEmissive;
            } else {
                lit = uBaseColor * (ambient + diffKey * uSunColor + diffFill * uAmbientSky + headLit)
                    + uSunColor * spec
                    + uAmbientSky * fresnel
                    + uEmissive;
            }

            float fogScale = 0.0038 * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5) {
                vec3 viewDir = -V;
                float sunMie = pow(max(dot(viewDir, L), 0.0), 5.0);
                vec3 aerialFog = mix(
                    mix(uFogColor, uZenithColor * 0.95, 0.14),
                    mix(uFogColor, uSunColor, 0.52),
                    sunMie * clamp(uSunIntensity * 0.65, 0.0, 0.85)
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

        float hash2(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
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

            // Base vertical atmospheric sky gradient (preserves iconic Dusk & enriches all timelines)
            vec3 col = mix(uHorizonColor, uMidColor, smoothstep(0.0, 0.24, h));
            col = mix(col, uZenithColor, smoothstep(0.18, 0.84, h));

            // Azimuthal horizon glow toward the sun (Rayleigh/Mie atmospheric scattering)
            float sunDot = max(dot(d, sun), 0.0);
            float horizonBand = exp(-h * 5.0);
            col += uSunColor * pow(sunDot, 2.8) * horizonBand * 0.52 * uSunIntensity;

            // Crisp Starfield for NIGHT & subtle high-zenith twilight stars on dark skies
            float zenithLuma = dot(uZenithColor, vec3(0.299, 0.587, 0.114));
            float nightMask = smoothstep(0.17, 0.04, zenithLuma);
            if (d.y > 0.06 && nightMask > 0.02) {
                vec2 starUV = d.xz / (d.y + 0.28) * 105.0;
                vec2 cell = floor(starUV);
                vec2 cellF = fract(starUV) - 0.5;
                float rnd = hash2(cell);
                if (rnd > 0.968) {
                    float starDist = length(cellF);
                    float twinkle = 0.65 + 0.35 * sin(uTime * 2.6 + rnd * 120.0);
                    float starCore = smoothstep(0.32, 0.03, starDist) * twinkle;
                    float skyVis = smoothstep(0.06, 0.38, d.y);
                    col += vec3(0.84, 0.90, 1.0) * starCore * nightMask * skyVis * 0.95;
                }
            }

            // Volumetric-shaded drifting cumulus clouds with silver/golden sunward rim
            if (d.y > 0.015 && uCloudDensity > 0.02) {
                vec2 cloudUV = d.xz / (d.y + 0.14) * 1.15 + vec2(uTime * 0.012, uTime * 0.005);
                float n = fbmClouds(cloudUV);
                float nTop = fbmClouds(cloudUV + sun.xz * 0.045);
                float cloudMask = smoothstep(0.45 - uCloudDensity * 0.17, 0.78, n);
                float horizonFade = smoothstep(0.015, 0.17, d.y);
                float rimThickness = clamp((n - nTop) * 3.2 + 0.45, 0.0, 1.0);
                float sunRim = pow(sunDot, 5.0) * 0.72 + rimThickness * 0.28;
                vec3 cloudShadow = mix(uZenithColor * 0.65, uMidColor * 0.85, 0.55);
                vec3 cloudLit = uCloudColor * 1.22 + uSunColor * (0.34 * pow(sunDot, 3.0) + 0.12);
                vec3 shadedCloud = mix(cloudShadow, cloudLit, clamp(sunRim, 0.18, 1.0));
                col = mix(col, shadedCloud, cloudMask * horizonFade * 0.74);
            }

            // Radiant Sun / Moon Corona + Crisp Disc
            col += uSunColor * pow(sunDot, 10.0) * 0.42 * uSunIntensity;
            col += uSunColor * pow(sunDot, 92.0) * 0.88 * uSunIntensity;
            float sunDisc = smoothstep(0.9983, 0.9993, dot(d, sun));
            col += (uSunColor * 1.65 + vec3(0.5)) * sunDisc * max(uSunIntensity, 0.65);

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

            // Contrast-Adaptive Optical Sharpening (when enabled in Settings & not blurred out)
            if (uSharpness > 0.01 && uMotionBlurStrength < 0.35) {
                vec3 n = texture2D(uSceneTex, clamp(vUV + vec2(0.0, uTexelSize.y), 0.001, 0.999)).rgb;
                vec3 s = texture2D(uSceneTex, clamp(vUV - vec2(0.0, uTexelSize.y), 0.001, 0.999)).rgb;
                vec3 e = texture2D(uSceneTex, clamp(vUV + vec2(uTexelSize.x, 0.0), 0.001, 0.999)).rgb;
                vec3 w = texture2D(uSceneTex, clamp(vUV - vec2(uTexelSize.x, 0.0), 0.001, 0.999)).rgb;
                vec3 highPass = col * 4.0 - (n + s + e + w);
                col = clamp(col + clamp(highPass, vec3(-0.16), vec3(0.16)) * (uSharpness * 0.55), 0.0, 1.0);
            }

            // Subtle Camera Lens Chromatic Aberration near screen edges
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
                // Subtle horizontal anamorphic headlight/sun flare streak
                vec3 anam = (texture2D(uBloomTex, clamp(vUV + vec2(0.036, 0.0), 0.002, 0.998)).rgb
                          +  texture2D(uBloomTex, clamp(vUV - vec2(0.036, 0.0), 0.002, 0.998)).rgb) * 0.22;
                col += bloom * uBloomStrength + anam * (uBloomStrength * 0.35);
            }

            // Volumetric Screen-Space Sun Shafts / God Rays (reuses quarter-res bloom FBO)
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

            // Exposure & ACES Narkowicz Filmic Tone Mapping
            col *= uExposure;
            vec3 aces = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
            col = mix(col, clamp(aces, 0.0, 1.0), mix(0.55, 0.92, uFilmic));

            // Enhanced Graphics Color Grading (Saturation & Contrast)
            float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
            col = mix(vec3(luma), col, uSaturation);
            col = (col - 0.5) * uContrast + 0.5;
            col = clamp(col, 0.0, 1.0);

            // Optional Cinematic Vignette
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
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * mix(0.18, 0.30, uRealisticPbr);

            vec3 headLit = vec3(0.0);
            if (uDynLightEnabled > 0.5) {
                vec3 toObj = vWorldPos - uCarPos;
                float d = length(toObj);
                if (d < 26.0) {
                    float align = max(dot(normalize(toObj), uCarFwd), 0.0);
                    float cone = pow(align, 4.5) * (1.0 - smoothstep(3.0, 26.0, d));
                    headLit = vec3(0.90, 0.94, 1.0) * cone * 0.65 + uPatrolColor * exp(-d * 0.25) * 0.20;
                }
            }

            vec3 lit = albedo * (ambient + diffKey * uSunColor + diffFill * uAmbientSky + headLit)
                     + uSunColor * spec
                     + mix(uAmbientSky, uSunColor, 0.45) * rim;

            float fogScale = 0.0038 * max(uFogDensity, 0.05);
            if (uVolumetricAtmo > 0.5) {
                vec3 viewDir = -V;
                float sunMie = pow(max(dot(viewDir, L), 0.0), 5.0);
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
