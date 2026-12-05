package gog.my_project.data_base_manager.facade

import gog.my_project.data_base.dialect.DatabaseDialect
import gog.my_project.data_base_manager.execute.tools.ExecuteResult
import gog.my_project.data_base_operation.config.data_base.DatabaseConfig
import gog.my_project.data_base_operation.config.data_base.DatabaseConnectionConfig
import gog.my_project.data_base_operation.config.data_base.DatabasePlatformConfig
import gog.my_project.data_base_operation.config.data_base.SQLITE
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * End-to-end coverage of SQLite through the public Database Manager facade.
 *
 * The test intentionally uses only public registration, lookup, connection/transaction scope,
 * and shutdown APIs. It never constructs [gog.my_project.data_base_operation.executor.transaction.OperationExecutionExecutor]
 * or [gog.my_project.data_base_manager.connection.manager.DatabaseContext] directly.
 *
 * The raw Operation scopes are reached through [withOperationScope] (the handle's managed
 * connection scope) and [gog.my_project.data_base_operation.executor.transaction.OperationExecutionScope.transaction]
 * (its transaction scope). `DatabaseHandleApi.connection {}`/`transaction {}` route through the
 * Query DSL, which has no SQLite dialect, so they are not used to run raw SQL here.
 */
class DatabaseManagerSqliteIntegrationTest {
    private object SqliteDatabase : DatabaseKey

    @Test
    fun `sqlite executes connection and transaction scopes through public manager api`() {
        val sharedName = "manager-sqlite-${UUID.randomUUID()}"
        val url = "jdbc:sqlite:file:$sharedName?mode=memory&cache=shared"

        // A keeper connection keeps the shared-cache in-memory database alive across the
        // independent JDBC connections opened by each Manager operation.
        DriverManager.getConnection(url).use { keeper ->
            keeper.createStatement().use { statement ->
                statement.execute(
                    "CREATE TABLE sample (id INTEGER PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL)",
                )
            }

            val manager = DatabaseManager {
                database(SqliteDatabase) {
                    config = DatabaseConfig(
                        connection = DatabaseConnectionConfig(
                            dbDomain = "jdbc:sqlite:",
                            dbPort = null,
                            dbName = "file:$sharedName?mode=memory&cache=shared",
                            dbUserName = "",
                            dbPassword = "",
                        ),
                        platform = DatabasePlatformConfig(
                            dialect = DatabaseDialect.SQLITE,
                            targetDatabaseVersion = SQLITE.Version(3, 41, 2),
                        ),
                    )
                }
            }

            val handle: DatabaseHandleApi = try {
                assertEquals(listOf<DatabaseKey>(SqliteDatabase), manager.registeredKeys().toList())
                manager[SqliteDatabase]
            } catch (failure: Throwable) {
                manager.shutdown()
                throw failure
            }

            try {
                // Connection scope: DDL/DML and a read on the same managed connection.
                val connectionResult = handle.withOperationScope { scope ->
                    assertEquals(DatabaseDialect.SQLITE, scope.databasePlatformConfig.dialect)
                    when (val inserted = scope.executeDdl("INSERT INTO sample (value) VALUES ('connection-row')")) {
                        is ExecuteResult.Failure -> inserted
                        is ExecuteResult.Success -> when (
                            val counted = scope.executeRead("SELECT COUNT(*) AS total FROM sample") { rows ->
                                assertTrue(rows.next())
                                rows.getInt("total")
                            }
                        ) {
                            is ExecuteResult.Failure -> counted
                            is ExecuteResult.Success -> {
                                assertEquals(1, counted.result)
                                ExecuteResult.Success(Unit)
                            }
                        }
                    }
                }
                assertIs<ExecuteResult.Success<Unit>>(connectionResult)

                // Transaction scope: successful work commits.
                val committed = handle.withOperationScope { root ->
                    root.transaction { transaction ->
                        transaction.executeDdl("INSERT INTO sample (value) VALUES ('committed-row')")
                    }
                }
                assertIs<ExecuteResult.Success<Unit>>(committed)

                // Transaction scope: a failed callback rolls the inserted row back.
                val rollbackMarker = IllegalStateException("rollback requested by test")
                val rolledBack = handle.withOperationScope { root ->
                    root.transaction { transaction ->
                        when (val inserted = transaction.executeDdl("INSERT INTO sample (value) VALUES ('rolled-back-row')")) {
                            is ExecuteResult.Failure -> inserted
                            is ExecuteResult.Success -> ExecuteResult.Failure(rollbackMarker)
                        }
                    }
                }
                assertIs<ExecuteResult.Failure>(rolledBack).also { assertSame(rollbackMarker, it.exception) }

                // SQL failures surface through the Operation failure contract and roll back.
                val sqlFailure = handle.withOperationScope { root ->
                    root.transaction { transaction ->
                        transaction.executeDdl("INSERT INTO missing_table (value) VALUES ('never')")
                    }
                }
                assertIs<ExecuteResult.Failure>(sqlFailure)

                // Committed rows are persisted; the rolled-back row is absent.
                assertEquals(listOf("connection-row", "committed-row"), readValues(keeper))
            } finally {
                manager.shutdown()
            }

            // Shutdown closes admission and is idempotent.
            assertFailsWith<IllegalStateException> { manager.registeredKeys() }
            assertIs<ExecuteResult.Failure>(handle.withOperationScope { ExecuteResult.Success(Unit) })
            manager.shutdown()

            // External resources are unaffected by Manager shutdown.
            assertEquals(listOf("connection-row", "committed-row"), readValues(keeper))
        }
    }

    private fun readValues(connection: Connection): List<String> =
        connection.createStatement().use { statement ->
            statement.executeQuery("SELECT value FROM sample ORDER BY id").use { rows ->
                buildList { while (rows.next()) add(rows.getString(1)) }
            }
        }
}
