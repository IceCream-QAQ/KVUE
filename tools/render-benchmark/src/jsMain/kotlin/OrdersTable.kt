@file:OptIn(ExperimentalJsExport::class)

package benchmark

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

// Read the same JS objects as the template and JSX without copying the data.
external interface Order {
    val id: String
    val product: String
    val price: String
    val status: String
}

external interface OrdersModel {
    val rows: Array<Order>
    val selectedId: String
}

@VueComponent
class OrdersTable : Component() {
    @Prop(required = true)
    private val model: OrdersModel by property()

    override val body = RenderFun {
        val state = model
        table {
            tbody {
                for (row in state.rows) {
                    tr(key = row.id, className = if (row.id == state.selectedId) "selected" else "") {
                        td { text(row.id) }
                        td { text(row.product) }
                        td { text(row.price) }
                        td { text(row.status) }
                    }
                }
            }
        }
    }
}

@JsExport
fun ordersTable(): dynamic = OrdersTableVue.definition.vue
