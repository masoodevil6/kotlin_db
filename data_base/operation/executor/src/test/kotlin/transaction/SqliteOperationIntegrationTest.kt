package gog.my_project.data_base_operation.executor.transaction

import gog.my_project.data_base_manager.connection.manager.DatabaseConnection
import gog.my_project.data_base_manager.connection.interfaces.IDatabaseConnection
import gog.my_project.data_base_manager.connection.manager.DatabaseContext
import gog.my_project.data_base_manager.execute.tools.ExecuteResult
import gog.my_project.data_base_operation.config.data_base.DatabaseConfig
import gog.my_project.data_base_operation.config.data_base.DatabaseConnectionConfig
import gog.my_project.data_base_operation.config.data_base.DatabasePlatformConfig
import gog.my_project.data_base_operation.config.data_base.SQLITE
import gog.my_project.data_base.dialect.DatabaseDialect
import gog.my_project.data_base_session.ast.value.LockResource
import gog.my_project.data_base_session.ast.value.LockWaitPolicy
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SqliteOperationIntegrationTest {
    private val platform = DatabasePlatformConfig(DatabaseDialect.SQLITE, SQLITE.Version(3, 41, 2))

    @Test
    fun `sqlite jdbc connection is created from existing connection configuration`() {
        val config = DatabaseConnectionConfig("jdbc:sqlite:", null, ":memory:", "", "")

        DatabaseConnection(config).build().use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE sample (id INTEGER PRIMARY KEY, value TEXT)")
                statement.execute("INSERT INTO sample (value) VALUES ('ok')")
            }
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT COUNT(*) FROM sample").use { rows ->
                    assertTrue(rows.next())
                    assertEquals(1, rows.getInt(1))
                }
            }
        }
    }

    @Test
    fun `connection scope executes sqlite ddl and reads rows`() {
        val executor = sqliteExecutor { DriverManager.getConnection("jdbc:sqlite::memory:") }

        val result = executor.connection { scope ->
            assertEquals(platform.dialect, scope.databasePlatformConfig.dialect)
            assertEquals(
                ExecuteResult.Success(true),
                scope.executeDdl("CREATE TABLE sample (id INTEGER PRIMARY KEY, value TEXT)"),
            )
            assertEquals(
                ExecuteResult.Success(true),
                scope.executeDdl("INSERT INTO sample (value) VALUES ('first')"),
            )
            assertEquals(
                ExecuteResult.Success(1),
                scope.executeRead("SELECT COUNT(*) AS total FROM sample") { rows ->
                    assertTrue(rows.next())
                    rows.getInt("total")
                },
            )
            ExecuteResult.Success(Unit)
        }

        assertIs<ExecuteResult.Success<Unit>>(result)
    }

    @Test
    fun `sqlite transaction commits changes`() {
        val url = sharedMemoryUrl("commit")
        DriverManager.getConnection(url).use { keeper ->
            val executor = sqliteExecutor { DriverManager.getConnection(url) }

            val result = executor.transaction { scope ->
                scope.executeDdl("CREATE TABLE sample (id INTEGER PRIMARY KEY, value TEXT)")
                scope.executeDdl("INSERT INTO sample (value) VALUES ('committed')")
                ExecuteResult.Success(Unit)
            }

            assertIs<ExecuteResult.Success<Unit>>(result)
            assertEquals(1, countRows(keeper, "sample"))
        }
    }

    @Test
    fun `sqlite transaction rolls back changes`() {
        val url = sharedMemoryUrl("rollback")
        DriverManager.getConnection(url).use { keeper ->
            createSampleTable(keeper)
            val executor = sqliteExecutor { DriverManager.getConnection(url) }

            val result = executor.transaction { scope ->
                scope.executeDdl("INSERT INTO sample (value) VALUES ('rolled-back')")
                ExecuteResult.Failure(IllegalStateException("abort transaction"))
            }

            assertIs<ExecuteResult.Failure>(result)
            assertEquals(0, countRows(keeper, "sample"))
        }
    }

    @Test
    fun `sqlite sql failure is returned and rolled back`() {
        val url = sharedMemoryUrl("failure")
        DriverManager.getConnection(url).use { keeper ->
            createSampleTable(keeper)
            val executor = sqliteExecutor { DriverManager.getConnection(url) }

            val result = executor.transaction { scope ->
                scope.executeDdl("INSERT INTO missing_table (value) VALUES ('never')")
                ExecuteResult.Success(Unit)
            }

            assertIs<ExecuteResult.Failure>(result)
            assertEquals(0, countRows(keeper, "sample"))
        }
    }

    @Test
    fun `sqlite connection is closed by the operation lifecycle`() {
        var opened: Connection? = null
        val executor = sqliteExecutor {
            DriverManager.getConnection("jdbc:sqlite::memory:").also { opened = it }
        }

        val result = executor.connection { scope ->
            scope.executeDdl("CREATE TABLE lifecycle (id INTEGER)")
            ExecuteResult.Success(Unit)
        }

        assertIs<ExecuteResult.Success<Unit>>(result)
        assertTrue(requireNotNull(opened).isClosed)
    }

    @Test
    fun `sqlite operation lock fails explicitly instead of using a mysql fallback`() {
        val executor = sqliteExecutor { DriverManager.getConnection("jdbc:sqlite::memory:") }

        val result = executor.connection { scope ->
            val lockResult = scope.withOperationLock(
                LockResource("application", "sqlite"),
                LockWaitPolicy.NoWait,
            ) { ExecuteResult.Success(Unit) }

            val failure = assertIs<ExecuteResult.Failure>(lockResult).exception
            assertIs<UnsupportedOperationException>(failure)
            assertTrue(failure.message.orEmpty().contains("not supported"))
            ExecuteResult.Success(Unit)
        }

        val failure = assertIs<ExecuteResult.Failure>(result).exception
        assertIs<UnsupportedOperationException>(failure)
    }

    private fun sharedMemoryUrl(name: String): String =
        "jdbc:sqlite:file:operation-$name-${UUID.randomUUID()}?mode=memory&cache=shared"

    private fun sqliteExecutor(connectionFactory: () -> Connection): OperationExecutionExecutor {
        val context = DatabaseContext(
            name = "sqlite-operation-test",
            config = DatabaseConfig(
                connection = DatabaseConnectionConfig("jdbc:sqlite:", null, ":memory:", "", ""),
                platform = platform,
            ),
            connectionProvider = object : IDatabaseConnection {
                override fun build(): Connection = connectionFactory()
            },
        )
        return OperationExecutionExecutor(context)
    }

    private fun createSampleTable(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute("CREATE TABLE sample (id INTEGER PRIMARY KEY, value TEXT)")
        }
    }

    private fun countRows(connection: Connection, table: String): Int =
        connection.createStatement().use { statement ->
            statement.executeQuery("SELECT COUNT(*) FROM $table").use { rows ->
                assertTrue(rows.next())
                rows.getInt(1)
            }
        }
}
