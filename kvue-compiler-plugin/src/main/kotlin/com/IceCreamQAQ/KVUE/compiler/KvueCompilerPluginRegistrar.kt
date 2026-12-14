package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration

@OptIn(ExperimentalCompilerApi::class)
class KvueCompilerPluginRegistrar : CompilerPluginRegistrar() {
    override val pluginId: String = "com.IceCreamQAQ.KVUE.bindings"
    override val supportsK2: Boolean = true
    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        IrGenerationExtension.registerExtension(PropIrExtension())
        IrGenerationExtension.registerExtension(SlotIrExtension())
        IrGenerationExtension.registerExtension(BindingIrExtension())
        IrGenerationExtension.registerExtension(TextIrExtension())
    }
}
