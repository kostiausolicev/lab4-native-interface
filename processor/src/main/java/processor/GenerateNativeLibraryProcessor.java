package processor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import java.io.IOException;
import java.io.Writer;
import java.util.Set;
import java.util.stream.Collectors;

@SupportedAnnotationTypes("processor.GenerateNativeLibrary")
@SupportedSourceVersion(SourceVersion.RELEASE_25)
public class GenerateNativeLibraryProcessor extends AbstractProcessor {
    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (var el : roundEnv.getElementsAnnotatedWith(GenerateNativeLibrary.class)) {
            if (!el.getKind().isInterface()) {
                processingEnv.getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        "Аннотация применима только к интерфейсам",
                        el
                );
                continue;
            }

            try {
                generate((TypeElement) el);
            } catch (IOException e) {
                processingEnv.getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        e.toString(),
                        el
                );
            }
        }
        return true;
    }

    private void generate(TypeElement element) throws IOException {
        var packageName = processingEnv.getElementUtils().getPackageOf(element).getQualifiedName();
        var interfaceName = element.getSimpleName();
        var implName = interfaceName + "Impl";
        var file = processingEnv.getFiler().createSourceFile(
                packageName + "." + implName,
                element
        );

        try (Writer writer = file.openWriter()) {

            // Генерируем объявление класса и конструктор.
            writer.write("""
                    package %s;
                    
                    import org.example.nativeproxy.AbstractNativeLibrary;
                    import java.nio.file.Path;
                    
                    public class %s extends AbstractNativeLibrary<%s> implements %s {
                        public %s(Path path) {
                            super(path, %s.class);
                        }
                    """.formatted(
                    packageName,
                    implName,
                    interfaceName,
                    interfaceName,
                    implName,
                    interfaceName
            ));

            // Генерируем реализацию каждого абстрактного метода.
            for (var method : ElementFilter.methodsIn(element.getEnclosedElements())) {
                if (method.getModifiers().contains(Modifier.ABSTRACT)) {
                    writer.write(delegate(method));
                }
            }

            // Закрываем объявление класса.
            writer.write("}\n");
        }
    }

    private String delegate(ExecutableElement method) {
        // Получаем параметры метода.
        var parameters = method.getParameters();

        // Формируем объявление параметров.
        String declaration = parameters.stream()
                .map(p -> p.asType() + " " + p.getSimpleName())
                .collect(Collectors.joining(", "));

        // Формируем аргументы для передачи в прокси.
        String arguments = parameters.stream()
                .map(p -> p.getSimpleName().toString())
                .collect(Collectors.joining(", "));

        // Получаем возвращаемый тип и имя метода.
        var returnType = method.getReturnType();
        var methodName = method.getSimpleName();

        // Для void не генерируем return.
        String prefix = returnType.getKind() == TypeKind.VOID
                ? ""
                : "return ";

        return """
                
                    @Override
                    public %s %s(%s) {
                        %ssuper.getProxy().%s(%s);
                    }
                """.formatted(
                returnType,
                methodName,
                declaration,
                prefix,
                methodName,
                arguments
        );
    }
}
