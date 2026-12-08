package com.bakeflow.shared.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalDiskFileStorageTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef.png";

    @TempDir
    Path root;

    @Test
    void storesReadsAndDeletes() throws Exception {
        LocalDiskFileStorage storage = new LocalDiskFileStorage(root.toString());
        storage.store(KEY, new byte[] {1, 2, 3});
        assertThat(storage.read(KEY)).contains(new byte[] {1, 2, 3});
        assertThat(Files.list(root).map(p -> p.getFileName().toString())).containsExactly(KEY);
        storage.delete(KEY);
        storage.delete(KEY);
        assertThat(storage.read(KEY)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "../0123456789abcdef0123456789abcdef.png",
                "/etc/passwd",
                "..%2Fpasswd",
                "evil.png",
                "0123456789ABCDEF0123456789ABCDEF.png",
                "0123456789abcdef0123456789abcdef.exe",
                "0123456789abcdef0123456789abcdef.png/..",
                ""
            })
    void rejectsKeysThatCouldEscapeOrAreNotServerGenerated(String key) {
        LocalDiskFileStorage storage = new LocalDiskFileStorage(root.toString());
        assertThatIllegalArgumentException().isThrownBy(() -> storage.read(key));
        assertThatIllegalArgumentException().isThrownBy(() -> storage.store(key, new byte[] {1}));
    }
}
