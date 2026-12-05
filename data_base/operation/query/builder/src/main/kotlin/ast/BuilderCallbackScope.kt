package gog.my_project.data_base_query.builder.ast

import gog.my_project.data_base_query.api.interfaces.api.IQueryApi
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Runs a DSL callback through an expiring view of its builder, leaving the built AST accessible. */
internal object BuilderCallbackScope {
    private const val EXPIRED_MESSAGE = "Query builder callback has completed; this builder is no longer active"

    private class Lifetime {
        private val active = AtomicBoolean(true)
        val proxies = IdentityHashMap<Any, Any>()

        fun requireActive() {
            check(active.get()) { EXPIRED_MESSAGE }
        }

        fun close() {
            active.set(false)
        }
    }

    fun <A : Any, B : Any> apply(builder: B, callback: A.() -> Unit): B {
        val lifetime = Lifetime()
        try {
            @Suppress("UNCHECKED_CAST")
            (proxy(builder, lifetime) as A).callback()
        } finally {
            lifetime.close()
        }
        return builder
    }

    private fun proxy(target: Any, lifetime: Lifetime): Any {
        lifetime.proxies[target]?.let { return it }

        val interfaces = target.javaClass.publicInterfaces()
        require(interfaces.isNotEmpty()) {
            "Query builder ${target.javaClass.name} does not expose a public callback API"
        }

        val callbackProxy = Proxy.newProxyInstance(
            target.javaClass.classLoader ?: IQueryApi::class.java.classLoader,
            interfaces.toTypedArray(),
        ) { proxy, method, arguments ->
            when {
                method.declaringClass == Any::class.java && method.name == "equals" -> proxy === arguments?.firstOrNull()
                method.declaringClass == Any::class.java && method.name == "hashCode" -> System.identityHashCode(proxy)
                method.declaringClass == Any::class.java && method.name == "toString" -> target.toString()
                method.name == "getAst" && method.parameterCount == 0 -> invoke(target, method, arguments)
                else -> {
                    lifetime.requireActive()
                    val result = invoke(target, method, arguments)
                    if (result is IQueryApi<*>) proxy(result, lifetime) else result
                }
            }
        }
        lifetime.proxies[target] = callbackProxy
        return callbackProxy
    }

    private fun invoke(target: Any, method: java.lang.reflect.Method, arguments: Array<out Any?>?): Any? =
        try {
            method.invoke(target, *(arguments ?: emptyArray()))
        } catch (failure: InvocationTargetException) {
            throw failure.targetException
        }

    private fun Class<*>.publicInterfaces(): Set<Class<*>> {
        val result = linkedSetOf<Class<*>>()

        fun collect(type: Class<*>?) {
            if (type == null) return
            type.interfaces.forEach { contract ->
                if (Modifier.isPublic(contract.modifiers)) result += contract
                collect(contract)
            }
            collect(type.superclass)
        }

        collect(this)
        return result
    }
}

internal fun <B : Any, A : Any> B.scopedApply(callback: A.() -> Unit): B =
    BuilderCallbackScope.apply(this, callback)
