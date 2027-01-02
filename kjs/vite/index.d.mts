import type { Plugin } from "vite"

/** Scan Kotlin .vue components below the given source directory (default src). */
export declare function kvueSfc(options?: {src?: string}): Plugin
/** Refresh generated sources before a standalone kjs check. */
export declare function prepareKotlinSfc(options?: {root?: string, src?: string}): void
