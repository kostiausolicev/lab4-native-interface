package org.example.nativeproxy;

import org.example.NativeLibraryImpl;
import org.example.annotation.NativeName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class NativeLibraryTest {
    private final Path example = Path.of(System.getProperty("example.library"));

    interface Example {
        long identity64(long value);
        float half(float value);

        @NativeName("store_value")
        void store(int value);

        @NativeName("read_value")
        int read();
    }

    interface InvalidLibrary {
        int missingFunction();

        // Используем существующие символы, чтобы проверить именно разбор сигнатуры.
        @NativeName("half")
        float invalidArgument(boolean value);

        @NativeName("read_value")
        boolean invalidResult();
    }

    @Test
    void callsCalculateThroughNativeLibraryImpl() {
        try (var library = new NativeLibraryImpl(example)) {
            assertEquals(16.0, library.calculate(2, 3.5, 4.0f));
            assertEquals(-8.5, library.calculate(-1, 2.5, -3.0f));
        }
    }

    @Test
    void bindsByMethodNameAndPreservesLongAndFloatValues() {
        try (var library = new AbstractNativeLibrary<>(example, Example.class)) {
            Example api = library.getProxy();
            assertEquals(5_000_000_000L, api.identity64(5_000_000_000L));
            assertEquals(-1.25f, api.half(-2.5f));
        }
    }

    @Test
    void bindsNativeNamesForVoidAndNoArgumentFunctions() {
        try (var library = new AbstractNativeLibrary<>(example, Example.class)) {
            Example api = library.getProxy();
            api.store(42);
            assertEquals(42, api.read());
            api.store(-123);
            assertEquals(-123, api.read());
        }
    }

    @Test
    void alternatesCallsBetweenTwoOpenLibraries(@TempDir Path directory) throws IOException {
        Path copy = Files.copy(example, directory.resolve(example.getFileName()));
        try (var first = new AbstractNativeLibrary<>(example, Example.class);
             var second = new AbstractNativeLibrary<>(copy, Example.class)) {
            Example firstApi = first.getProxy();
            Example secondApi = second.getProxy();

            firstApi.store(42);
            secondApi.store(-17);
            assertEquals(42, firstApi.read());
            assertEquals(-17, secondApi.read());

            firstApi.store(7);
            assertEquals(-17, secondApi.read());
            assertEquals(7, firstApi.read());
        }
    }

    @Test
    void rejectsMissingLibrary(@TempDir Path directory) {
        Path missing = directory.resolve(System.mapLibraryName("missing"));
        assertThrows(IllegalArgumentException.class, () -> new NativeLibraryImpl(missing));
    }

    @Test
    void rejectsMissingFunctionOnInvocation() {
        try (var library = new AbstractNativeLibrary<>(example, InvalidLibrary.class)) {
            assertThrows(NoSuchElementException.class, library.getProxy()::missingFunction);
        }
    }

    @Test
    void rejectsUnsupportedArgumentType() {
        try (var library = new AbstractNativeLibrary<>(example, InvalidLibrary.class)) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> library.getProxy().invalidArgument(true));
            assertTrue(error.getMessage().contains("boolean"));
        }
    }

    @Test
    void rejectsUnsupportedReturnType() {
        try (var library = new AbstractNativeLibrary<>(example, InvalidLibrary.class)) {
            var error = assertThrows(IllegalArgumentException.class, library.getProxy()::invalidResult);
            assertTrue(error.getMessage().contains("boolean"));
        }
    }
}
