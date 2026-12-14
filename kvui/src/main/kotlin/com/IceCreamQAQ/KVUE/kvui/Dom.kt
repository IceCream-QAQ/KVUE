package com.IceCreamQAQ.KVUE.kvui

import com.IceCreamQAQ.KVUE.OptionalProp
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import com.IceCreamQAQ.KVUE.vdom.knode.StringKNode

/** JS keys for the parameters before content, in declaration order. Empty keys require the DSL. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
internal annotation class NativeTextTag(vararg val keys: String)

/** Vue's native form modifiers; number conversion may still produce a String for empty/invalid input. */
data class ModelModifiers(val lazy: Boolean = false, val trim: Boolean = false, val number: Boolean = false)

/** Adds an escaped text node, never HTML markup. */
fun RenderGroup.text(value: String) = addElement(StringKNode(value))

/** Escape hatch for custom elements and attributes not covered by the standard tag functions. */
fun RenderGroup.element(
    tag: String,
    attributes: Map<String, Any?> = emptyMap(),
    key: Any? = null,
    content: RenderFun? = null,
): ElementNode {
    require(tag.isNotBlank()) { "An HTML tag name must not be blank." }
    require(content == null || tag.lowercase() !in voidElements) { "<$tag> cannot have children." }
    return addHtmlElement(htmlElement(tag, attributes), key, content)
}

private val voidElements = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")

// Copy attributes once, including explicit nulls. Generated setters override only supplied values.
internal fun htmlElement(tag: String, attributes: Map<String, Any?>): ElementNode {
    val node = ElementNode(tag)
    if (attributes.isNotEmpty()) {
        for ((name, value) in attributes) node.property(name, value)
    }
    return node
}

internal fun RenderGroup.addHtmlElement(node: ElementNode, key: Any?, content: RenderFun?): ElementNode {
    if (key != null) node.property("key", key)
    if (content != null) node.slot("default", content)
    addElement(node)
    return node
}

internal fun ElementNode.bindDomModel(
    modelValue: OptionalProp<Any?>,
    onUpdateModelValue: ((Any?) -> Unit)?,
    modelModifiers: ModelModifiers,
    inputType: Any? = null,
) {
    require(modelValue != OptionalProp.Omitted || onUpdateModelValue == null) {
        "onUpdateModelValue requires modelValue; use vModel or bindModelValue for a writable property."
    }
    if (modelValue !is OptionalProp.Value) return
    require(inputType?.toString()?.lowercase() != "file") {
        "File inputs do not support vModel; read the files in onChange instead."
    }
    // This callback is consumed by the directive, not registered as a DOM event listener.
    property("onUpdate:modelValue", onUpdateModelValue ?: { _: Any? -> })
    directive(vModelDynamic, modelValue.value, modifiers = mapOf(
        "lazy" to modelModifiers.lazy, "trim" to modelModifiers.trim, "number" to modelModifiers.number,
    ))
}
