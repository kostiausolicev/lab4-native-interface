package org.example.nativeproxy;

import org.example.annotation.NativeName;

import java.lang.foreign.*;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Arrays;

public class AbstractNativeLibrary<T> implements AutoCloseable {
    private final Arena arena;
    private final SymbolLookup library;
    private final T proxy;

    protected AbstractNativeLibrary(Path path, Class<T> type) {
        this.arena = Arena.ofShared();
        this.library = SymbolLookup.libraryLookup(path, arena);

        this.proxy = type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[]{type},
                this::invoke
        ));
    }

    protected T getProxy() {
        return proxy;
    }

    private Object invoke(Object proxy, Method method, Object[] args)
            throws Throwable {
        // 1. Определяем имя нативной функции.
        // 2. Получаем адрес функции.
        // 3. Формируем FunctionDescriptor по сигнатуре метода.
        // 4. Создаём MethodHandle.
        // 5. Вызываем нативную функцию.
        NativeName annotation = method.getAnnotation(NativeName.class);
        String methodName = annotation != null ? annotation.value() : method.getName();
        MemorySegment address = library.find(methodName).orElseThrow();

        Class<?>[] params = method.getParameterTypes();
        MemoryLayout[] memoryLayouts = Arrays.stream(params)
                .map(type -> type == String.class ? ValueLayout.ADDRESS : toMemoryLayout(type))
                .toArray(MemoryLayout[]::new);
        Class<?> returnType = method.getReturnType();
        FunctionDescriptor signature;
        if (returnType == void.class) {
            signature = FunctionDescriptor.ofVoid(memoryLayouts);
        } else {
            signature = FunctionDescriptor.of(toMemoryLayout(returnType), memoryLayouts);
        }

        var handle = Linker.nativeLinker().downcallHandle(address, signature);
        if (!Arrays.asList(params).contains(String.class)) {
            return handle.invokeWithArguments(args);
        }

        // Указатели на строки нужны только на время нативного вызова.
        try (var strings = Arena.ofConfined()) {
            for (int i = 0; i < params.length; i++) {
                if (params[i] == String.class) {
                    String text = (String) args[i];
                    if (text == null || text.chars().anyMatch(c -> c == 0 || c > 127)) {
                        throw new IllegalArgumentException("Ожидается ASCII-строка без нулевых символов");
                    }
                    args[i] = strings.allocateFrom(text);
                }
            }
            return handle.invokeWithArguments(args);
        }
    }

    private MemoryLayout toMemoryLayout(Class<?> type) {
        if (type == int.class) {
            return ValueLayout.JAVA_INT;
        }
        if (type == long.class) {
            return ValueLayout.JAVA_LONG;
        }
        if (type == float.class) {
            return ValueLayout.JAVA_FLOAT;
        }
        if (type == double.class) {
            return ValueLayout.JAVA_DOUBLE;
        }

        throw new IllegalArgumentException(
                "Неподдерживаемый тип: " + type.getName()
        );
    }

    @Override
    public void close() {
        arena.close();
    }
}
