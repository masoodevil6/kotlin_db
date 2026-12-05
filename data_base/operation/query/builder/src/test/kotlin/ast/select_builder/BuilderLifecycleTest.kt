package gog.my_project.data_base_query.builder.ast.select_builder

import gog.my_project.data_base_query.api.interfaces.api.select_api.table.IQueryTableApi
import gog.my_project.data_base_query.api.interfaces.api.select_api.column.IQueryColumnsApi
import gog.my_project.data_base_query.api.interfaces.api.select_api.query_render_select.IQueryRenderSelectApi
import gog.my_project.data_base_query.builder.ast.select_builder.cte.cte
import gog.my_project.data_base_query.builder.ast.select_builder.query_render_select.QueryRenderSelectBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class BuilderLifecycleTest {

    @Test
    fun `callback builder expires after successful callback while AST remains accessible`() {
        lateinit var leaked: IQueryTableApi
        val query = QueryRenderSelectBuilder().from {
            leaked = this
            table("users")
        }

        assertSame(query.ast.table, leaked.ast)
        assertEquals("users", query.ast.table!!.metadata.nameFromAst)
        assertFailsWith<IllegalStateException> { leaked.alias("late_alias") }
        assertEquals("users", query.ast.table!!.metadata.nameFromAst)
        assertEquals(null, query.ast.table!!.metadata.aliasFromAst)
    }

    @Test
    fun `callback builder expires when callback throws`() {
        lateinit var leaked: IQueryTableApi

        assertFailsWith<IllegalArgumentException> {
            QueryRenderSelectBuilder().from {
                leaked = this
                table("users")
                throw IllegalArgumentException("callback failure")
            }
        }

        assertFailsWith<IllegalStateException> { leaked.alias("late_alias") }
    }

    @Test
    fun `nested callback builder expires independently`() {
        lateinit var leaked: IQueryColumnsApi
        val query = QueryRenderSelectBuilder().select {
            addColumn {
                leaked = this
                column { columnSelector("id") }
                alias("id")
            }
        }

        assertEquals("id", query.ast.select!!.columns.single().metadata.ColumnAlias)
        assertFailsWith<IllegalStateException> { leaked.alias("late_id") }
        assertEquals("id", query.ast.select!!.columns.single().metadata.ColumnAlias)
    }

    @Test
    fun `CTE definition callback builder expires without hiding its AST`() {
        lateinit var leaked: IQueryRenderSelectApi
        val relation = cte("scoped_cte") {
            leaked = this
            select { addColumn { column { columnSelector("1") }; alias("value") } }
        }

        assertSame(relation.definition.ast, leaked.ast)
        assertFailsWith<IllegalStateException> {
            leaked.select { addColumn { column { columnSelector("2") }; alias("late_value") } }
        }
        assertEquals("value", relation.definition.ast.select!!.columns.single().metadata.ColumnAlias)
    }
}
