// Compiled as a test input by all IR variants and the K2 editor.
fun field(
    @RequiredBindingProp value: Any? = null, update: ((Any) -> Unit)? = null,
    @VBind("value", "update") bindValue: Any? = null,
    @VBind("value", "update", nativeDom = true) dom: Any? = null,
) {}

fun style(@JsDomain("=small", "=large") size: String) {}

fun invalidSignature(value: String = "", update: (() -> Unit)? = null,
    @VBind("value", "update") binding: String = "") {}

fun numeric(@JsDomain("number") width: Any) {}
fun <T : Any> generic(value: T) {
    numeric(value) // EXPECT 'width' requires one of number.
}

fun checkCalls(flag: Boolean) {
    val fixed = "fixed"
    var text = "text"
    var any: Any? = null
    field(dom = text)
    field(bindValue = any)
    field() // EXPECT Required prop 'value' needs a value or a binding.
    field(bindValue = fixed) // EXPECT 'fixed' is read-only; a binding needs a setter.
    field(bindValue = "literal") // EXPECT A binding needs a writable variable or property.
    field(bindValue = text) // EXPECT The update event value cannot be assigned to 'text'. Pass 'value' and handle 'update' explicitly.
    field(value = any, bindValue = any) // EXPECT A binding cannot be combined with 'value' or 'update'.
    style(if (flag) "small" else "large")
    style(if (flag) "small" else "bad") // EXPECT 'size' requires one of small, large.
    invalidSignature(binding = text) // EXPECT A binding needs a prop 'value' and an update callback 'update' with a value parameter.
}
