<script setup>
defineProps({ model: { type: Object, required: true } })
</script>

<template>
  <table>
    <tbody>
      <tr v-for="row in model.rows" :key="row.id" :class="row.id === model.selectedId ? 'selected' : ''">
        <td>{{ row.id }}</td>
        <td>{{ row.product }}</td>
        <td>{{ row.price }}</td>
        <td>{{ row.status }}</td>
      </tr>
    </tbody>
  </table>
</template>
