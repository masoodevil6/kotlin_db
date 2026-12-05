package gog.my_project.data_base_operation.config.data_base

import gog.my_project.data_base.dialect.DatabaseDialect

/** SQL dialect and configured target version for one database platform. */
data class DatabasePlatformConfig(
    val dialect: DatabaseDialect = DatabaseDialect.MYSQL,
    val targetDatabaseVersion: ProductDatabaseVersion? = null,
) {
    init {
        val version = targetDatabaseVersion
        if (version != null) {
            val expectedProduct = when (dialect) {
                DatabaseDialect.MYSQL -> DatabaseProduct.MYSQL
                DatabaseDialect.MARIA_DB -> DatabaseProduct.MARIA_DB
                DatabaseDialect.SQLITE -> DatabaseProduct.SQLITE
            }
            require(version.product == expectedProduct) {
                "Target database version product ${version.product} does not match dialect $dialect"
            }
        }
    }
}
