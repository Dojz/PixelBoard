package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

/** Only 18.8.3 has been audited. Other base versions retain their existing behavior. */
internal val gboardLegacyGlowPatch = bytecodePatch(
    description = "Render the stock primary Rambler glow equations on Android 10-12 (Gboard 18.8.3).",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)
    execute {
        val owner = "Lfmo;"
        // Use a version-specific signature as a guard against obfuscated-name collisions.
        if (findMutableMethodOrNull(GboardMethodTarget(owner, "O",
                listOf("Lfmg;", "Landroid/view/View;", "Landroid/view/View;"), "V")) == null) {
            return@execute
        }
        val type = mutableClassDefBy(owner)
        val hooks = listOf(
            Triple("o", RuntimeCallId.LEGACY_GLOW_START, true),
            Triple("g", RuntimeCallId.LEGACY_GLOW_PROCESSING, false),
            Triple("c", RuntimeCallId.LEGACY_GLOW_STOP, false),
            Triple("d", RuntimeCallId.LEGACY_GLOW_STOP, false),
            Triple("e", RuntimeCallId.LEGACY_GLOW_STOP, false),
            Triple("f", RuntimeCallId.LEGACY_GLOW_STOP, false),
            Triple("aj", RuntimeCallId.LEGACY_GLOW_STOP, false),
        )
        for ((name, call, afterBind) in hooks) {
            val method = findMutableMethodOrNull(GboardMethodTarget(owner, name, emptyList(), "V"))
                ?: error("Missing 18.8.3 Rambler lifecycle method $name")
            // Keep concrete IDs at emission sites so the compiled ABI audit can trace them.
            val runtimeInvoke = when (call) {
                RuntimeCallId.LEGACY_GLOW_START ->
                    RuntimeCallEmitter.invoke(RuntimeCallId.LEGACY_GLOW_START, "v0")
                RuntimeCallId.LEGACY_GLOW_PROCESSING ->
                    RuntimeCallEmitter.invoke(RuntimeCallId.LEGACY_GLOW_PROCESSING, "v0")
                RuntimeCallId.LEGACY_GLOW_STOP ->
                    RuntimeCallEmitter.invoke(RuntimeCallId.LEGACY_GLOW_STOP, "v0")
                else -> error("Unexpected glow lifecycle call: $call")
            }
            val helper = "pixelboardLegacyGlow" + call.name
            type.addHelperMethodIfMissing(helper, emptyList(), "V", AccessFlags.PUBLIC.value, 2,
                """
                    iget-object v0, p0, $owner->d:Landroid/view/View;
                    ${runtimeInvoke}
                    return-void
                """.trimIndent())
            val invoke = "invoke-virtual/range {p0 .. p0}, $owner->$helper()V"
            val reference = "$owner->$helper()V"
            val instructions = method.implementation!!.instructions
            if (instructions.none { it.isMethodReference(reference) }) {
                val insertionIndex = if (afterBind) {
                    val bindIndex = instructions.indexOfFirst {
                        it.isMethodReference("$owner->V(Landroid/view/ViewGroup;)V")
                    }
                    check(bindIndex >= 0) { "Missing Rambler view binding call" }
                    bindIndex + 1
                } else 0
                method.addInstructions(insertionIndex, invoke)
            }
        }
        // Release the old view before a header/widget is rebound.
        val bind = findMutableMethodOrNull(GboardMethodTarget(owner, "V", listOf("Landroid/view/ViewGroup;"), "V"))
            ?: error("Missing Rambler view binding")
        bind.addInstructions(0, "invoke-virtual/range {p0 .. p0}, $owner->pixelboardLegacyGlowLEGACY_GLOW_STOP()V")
        val level = findMutableMethodOrNull(GboardMethodTarget(owner, "r", listOf("I"), "V"))
            ?: error("Missing Rambler audio level callback")
        type.addHelperMethodIfMissing("pixelboardLegacyGlowLevel", listOf("I"), "V", AccessFlags.PUBLIC.value, 3,
            """
                iget-object v0, p0, $owner->d:Landroid/view/View;
                ${RuntimeCallEmitter.invoke(RuntimeCallId.LEGACY_GLOW_LEVEL, "v0, p1")}
                return-void
            """.trimIndent())
        level.addInstructions(0, "invoke-virtual/range {p0 .. p1}, $owner->pixelboardLegacyGlowLevel(I)V")
    }
}
