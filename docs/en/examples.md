---
title: Interactive examples
description: Run Kotlin/JS components and explore two-way binding, computed values and filtering.
---

<script setup>
import LiveDemo from '../.vitepress/theme/LiveDemo.vue'
</script>

# Interactive examples

These examples use the [text shorthand](./api/kvui.md#pass-text-directly) introduced in KVUI `0.0.2`.\
For a `0.0.1` project, replace `span("$count")` with `span { text("$count") }` and use the same block syntax for buttons and other tags.

The examples run code compiled with Kotlin/JS, KSP and the KVUE compiler plugin.\
The copy button includes the package and imports.\
Use the reset button next to each result to create a fresh instance.

These examples share their Kotlin source with the [Playground (in Chinese)](../playground.md), so some labels inside the running components are in Chinese.\
Open the Playground to edit the code.

## Counter

Click **+** or **−**.\
The event handler changes `count`, a writable property delegated to `ref`.\
The number between the buttons updates immediately.

<LiveDemo :names="['Counter']" />

[Mount in KMP](./guide/components.md#mount-the-app) · [Mount in KJS](./guide/kjs.md#mount-the-counter)

## Two-way binding

Replace “Kotlin” with your name.\
The input uses `vModel` to update `name`, and the greeting reads the same property.

<LiveDemo :names="['Greeting']" />

[How the compiler handles a binding](./guide/binding.md#two-way-binding)

## Computed values

Each cup costs ¥12. Change the quantity to recalculate the total with `computed`.\
The minus button becomes disabled when you reach one cup.

<LiveDemo :names="['Cart']" />

[Use ref and computed](./api/runtime.md#ref-and-computed)

## Filter a list

Type `k` or `vue` to filter the topics.\
The computed list depends on `query`. A stable `key` identifies each item.\
Clear the input to restore the full list.

<LiveDemo :names="['FilterList']" />

[Bind native form elements](./api/kvui.md#native-form-bindings)

## Run a complete app

- [KMP with Element Plus](https://github.com/IceCream-QAQ/KVUE/blob/master/README.en.md#run-the-demo) demonstrates imported components, dialogs and component instance references.
- [KJS bookshelf and tables](./guide/kjs.md#run-the-repository-demo) demonstrates generic Kotlin components, local Vue single-file components and Element Plus tables in Vite.
