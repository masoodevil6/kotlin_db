package gog.my_project.data_base_query.builder.ast.select_builder.cte

import gog.my_project.data_base_query.ast.interfaces.IQueryAst
import gog.my_project.data_base_query.ast.metadata.interfaces.IQueryAstMetadata
import gog.my_project.data_base_query.ast.interfaces.parameter.IQueryParameterAst
import gog.my_project.data_base_query.ast.interfaces.select_interface.query_render_select.IQueryRenderSelectAst
import java.util.IdentityHashMap
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.full.createInstance
import kotlin.reflect.full.memberProperties

/** Copies the mutable AST graph owned by a CTE while retaining canonical parameter nodes. */
internal object CteAstSnapshot {
    fun copy(source: IQueryRenderSelectAst): IQueryRenderSelectAst = Copier().copyObject(source)

    private class Copier {
        private val copies = IdentityHashMap<Any, Any>()

        @Suppress("UNCHECKED_CAST")
        fun <T : Any> copyObject(source: T): T {
            copies[source]?.let { return it as T }
            val target = source::class.createInstance()
            copies[source] = target

            source::class.memberProperties.forEach { property ->
                val originalValue = property.getter.call(source)
                val copiedValue = copyValue(originalValue)
                when {
                    property is KMutableProperty1<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        (property as KMutableProperty1<Any, Any?>).setter.call(target, copiedValue)
                    }
                    originalValue is MutableCollection<*> && copiedValue is Collection<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val targetCollection = property.getter.call(target) as MutableCollection<Any?>
                        targetCollection.clear()
                        targetCollection.addAll(copiedValue)
                    }
                    originalValue is MutableMap<*, *> && copiedValue is Map<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        val targetMap = property.getter.call(target) as MutableMap<Any?, Any?>
                        targetMap.clear()
                        targetMap.putAll(copiedValue)
                    }
                }
            }
            return target as T
        }

        private fun copyValue(value: Any?): Any? = when {
            value == null -> null
            value is IQueryParameterAst<*> -> value
            value is IQueryAst<*> -> copyObject(value)
            value is IQueryAstMetadata -> copyObject(value)
            value is MutableMap<*, *> -> copyMutableMap(value)
            value is Map<*, *> -> value.entries.associate { copyValue(it.key) to copyValue(it.value) }
            value is MutableList<*> -> value.mapTo(mutableListOf(), ::copyValue)
            value is List<*> -> value.map(::copyValue)
            value is MutableSet<*> -> value.mapTo(linkedSetOf(), ::copyValue)
            value is Set<*> -> value.mapTo(linkedSetOf(), ::copyValue)
            value is MutableCollection<*> -> value.mapTo(mutableListOf(), ::copyValue)
            value is Collection<*> -> value.map(::copyValue)
            else -> value
        }

        private fun copyMutableMap(source: MutableMap<*, *>): MutableMap<Any?, Any?> {
            @Suppress("UNCHECKED_CAST")
            val existing = copies[source] as? MutableMap<Any?, Any?>
            if (existing != null) return existing
            val result = linkedMapOf<Any?, Any?>()
            copies[source] = result
            source.forEach { (key, value) -> result[copyValue(key)] = copyValue(value) }
            return result
        }
    }
}
