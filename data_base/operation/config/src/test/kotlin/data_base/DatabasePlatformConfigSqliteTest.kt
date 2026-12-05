package gog.my_project.data_base_operation.config.data_base

import gog.my_project.data_base.dialect.DatabaseDialect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatabasePlatformConfigSqliteTest {
    @Test
    fun `sqlite dialect accepts sqlite target version`() {
        val config = DatabasePlatformConfig(
            dialect = DatabaseDialect.SQLITE,
            targetDatabaseVersion = SQLITE.Version(3, 41, 2),
        )

        assertEquals(DatabaseDialect.SQLITE, config.dialect)
        assertEquals(SQLITE.Version(3, 41, 2), config.targetDatabaseVersion)
    }

    @Test
    fun `sqlite dialect rejects non sqlite target version`() {
        assertFailsWith<IllegalArgumentException> {
            DatabasePlatformConfig(
                dialect = DatabaseDialect.SQLITE,
                targetDatabaseVersion = MYSQL.Version(8, 0, 36),
            )
        }
    }

    @Test
    fun `mysql and mariadb validation remains product specific`() {
        assertFailsWith<IllegalArgumentException> {
            DatabasePlatformConfig(
                dialect = DatabaseDialect.MYSQL,
                targetDatabaseVersion = MARIA_DB.Version(10, 4, 28),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            DatabasePlatformConfig(
                dialect = DatabaseDialect.MARIA_DB,
                targetDatabaseVersion = MYSQL.Version(8, 0, 36),
            )
        }
        assertEquals(
            DatabaseProduct.MYSQL,
            DatabasePlatformConfig(DatabaseDialect.MYSQL, MYSQL.Version(8, 0, 36))
                .targetDatabaseVersion?.product,
        )
        assertEquals(
            DatabaseProduct.MARIA_DB,
            DatabasePlatformConfig(DatabaseDialect.MARIA_DB, MARIA_DB.Version(10, 4, 28))
                .targetDatabaseVersion?.product,
        )
    }

    @Test
    fun `server info parses sqlite product and version`() {
        assertEquals(
            DatabaseServerInfo(DatabaseProduct.SQLITE, SQLITE.Version(3, 41, 2)),
            DatabaseServerInfo.parse("SQLite 3.41.2"),
        )
    }

    @Test
    fun `server info rejects cross product version`() {
        assertFailsWith<IllegalArgumentException> {
            DatabaseServerInfo(DatabaseProduct.SQLITE, MYSQL.Version(8, 0, 36))
        }
        assertFailsWith<IllegalArgumentException> {
            SQLITE.Version(3, 41, 2).compareTo(MYSQL.Version(8, 0, 36))
        }
    }
}
