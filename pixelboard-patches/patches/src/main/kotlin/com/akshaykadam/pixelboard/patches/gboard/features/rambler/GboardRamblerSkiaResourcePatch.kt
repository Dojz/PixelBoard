package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.shared.resourcePatch

/** Native payload for the API 29-32 shader adapter; the extension carrier merges DEX only. */
internal val gboardRamblerSkiaResourcePatch = resourcePatch(
    description = "Bundle the ARM64 Skia runtime for original Rambler shader execution.",
) {
    execute {
        check(get("lib/arm64-v8a").isDirectory) { "Original Rambler shader compatibility requires the ARM64 Gboard APK" }
        val path = "lib/arm64-v8a/libskiko-android-arm64.so"
        val source = object {}.javaClass.classLoader
            .getResourceAsStream("rambler-skia/arm64-v8a/libskiko-android-arm64.so")
            ?: error("Missing bundled Rambler Skia native runtime")
        source.use { input ->
            val destination = get(path)
            check(!destination.exists()) { "Refusing to overwrite existing native library: $path" }
            destination.parentFile.mkdirs()
            destination.outputStream().use { output -> input.copyTo(output) }
        }
    }
}

