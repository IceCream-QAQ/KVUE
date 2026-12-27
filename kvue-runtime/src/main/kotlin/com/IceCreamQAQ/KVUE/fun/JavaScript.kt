package com.IceCreamQAQ.KVUE.`fun`


// Empty builders stay open to writes. Populated records keep literal keys.
@dev.kjs.JsSignature("""
    {
      (): any;
      <const E extends readonly (readonly [any, unknown])[]>(...entries: E):
        string extends E[number][0] ? any :
        E[number][0] extends string ? { [P in E[number] as P[0]]: P[1] } : any
    }
""")
fun jso(vararg pairs: Pair<dynamic, dynamic>): dynamic {
    val o = js("{}")
    for (pair in pairs) {
        o[pair.first] = pair.second
    }
    return o
}

fun Map<*,*>.toJavaScriptObject(): dynamic {
    val o = js("{}")
    for ((k, v) in this) {
        o[k] = v
    }
    return o
}
