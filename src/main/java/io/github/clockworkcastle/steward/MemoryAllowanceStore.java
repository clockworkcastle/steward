package io.github.clockworkcastle.steward;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps allowances in memory: no database needed, but a restart forgets what was spent. Steward then waits for the
 * API's own count (its next answer's headers, or its usage check) before letting background work spend.
 */
public class MemoryAllowanceStore implements AllowanceStore {

    private final Map<String, Row> rows = new ConcurrentHashMap<>();

    @Override
    public Optional<Row> read(String api) {
        return Optional.ofNullable(rows.get(api));
    }

    @Override
    public void write(String api, Row row) {
        rows.put(api, row);
    }

    @Override
    public boolean keepsAcrossRestarts() {
        return false;
    }
}
