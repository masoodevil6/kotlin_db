package gog.my_project.data_base_query.builder.ast.select_builder.select

import gog.my_project.data_base_query.builder.ast.scopedApply

import gog.my_project.data_base_query.api.interfaces.api.select_api.column.IQueryColumnsApi
import gog.my_project.data_base_query.api.interfaces.api.select_api.select.IQuerySelectApi
import gog.my_project.data_base_query.ast.interfaces.select_interface.select.IQuerySelectAst
import gog.my_project.data_base_query.ast.schema.select_schema.column.QueryColumnsAst
import gog.my_project.data_base_query.ast.schema.select_schema.select.QuerySelectAst
import gog.my_project.data_base_query.builder.ast.select_builder.ModelTableAliasContext
import gog.my_project.data_base_query.builder.ast.select_builder.cte.CteSourceContext
import gog.my_project.data_base_query.builder.ast.select_builder.column.QueryColumnsBuilder

class QuerySelectBuilder internal constructor(
    override var ast: IQuerySelectAst,
    private val modelAliasContext: ModelTableAliasContext,
    private val querySourceContext: CteSourceContext,
    private val queryDefinitionName: String?,
    private val queryDeclarationOwner: kotlin.reflect.KClass<*>?,
) : IQuerySelectApi {

    constructor(
        ast: IQuerySelectAst = QuerySelectAst(),
    ) : this(ast, ModelTableAliasContext(), CteSourceContext(), null, null)


    override fun distinct(isDistinct: Boolean): IQuerySelectApi {
        this.ast.metadata.isDistinct = isDistinct;
        return this;
    }

    override fun addColumn(
        blockColumn: IQueryColumnsApi.() -> Unit
    ): IQuerySelectApi
    {
        val ast = QueryColumnsAst();
        val builder = QueryColumnsBuilder(
            ast,
            modelAliasContext,
            querySourceContext,
            queryDefinitionName,
            queryDeclarationOwner,
        ).scopedApply(blockColumn)
        require(queryDefinitionName == null || builder.hasExplicitAlias) {
            "Every Cte SELECT item must name its SQL output with alias(...)"
        }
        this.ast.columns.add(ast);
        return this;
    }

}
