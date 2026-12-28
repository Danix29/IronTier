@file:JsModule("preact/hooks")

package io.github.danix29.irontier.web

internal external fun useState(initial: dynamic): Array<dynamic>

internal external fun useRef(initial: dynamic): dynamic

internal external fun useEffect(effect: () -> dynamic, dependencies: Array<Any?>)

internal external fun useLayoutEffect(effect: () -> dynamic, dependencies: Array<Any?>)

internal external fun useMemo(create: () -> dynamic, dependencies: Array<Any?>): dynamic
