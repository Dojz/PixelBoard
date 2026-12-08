package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.akshaykadam.pixelboard.patches.shared.toMutable
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.rewriter.DexRewriter
import com.android.tools.smali.dexlib2.rewriter.Rewriter
import com.android.tools.smali.dexlib2.rewriter.RewriterModule
import com.android.tools.smali.dexlib2.rewriter.Rewriters

private const val PLATFORM_SHADER = "Landroid/graphics/RuntimeShader;"
private const val COMPAT_SHADER = "Lcom/akshaykadam/pixelboard/extension/rambler/GboardSkiaShader;"

/** Preserve original shader source, uniforms, Choreographer callbacks and state transitions. */
internal val gboardOriginalGlowPatch = bytecodePatch(
    description = "Execute original Gboard 18.8.3 Rambler shaders on Android 10-12.",
) {
    dependsOn(gboardPatchesExtensionCarrierPatch, gboardRamblerSkiaResourcePatch)
    execute {
        if (findMutableMethodOrNull(GboardMethodTarget("Lfmo;", "O",
                listOf("Lfmg;", "Landroid/view/View;", "Landroid/view/View;"), "V")) == null) return@execute
        val rewriter = DexRewriter(object : RewriterModule() {
            override fun getTypeRewriter(rewriters: Rewriters): Rewriter<String> =
                Rewriter { type -> if (type == PLATFORM_SHADER) COMPAT_SHADER else type }
        })
        // Rewriting only these shader subclasses leaves unrelated app shaders intact.
        for (owner in listOf("Lflx;", "Lfma;", "Lfmb;", "Lwln;")) {
            val clazz = mutableClassDefBy(owner)
            check(clazz.superclass == PLATFORM_SHADER) { "Unexpected Rambler shader superclass: $owner" }
            val methods = clazz.methods.map { rewriter.methodRewriter.rewrite(ImmutableMethod.of(it)).toMutable() }
            clazz.setSuperClass(COMPAT_SHADER)
            clazz.methods.clear()
            clazz.methods.addAll(methods)
        }
        // Add compatible overloads; other RuntimeShader users retain the platform signatures.
        for (owner in listOf("Lan\$\$ExternalSyntheticApiModelOutline0;", "Lwov;")) {
            val clazz = mutableClassDefBy(owner)
            val methods = clazz.methods.filter { PLATFORM_SHADER in it.parameterTypes }
            check(methods.isNotEmpty()) { "Missing original shader uniform dispatcher: $owner" }
            methods.forEach { clazz.methods.add(rewriter.methodRewriter.rewrite(ImmutableMethod.of(it)).toMutable()) }
        }
        // The map dispatcher receives wln from these two stock callers.
        for (owner in listOf("Lswn;", "Lkmx;")) {
            val clazz = mutableClassDefBy(owner)
            val methods = clazz.methods.filter { method -> method.implementation?.instructions?.any {
                val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                ref?.definingClass == "Lwov;" && ref.name == "f" && PLATFORM_SHADER in ref.parameterTypes
            } == true }
            check(methods.isNotEmpty()) { "Missing Rambler uniform map caller: $owner" }
            methods.forEach { original ->
                val rewritten = rewriter.methodRewriter.rewrite(ImmutableMethod.of(original)).toMutable()
                clazz.methods.remove(original)
                clazz.methods.add(rewritten)
            }
        }
        val filter = findMutableMethodOrNull(GboardMethodTarget("Lan\$\$ExternalSyntheticApiModelOutline0;", "m",
            listOf("Landroid/graphics/BitmapShader;", "I"), "V")) ?: error("Missing bitmap filter outline")
        filter.replaceInstruction(0, RuntimeCallEmitter.invoke(RuntimeCallId.STOCK_GLOW_BITMAP_FILTER, "p0, p1"))
        val factory=findMutableMethodOrNull(GboardMethodTarget("Lfhf;", "m", listOf("Landroid/view/View;", "F"), "Lflw;"))
            ?: error("Missing original glow factory")
        factory.implementation!!.instructions.toList().forEachIndexed { index, instruction ->
            val ref=(instruction as? ReferenceInstruction)?.reference as? MethodReference
            if (ref?.definingClass == "Landroid/content/Context;" && ref.name == "getColor") {
                val registers=instruction as FiveRegisterInstruction
                factory.replaceInstruction(index,RuntimeCallEmitter.invoke(RuntimeCallId.STOCK_GLOW_THEME_COLOR,
                    "v${registers.registerC}, v${registers.registerD}"))
            }
        }
        val draw = findMutableMethodOrNull(GboardMethodTarget("Lflw;", "draw", listOf("Landroid/graphics/Canvas;"), "V"))
            ?: error("Missing original Rambler drawable")
        var drawCount=0
        draw.implementation!!.instructions.toList().forEachIndexed { index, instruction ->
            val ref=(instruction as? ReferenceInstruction)?.reference as? MethodReference
            if (ref?.definingClass == "Landroid/graphics/Canvas;" && ref.name == "drawRoundRect") {
                val range=instruction as? RegisterRangeInstruction ?: error("Unexpected original draw opcode")
                check(range.registerCount == 8)
                draw.replaceInstruction(index, RuntimeCallEmitter.invoke(RuntimeCallId.STOCK_GLOW_DRAW,
                    "v${range.startRegister} .. v${range.startRegister + 7}"))
                drawCount++
            }
        }
        check(drawCount == 4) { "Unexpected original Rambler layer count: $drawCount" }
        // These gates protect precisely the drawable pipeline adapted above.
        var gateCount=0
        listOf("Lfmo;", "Lfnj;", "Lfnm;").flatMap { mutableClassDefBy(it).methods }.forEach { method ->
            val instructions=method.implementation?.instructions?.toList() ?: return@forEach
            if (instructions.none { (it as? ReferenceInstruction)?.reference?.toString() ==
                        "Landroid/os/Build\$VERSION;->SDK_INT:I" }) return@forEach
            instructions.forEachIndexed { index, instruction ->
                if ((instruction as? NarrowLiteralInstruction)?.narrowLiteral == 33) {
                    val register=(instruction as OneRegisterInstruction).registerA
                    method.replaceInstruction(index,"const/16 v$register, 29")
                    gateCount++
                }
            }
        }
        check(gateCount == 10) { "Unexpected original Rambler API gate count: $gateCount" }
    }
}

