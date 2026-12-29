# KVUE for kjs

Build Vue 3 components in Kotlin/JS. This package delivers the same KVUE runtime and KVUI KLIBs as the Maven release, with the KSP processor, compiler plugin and kjs adapters for Vue and editor support.

```sh
npm install -D @evil-kt/kjs@0.0.7 typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6
npm install vue@3.5.44 @icecreamqaq/kvue@$KVUE_VERSION
```

To test a downloaded archive, pass its local `.tgz` path in place of the KVUE package name.

Set `platform` to `"browser"` in `kotlin.json`. Enable `kotlinJs()` from `@evil-kt/kjs/vite` and the Vue plugin in `vite.config.ts`. The kjs plugin discovers KVUE from package dependencies. Use the matching kjs IDEA plugin for completion and diagnostics. The Kotlin compiler and KSP versions are recorded in `distribution.json`.

Gradle projects can depend on `com.icecreamqaq.kvue:kvui` from the corresponding Maven repository.

The Vue and editor adapters are derived from the [kjs examples](https://github.com/evil-kt/kjs) under Apache-2.0. See `KJS-LICENSE` and `THIRD-PARTY-NOTICES.md`.
