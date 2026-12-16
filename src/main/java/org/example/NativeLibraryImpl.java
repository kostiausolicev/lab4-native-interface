package org.example;

import org.example.nativeproxy.AbstractNativeLibrary;

import java.nio.file.Path;

public class NativeLibraryImpl extends AbstractNativeLibrary<NativeLibrary> implements NativeLibrary {
    public NativeLibraryImpl(Path path) {
        super(path, NativeLibrary.class);
    }

    @Override
    public double calculate(int a, double b, float c) {
        return super.getProxy().calculate(a, b, c);
    }
}
