package org.example;

import org.example.annotation.NativeName;

public interface NativeLibrary {
    @NativeName("calculate")
    double calculate(int a, double b, float c);
}
