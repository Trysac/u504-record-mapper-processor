package io.github.trysac.record_mapper_processor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaCompiler.CompilationTask;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileManager.Location;
import javax.tools.JavaFileObject;
import javax.tools.JavaFileObject.Kind;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/** Compiles a fixture in memory with the processor and exposes the result. */
final class Compilation {

  private final boolean success;
  private final Session session;
  private final ClassLoader loader;

  private Compilation(boolean success, Session session) {
    this.success = success;
    this.session = session;
    this.loader = new MemoryLoader(session.classes);
  }

  static String read(String fixture) throws IOException {
    String path = "/fixtures/" + fixture + ".txt";
    try (InputStream in = Compilation.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IOException("missing fixture " + path);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  static Compilation compile(String fixture) throws IOException, URISyntaxException {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    Session session = new Session();
    Charset utf8 = StandardCharsets.UTF_8;
    JavaFileManager standard = compiler.getStandardFileManager(null, null, utf8);
    ProtectionDomain domain = RecordMapper.class.getProtectionDomain();
    URI location = domain.getCodeSource().getLocation().toURI();
    List<String> options = List.of("-classpath", Path.of(location).toString());
    List<JavaFileObject> units = List.of(new Source("demo/" + fixture + ".java", read(fixture)));
    DiagnosticCollector<JavaFileObject> sink = session.diagnostics;
    try (Capturing manager = new Capturing(standard, session)) {
      CompilationTask task = compiler.getTask(null, manager, sink, options, null, units);
      task.setProcessors(List.of(new RecordMapperProcessor()));
      boolean ok = Boolean.TRUE.equals(task.call());
      return new Compilation(ok, session);
    }
  }

  boolean success() {
    return success;
  }

  List<String> errors() {
    List<String> result = new ArrayList<>();
    for (Diagnostic<? extends JavaFileObject> d : session.diagnostics.getDiagnostics()) {
      if (d.getKind() == Diagnostic.Kind.ERROR) {
        result.add(d.getLineNumber() + ":" + d.getMessage(Locale.ROOT));
      }
    }
    return result;
  }

  String source(String className) {
    Output output = session.sources.get(className);
    return output == null ? null : output.text();
  }

  Class<?> load(String name) throws ClassNotFoundException {
    return loader.loadClass(name);
  }

  Object instance(String name) throws ReflectiveOperationException {
    return load(name).getConstructor().newInstance();
  }

  static Object make(Class<?> type, Object... args) throws ReflectiveOperationException {
    Constructor<?> constructor = type.getDeclaredConstructors()[0];
    constructor.setAccessible(true);
    return constructor.newInstance(args);
  }

  static Object get(Object target, String name) throws ReflectiveOperationException {
    Method method = target.getClass().getDeclaredMethod(name);
    method.setAccessible(true);
    return method.invoke(target);
  }

  static Object call(Object target, String name, Object arg) throws ReflectiveOperationException {
    for (Method method : target.getClass().getMethods()) {
      boolean named = method.getName().equals(name) && method.getParameterCount() == 1;
      if (named && (arg == null || method.getParameterTypes()[0].isInstance(arg))) {
        return method.invoke(target, new Object[] {arg});
      }
    }
    throw new NoSuchMethodException(name);
  }

  private static final class Session {
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final HashMap<String, Output> classes = new HashMap<>();
    final HashMap<String, Output> sources = new HashMap<>();
  }

  private static final class Source extends SimpleJavaFileObject {
    private final String text;

    Source(String path, String text) {
      super(URI.create("string:///" + path), JavaFileObject.Kind.SOURCE);
      this.text = text;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text;
    }
  }

  private static final class Output extends SimpleJavaFileObject {
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    Output(String className, Kind kind) {
      super(URI.create("mem:///" + className.replace('.', '/') + kind.extension), kind);
    }

    byte[] data() {
      return bytes.toByteArray();
    }

    String text() {
      return bytes.toString(StandardCharsets.UTF_8);
    }

    @Override
    public OutputStream openOutputStream() {
      return bytes;
    }

    @Override
    public InputStream openInputStream() {
      return new ByteArrayInputStream(data());
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text();
    }
  }

  private static final class Capturing extends ForwardingJavaFileManager<JavaFileManager> {
    private final Session session;

    Capturing(JavaFileManager delegate, Session session) {
      super(delegate);
      this.session = session;
    }

    @Override
    public JavaFileObject getJavaFileForOutput(
        Location location, String name, Kind kind, FileObject sibling) {
      return create(name, kind);
    }

    @Override
    public JavaFileObject getJavaFileForOutputForOriginatingFiles(
        Location location, String name, Kind kind, FileObject... originating) {
      return create(name, kind);
    }

    private JavaFileObject create(String name, Kind kind) {
      Output output = new Output(name, kind);
      HashMap<String, Output> target = kind == Kind.SOURCE ? session.sources : session.classes;
      target.put(name, output);
      return output;
    }
  }

  private static final class MemoryLoader extends ClassLoader {
    private final java.util.Map<String, Output> classes;

    MemoryLoader(java.util.Map<String, Output> classes) {
      super(Compilation.class.getClassLoader());
      this.classes = classes;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      Output output = classes.get(name);
      if (output == null) {
        throw new ClassNotFoundException(name);
      }
      byte[] data = output.data();
      return defineClass(name, data, 0, data.length);
    }
  }
}
