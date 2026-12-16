package org.example.nativeproxy;

import org.example.NativeLibraryImpl;
import org.example.annotation.NativeName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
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

    interface StandardLibrary {
        int abs(int value);

        @NativeName("getpid")
        int processId();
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
    void alternatesCallsBetweenTwoOpenLibraries() {
        try (var library = new NativeLibraryImpl(example);
             var system = new AbstractNativeLibrary<>(systemLibrary(), StandardLibrary.class)) {
            StandardLibrary libc = system.getProxy();
            assertEquals(42, libc.abs(-42));
            assertEquals(16.0, library.calculate(2, 3.5, 4.0f));
            assertEquals(ProcessHandle.current().pid(), libc.processId());
            assertEquals(7.0, library.calculate(1, 2.0, 3.0f));
            assertEquals(17, libc.abs(-17));
        }
    }

    private static Path systemLibrary() {
        if (System.getProperty("os.name").startsWith("Mac")) {
            // На macOS libSystem может быть только в кеше dyld. Её символы
            // доступны через зависимость libjava.dylib, у которой есть путь на диске.
            return Path.of(System.getProperty("java.home"), "lib", "libjava.dylib");
        }
        return Arrays.stream(System.getProperty("java.library.path").split(File.pathSeparator))
                .map(directory -> Path.of(directory, "libc.so.6"))
                .filter(Files::isRegularFile)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("libc.so.6 не найдена в java.library.path"));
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
