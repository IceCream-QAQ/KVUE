import { defineComponent } from 'vue'

export default defineComponent({
  props: { model: { type: Object, required: true } },
  setup(props) {
    return () => {
      const { model } = props
      return (
        <table>
          <tbody>
            {model.rows.map(row => (
              <tr key={row.id} class={row.id === model.selectedId ? 'selected' : ''}>
                <td>{row.id}</td>
                <td>{row.product}</td>
                <td>{row.price}</td>
                <td>{row.status}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )
    }
  },
})
