package gog.my_project.data_base_operation.config.data_base

import gog.my_project.data_base.dialect.DatabaseDialect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DatabaseConfigSqliteTest {
    @Test
    fun `builder selects sqlite dialect and target version`() {
        val config = DatabaseConfigBuilder()
            .connection(DatabaseConnectionConfig("jdbc:sqlite:", null, ":memory:", "", ""))
            .dialect(DatabaseDialect.SQLITE)
            .targetDatabaseVersion(SQLITE.Version(3, 41, 2))
            .build()

        assertEquals(DatabaseDialect.SQLITE, config.platform.dialect)
        assertEquals(SQLITE.Version(3, 41, 2), config.platform.targetDatabaseVersion)
        assertEquals("jdbc:sqlite::memory:", config.getDbUrl())
    }

    @Test
    fun `sqlite connection url is not rewritten as a mysql path`() {
        assertEquals(
            "jdbc:sqlite:app.db",
            DatabaseConnectionConfig("jdbc:sqlite:", null, "app.db", "", "").getDbUrl(),
        )
        assertEquals(
            "jdbc:sqlite:file:shared?mode=memory&cache=shared",
            DatabaseConnectionConfig(
                "jdbc:sqlite:file:shared?mode=memory&cache=shared",
                null,
                "",
                "",
                "",
            ).getDbUrl(),
        )
    }

    @Test
    fun `sqlite destination has no canonical operation lock identity`() {
        val config = DatabaseConfig(
            connection = DatabaseConnectionConfig("jdbc:sqlite:", null, ":memory:", "", ""),
            platform = DatabasePlatformConfig(DatabaseDialect.SQLITE),
        )

        assertNull(DatabaseIdentity.from(config))
    }
}
