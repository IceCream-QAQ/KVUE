package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class FilterList : Component() {
    private val topics = listOf("Kotlin", "Vue", "KVUE", "KVUI")
    private var query by ref("")
    private val matches by computed {
        topics.filter { it.contains(query.trim(), ignoreCase = true) }
    }

    override val body = RenderFun {
        input(vModel = query, placeholder = "输入关键词")
        ul {
            for (topic in matches) li(key = topic) { text(topic) }
            if (matches.isEmpty()) li { text("没有匹配项") }
        }
    }
}
