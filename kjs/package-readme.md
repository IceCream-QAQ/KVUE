# KVUE for kjs

Build Vue 3 components in Kotlin/JS. This package delivers the same KVUE runtime and KVUI KLIBs as the Maven release, with the KSP processor, compiler plugin and kjs adapters for Vue and editor support.

```sh
npm install -D --save-exact @evil-kt/kjs@0.0.7 typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6.1.2
npm install --save-exact vue@3.5.44 @icecreamqaq/kvue@$KVUE_VERSION
```

For a local build, replace the KVUE package specifier with the path to the `.tgz` archive.

Set `platform` to `"browser"` in `kotlin.json`. Enable `kotlinJs()` from `@evil-kt/kjs/vite` and the Vue plugin in `vite.config.ts`. The kjs plugin discovers KVUE from package dependencies. Use the matching kjs IDEA plugin for completion and diagnostics. The Kotlin compiler and KSP versions are recorded in `distribution.json`.

Follow the [Vite walkthrough](https://github.com/IceCream-QAQ/KVUE/blob/master/docs/en/guide/kjs.md) to mount a Kotlin component and import Vue components.

For experimental inline Kotlin in Vue single-file components, register `kvueSfc()` from `@icecreamqaq/kvue/vite` before `kotlinJs()` and `vue()`. Both `lang="kotlin"` and `lang="kjs"` use Kotlin for template expressions by default. See the [SFC examples and limitations](https://github.com/IceCream-QAQ/KVUE/tree/master/kjs/demo/sfc).

Gradle projects can depend on `com.icecreamqaq.kvue:kvui` from the corresponding Maven repository.

The Vue and editor adapters are derived from the [kjs examples](https://github.com/evil-kt/kjs) under Apache-2.0. See `KJS-LICENSE` and `THIRD-PARTY-NOTICES.md`.
