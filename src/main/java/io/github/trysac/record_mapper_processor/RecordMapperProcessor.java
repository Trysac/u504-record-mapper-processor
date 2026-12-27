package io.github.trysac.record_mapper_processor;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

/** Annotation processor that generates an implementation for every mapper interface. */
@SupportedAnnotationTypes("io.github.trysac.record_mapper_processor.RecordMapper")
public final class RecordMapperProcessor extends AbstractProcessor {

  private static final String SHAPE =
      "mapper method must have one parameter and a non-void return type";

  /** Creates the processor; javac instantiates it by name or through the service loader. */
  public RecordMapperProcessor() {}

  /** {@inheritDoc} */
  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  /** {@inheritDoc} */
  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    for (Element element : round.getElementsAnnotatedWith(RecordMapper.class)) {
      processMapper(element);
    }
    return false;
  }

  private void processMapper(Element element) {
    if (element.getKind() != ElementKind.INTERFACE) {
      error(element, "@RecordMapper can only be applied to an interface");
      return;
    }
    TypeElement mapper = (TypeElement) element;
    if (!mapper.getTypeParameters().isEmpty()) {
      error(element, "a mapper interface cannot have type parameters");
      return;
    }
    if (!mapper.getInterfaces().isEmpty()) {
      error(element, "a mapper interface cannot extend other interfaces");
      return;
    }
    List<ExecutableElement> methods = ElementFilter.methodsIn(mapper.getEnclosedElements());
    List<ExecutableElement> peers = new ArrayList<>();
    for (ExecutableElement method : methods) {
      if (isMapping(method)) {
        peers.add(method);
      }
    }
    StringBuilder code = new StringBuilder();
    boolean valid = true;
    for (ExecutableElement method : methods) {
      if (!method.getModifiers().contains(Modifier.ABSTRACT)) {
        continue;
      }
      if (!isMapping(method)) {
        error(method, SHAPE);
        valid = false;
        continue;
      }
      MethodMapper mapped = new MethodMapper(processingEnv, peers, method);
      List<String> body = mapped.body();
      for (String message : mapped.errors()) {
        error(method, message);
        valid = false;
      }
      if (mapped.errors().isEmpty()) {
        append(code, method, body);
      }
    }
    if (valid) {
      write(mapper, code.toString());
    }
  }

  private static boolean isMapping(ExecutableElement method) {
    boolean instance = !method.getModifiers().contains(Modifier.STATIC);
    boolean shaped = method.getParameters().size() == 1;
    return instance && shaped && method.getReturnType().getKind() != TypeKind.VOID;
  }

  private static void append(StringBuilder out, ExecutableElement method, List<String> body) {
    String type = method.getReturnType().toString();
    String param = method.getParameters().get(0).asType().toString();
    out.append("\n  @Override\n");
    out.append("  public ").append(type).append(' ').append(method.getSimpleName());
    out.append('(').append(param).append(" source) {\n");
    for (String line : body) {
      out.append("    ").append(line).append('\n');
    }
    out.append("  }\n");
  }

  private void write(TypeElement mapper, String methods) {
    Elements elements = processingEnv.getElementUtils();
    PackageElement pkgElement = elements.getPackageOf(mapper);
    String pkg = pkgElement.getQualifiedName().toString();
    StringBuilder name = new StringBuilder("Impl");
    for (Element e = mapper; e instanceof TypeElement; e = e.getEnclosingElement()) {
      name.insert(0, e.getSimpleName());
    }
    StringBuilder src = new StringBuilder("// Generated code, do not edit.\n");
    if (!pkg.isEmpty()) {
      src.append("package ").append(pkg).append(";\n\n");
    }
    src.append("public class ").append(name).append(" implements ");
    src.append(mapper.getQualifiedName()).append(" {\n\n");
    src.append("  public ").append(name).append("() {}\n");
    src.append(methods).append("}\n");
    String qualified = pkg.isEmpty() ? name.toString() : pkg + "." + name;
    Filer filer = processingEnv.getFiler();
    try {
      JavaFileObject file = filer.createSourceFile(qualified, mapper);
      try (Writer writer = file.openWriter()) {
        writer.write(src.toString());
      }
    } catch (IOException e) {
      error(mapper, "cannot write " + qualified + ": " + e.getClass().getSimpleName());
    }
  }

  private void error(Element element, String message) {
    processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
  }
}
