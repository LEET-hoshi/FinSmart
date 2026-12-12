package ru.finsmart.server.auth

import ru.finsmart.server.common.DemoAccountConfig
import java.util.Locale
import javax.sql.DataSource

/**
 * Creates an explicitly configured demo user for a local MVP environment.
 * It is idempotent and never overwrites a password chosen for that account.
 */
object DemoAccountSeeder {
    fun seed(dataSource: DataSource, config: DemoAccountConfig) {
        if (!config.enabled) return

        val email = config.email.trim().lowercase(Locale.ROOT)
        require(email.isNotBlank() && email.length <= 254 && '@' in email) {
            "DEMO_ACCOUNT_EMAIL has an invalid value"
        }
        require(config.password.length >= 8) {
            "DEMO_ACCOUNT_PASSWORD must contain at least 8 characters"
        }

        dataSource.connection.use { connection ->
            connection.autoCommit = false
            connection.prepareStatement(
                """
                INSERT INTO users (email, password_hash) VALUES (?, ?)
                ON CONFLICT DO NOTHING
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, email)
                statement.setString(2, PasswordHasher.hash(config.password))
                statement.executeUpdate()
            }
            val userId = connection.prepareStatement("SELECT id FROM users WHERE lower(email) = ? FOR UPDATE").use {
                it.setString(1, email)
                it.executeQuery().use { rows -> rows.next(); rows.getObject(1, java.util.UUID::class.java) }
            }
            val empty = connection.prepareStatement(
                "SELECT NOT EXISTS(SELECT 1 FROM transactions WHERE user_id = ?) AND NOT EXISTS(SELECT 1 FROM goals WHERE user_id = ?)"
            ).use {
                it.setObject(1, userId)
                it.setObject(2, userId)
                it.executeQuery().use { rows -> rows.next(); rows.getBoolean(1) }
            }
            if (empty) fill(connection, userId)
            connection.commit()
        }
    }

    fun reset(dataSource: DataSource, config: DemoAccountConfig) {
        val email = config.email.trim().lowercase(Locale.ROOT)
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            val userId = connection.prepareStatement("SELECT id FROM users WHERE lower(email) = ? FOR UPDATE").use {
                it.setString(1, email)
                it.executeQuery().use { rows -> if (rows.next()) rows.getObject(1, java.util.UUID::class.java) else null }
            }
            if (userId != null) {
                for (table in listOf("sync_changes", "budget_profiles", "goals", "transactions")) {
                    connection.prepareStatement("DELETE FROM $table WHERE user_id = ?").use {
                        it.setObject(1, userId)
                        it.executeUpdate()
                    }
                }
                fill(connection, userId)
            }
            connection.commit()
        }
    }

    private fun fill(connection: java.sql.Connection, userId: java.util.UUID) {
        val today = java.time.LocalDate.now(ru.finsmart.server.goals.BUSINESS_ZONE)
        connection.prepareStatement(
            """
            INSERT INTO transactions(user_id, external_id, operation_date, amount, description, category_code)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { insert ->
            for (monthsAgo in 0..1) {
                val date = today.minusMonths(monthsAgo.toLong()).withDayOfMonth(1)
                for ((category, title, amount) in listOf(
                    Triple("other", "Учебная зарплата", 45000),
                    Triple("groceries", "Учебный супермаркет", if (monthsAgo == 0) -3200 else -2400),
                    Triple("transport", "Учебный проездной", -850),
                    Triple("cafes", "Учебное кафе", -420)
                )) {
                    insert.setObject(1, userId)
                    insert.setString(2, "demo-$date-$category")
                    insert.setObject(3, date)
                    insert.setInt(4, amount)
                    insert.setString(5, title)
                    insert.setString(6, category)
                    insert.addBatch()
                }
            }
            insert.executeBatch()
        }
        connection.prepareStatement(
            """
            INSERT INTO goals(user_id,title,type,target_amount,current_amount,category_code,deadline)
            VALUES (?, 'Ноутбук', 'saving', 60000, 15000, NULL, ?),
                   (?, 'Продукты на месяц', 'spending_limit', 10000, 0, 'groceries', NULL)
            """.trimIndent()
        ).use {
            it.setObject(1, userId)
            it.setObject(2, today.plusMonths(6))
            it.setObject(3, userId)
            it.executeUpdate()
        }
        connection.prepareStatement(
            """
            INSERT INTO budget_profiles(user_id,income_type,age_group,income,expenses,reserve)
            VALUES (?, 'regular', 'adult', 45000, 30000, 5000)
            ON CONFLICT (user_id) DO NOTHING
            """.trimIndent()
        ).use {
            it.setObject(1, userId)
            it.executeUpdate()
        }
    }
}
