package org.example;

import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws Throwable {
        Path path = Path.of(System.getProperty("example.library"));
        System.out.println("Тестовая библиотека: " + path);

        try (var library = new NativeLibraryImpl(path)) {
            double result = library.calculate(2, 3.5, 4.0f);
            System.out.println(result);
        }
    }
}
