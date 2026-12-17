package com.sterul.opencookbookapiserver.repositories;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.sterul.opencookbookapiserver.repositories.projections.TableSize;

/** How much room the database takes, from Postgres' own size functions. */
@Repository
public class DatabaseSizeRepository {

    private final JdbcClient jdbc;

    public DatabaseSizeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long databaseBytes() {
        return jdbc.sql("SELECT pg_database_size(current_database())").query(Long.class).single();
    }

    /** @return biggest first */
    public List<TableSize> largestTables(int limit) {
        return jdbc.sql("""
                SELECT c.relname AS name, pg_total_relation_size(c.oid) AS bytes
                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE c.relkind = 'r' AND n.nspname = current_schema()
                ORDER BY bytes DESC
                LIMIT :limit""")
                .param("limit", limit)
                .query(TableSize.class)
                .list();
    }
}
