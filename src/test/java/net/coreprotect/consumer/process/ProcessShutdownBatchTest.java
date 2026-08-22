package net.coreprotect.consumer.process;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.coreprotect.config.ConfigHandler;
import net.coreprotect.database.DatabaseType;
import net.coreprotect.model.entity.EntitySpawnData;

class ProcessShutdownBatchTest {

    @Test
    void batchesOnlyDuckDBLocationUpdatesDuringShutdownDrain() {
        DatabaseType previousType = ConfigHandler.databaseType;
        boolean previousDrain = ConfigHandler.shutdownDrainRunning;
        try {
            ConfigHandler.databaseType = DatabaseType.DUCKDB;
            ConfigHandler.shutdownDrainRunning = true;

            EntitySpawnData location = EntitySpawnData.location(UUID.randomUUID(), null, 1L);
            EntitySpawnData verification = EntitySpawnData.verify(UUID.randomUUID(), 1L);

            assertFalse(Process.requiresIsolatedDuckDBTransaction(Process.ENTITY_SPAWN_UPDATE, location));
            assertTrue(Process.requiresIsolatedDuckDBTransaction(Process.ENTITY_SPAWN_UPDATE, verification));

            ConfigHandler.shutdownDrainRunning = false;
            assertTrue(Process.requiresIsolatedDuckDBTransaction(Process.ENTITY_SPAWN_UPDATE, location));

            ConfigHandler.databaseType = DatabaseType.SQLITE;
            assertFalse(Process.requiresIsolatedDuckDBTransaction(Process.ENTITY_SPAWN_UPDATE, verification));
        }
        finally {
            ConfigHandler.databaseType = previousType;
            ConfigHandler.shutdownDrainRunning = previousDrain;
        }
    }
}
