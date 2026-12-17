package org.example;

import org.example.annotation.NativeName;
import processor.GenerateNativeLibrary;

@GenerateNativeLibrary
public interface NativeLibrary {
    @NativeName("calculate")
    double calculate(int a, double b, float c);

    long identity64(long value);

    float half(float value);

    @NativeName("store_value")
    void storeValue(int value);

    @NativeName("read_value")
    int readValue();

    @NativeName("ascii_length")
    long asciiLength(String text);
}
