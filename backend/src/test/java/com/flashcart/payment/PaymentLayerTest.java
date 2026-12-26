package com.flashcart.payment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PaymentLayerTest {
    @Test void keepJdbcOutOfServicesAndControllers() throws Exception {
        Path base = Path.of("src/main/java/com/flashcart");
        for (String module : List.of("payment", "webhook", "idempotency")) {
            try (var files = Files.walk(base.resolve(module))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String layer = file.getParent().getFileName().toString();
                    String source = Files.readString(file);
                    if (!layer.equals("repository")) {
                        assertFalse(source.contains("JdbcTemplate") || source.contains("java.sql."),
                            file.toString());
                    }
                    if (layer.equals("controller")) {
                        assertFalse(source.contains(".repository.") || source.contains(".gateway."),
                            file.toString());
                    }
                }
            }
        }
    }
}
