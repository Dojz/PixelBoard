package com.akshaykadam.pixelboard.extension.rambler

import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader

/** Java entry points for Skiko APIs whose Matrix33 value-class parameters are JVM-mangled. */
object GboardSkiaInterop {
    @JvmStatic fun makeShader(builder: RuntimeShaderBuilder, m: FloatArray?): Shader =
        builder.makeShader(m?.let {
            require(it.size == 9)
            Matrix33(it[0],it[1],it[2],it[3],it[4],it[5],it[6],it[7],it[8])
        })
    @JvmStatic fun imageShader(image: Image, linear: Boolean): Shader =
        image.makeShader(sampling = if (linear) SamplingMode.LINEAR else SamplingMode.DEFAULT)
}

