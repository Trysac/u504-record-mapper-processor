package io.github.trysac.record_mapper_processor;

import static javax.lang.model.type.TypeKind.BYTE;
import static javax.lang.model.type.TypeKind.CHAR;
import static javax.lang.model.type.TypeKind.DOUBLE;
import static javax.lang.model.type.TypeKind.FLOAT;
import static javax.lang.model.type.TypeKind.INT;
import static javax.lang.model.type.TypeKind.LONG;
import static javax.lang.model.type.TypeKind.SHORT;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/** Builds the body of one mapper method and collects its compile errors. */
final class MethodMapper {

  private static final String LIST = "java.util.List";
  private static final List<TypeKind> NUMERIC = List.of(BYTE, SHORT, INT, LONG, FLOAT, DOUBLE);

  private final Types types;
  private final Elements elements;
  private final List<ExecutableElement> peers;
  private final ExecutableElement self;
  private final List<String> errors = new ArrayList<>();

  MethodMapper(ProcessingEnvironment env, List<ExecutableElement> peers, ExecutableElement self) {
    this.types = env.getTypeUtils();
    this.elements = env.getElementUtils();
    this.peers = peers;
    this.self = self;
  }

  private record Property(String name, TypeMirror type, String setter) {}

  private static final class MappingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    MappingException(String message) {
      super(message);
    }
  }

  List<String> errors() {
    return errors;
  }

  /** Returns the statements of the method body, empty when errors were found. */
  List<String> body() {
    TypeMirror source = self.getParameters().get(0).asType();
    TypeMirror target = self.getReturnType();
    List<String> lines = new ArrayList<>();
    lines.add("if (source == null) {");
    lines.add("  return null;");
    lines.add("}");
    if (isList(source) && isList(target)) {
      String param = self.getParameters().get(0).getSimpleName().toString();
      String expr = attempt("source", source, target, param, 0);
      if (expr != null) {
        lines.add("return " + expr + ";");
      }
    } else {
      mapObject(lines, source, target);
    }
    return errors.isEmpty() ? lines : new ArrayList<>();
  }

  private void mapObject(List<String> lines, TypeMirror source, TypeMirror target) {
    if (source.toString().startsWith("java.util.") || target.toString().startsWith("java.util.")) {
      errors.add("only java.util.List with a class element type is supported: '" + source + "'");
      return;
    }
    if (source.getKind() != TypeKind.DECLARED) {
      errors.add("cannot map from '" + source + "'");
      return;
    }
    if (target.getKind() != TypeKind.DECLARED) {
      errors.add("cannot map to '" + target + "'");
      return;
    }
    TypeElement sourceType = (TypeElement) ((DeclaredType) source).asElement();
    TypeElement targetType = (TypeElement) ((DeclaredType) target).asElement();
    java.util.Map<String, ExecutableElement> readers = readers(sourceType);
    List<Property> properties = properties(targetType);
    if (!errors.isEmpty()) {
      return;
    }
    java.util.Map<String, String> renames = renames();
    for (String to : renames.keySet()) {
      boolean known = properties.stream().anyMatch(p -> p.name().equals(to));
      if (!known) {
        errors.add("unknown target component '" + to + "'");
      }
    }
    List<String> args = new ArrayList<>();
    List<String> setters = new ArrayList<>();
    for (int i = 0; i < properties.size(); i++) {
      Property property = properties.get(i);
      String sourceName = renames.getOrDefault(property.name(), property.name());
      ExecutableElement reader = readers.get(sourceName);
      if (reader == null) {
        errors.add("no source for target component '" + property.name() + "'");
        continue;
      }
      String local = "value" + i;
      TypeMirror read = reader.getReturnType();
      lines.add(read + " " + local + " = source." + reader.getSimpleName() + "();");
      String expr = attempt(local, read, property.type(), property.name(), 1);
      if (expr == null) {
        continue;
      }
      args.add(expr);
      if (property.setter() != null) {
        setters.add("result." + property.setter() + "(" + expr + ");");
      }
    }
    if (!errors.isEmpty()) {
      return;
    }
    String type = target.toString();
    if (targetType.getKind() == ElementKind.RECORD) {
      lines.add("return new " + type + "(" + String.join(", ", args) + ");");
    } else {
      lines.add(type + " result = new " + type + "();");
      lines.addAll(setters);
      lines.add("return result;");
    }
  }

  private java.util.Map<String, String> renames() {
    java.util.Map<String, String> result = new LinkedHashMap<>();
    for (Map rename : self.getAnnotationsByType(Map.class)) {
      result.put(rename.to(), rename.from());
    }
    return result;
  }

  private java.util.Map<String, ExecutableElement> readers(TypeElement type) {
    java.util.Map<String, ExecutableElement> result = new LinkedHashMap<>();
    if (type.getKind() == ElementKind.RECORD) {
      for (RecordComponentElement component : type.getRecordComponents()) {
        result.put(component.getSimpleName().toString(), component.getAccessor());
      }
      return result;
    }
    for (ExecutableElement m : ElementFilter.methodsIn(elements.getAllMembers(type))) {
      if (!isInstancePublic(m) || !m.getParameters().isEmpty()) {
        continue;
      }
      String methodName = m.getSimpleName().toString();
      String name = property(methodName, "get");
      if (name == null && isBoolean(m.getReturnType())) {
        name = property(methodName, "is");
      }
      if (name != null && !name.equals("class") && m.getReturnType().getKind() != TypeKind.VOID) {
        result.putIfAbsent(name, m);
      }
    }
    return result;
  }

  private List<Property> properties(TypeElement type) {
    List<Property> result = new ArrayList<>();
    if (type.getKind() == ElementKind.RECORD) {
      for (RecordComponentElement component : type.getRecordComponents()) {
        String name = component.getSimpleName().toString();
        result.add(new Property(name, component.asType(), null));
      }
      return result;
    }
    if (!hasDefaultConstructor(type)) {
      errors.add("target '" + type.getQualifiedName() + "' needs a no-argument constructor");
      return result;
    }
    HashSet<String> seen = new HashSet<>();
    for (ExecutableElement m : ElementFilter.methodsIn(elements.getAllMembers(type))) {
      String methodName = m.getSimpleName().toString();
      String name = property(methodName, "set");
      if (name != null && isInstancePublic(m) && m.getParameters().size() == 1 && seen.add(name)) {
        result.add(new Property(name, m.getParameters().get(0).asType(), methodName));
      }
    }
    return result;
  }

  private static boolean hasDefaultConstructor(TypeElement type) {
    if (type.getModifiers().contains(Modifier.ABSTRACT)) {
      return false;
    }
    for (ExecutableElement c : ElementFilter.constructorsIn(type.getEnclosedElements())) {
      if (c.getParameters().isEmpty() && !c.getModifiers().contains(Modifier.PRIVATE)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isInstancePublic(ExecutableElement m) {
    return m.getModifiers().contains(Modifier.PUBLIC)
        && !m.getModifiers().contains(Modifier.STATIC);
  }

  private static String property(String name, String prefix) {
    if (!name.startsWith(prefix) || name.length() == prefix.length()) {
      return null;
    }
    return decapitalize(name.substring(prefix.length()));
  }

  private static String decapitalize(String text) {
    boolean acronym = text.length() > 1 && Character.isUpperCase(text.charAt(1));
    if (acronym && Character.isUpperCase(text.charAt(0))) {
      return text;
    }
    return text.substring(0, 1).toLowerCase(Locale.ROOT) + text.substring(1);
  }

  private static boolean isBoolean(TypeMirror type) {
    return type.getKind() == TypeKind.BOOLEAN || type.toString().equals("java.lang.Boolean");
  }

  private String attempt(String expr, TypeMirror src, TypeMirror tgt, String name, int depth) {
    try {
      return convert(expr, src, tgt, name, depth);
    } catch (MappingException e) {
      errors.add(e.getMessage());
      return null;
    }
  }

  private String convert(String expr, TypeMirror src, TypeMirror tgt, String name, int depth) {
    if (types.isSameType(src, tgt)) {
      return expr;
    }
    if (depth > 0) {
      for (ExecutableElement peer : peers) {
        TypeMirror in = peer.getParameters().get(0).asType();
        if (types.isSameType(in, src) && types.isSameType(peer.getReturnType(), tgt)) {
          return "this." + peer.getSimpleName() + "(" + expr + ")";
        }
      }
    }
    String primitive = primitive(expr, src, tgt, name);
    if (primitive != null) {
      return primitive;
    }
    if (isString(tgt) && isEnum(src)) {
      return "(" + expr + " == null ? null : " + expr + ".name())";
    }
    if (isString(src) && isEnum(tgt)) {
      return "(" + expr + " == null ? null : " + tgt + ".valueOf(" + expr + "))";
    }
    if (isList(src) && isList(tgt)) {
      TypeMirror from = ((DeclaredType) src).getTypeArguments().get(0);
      TypeMirror to = ((DeclaredType) tgt).getTypeArguments().get(0);
      String var = "element" + (depth + 1);
      String inner = convert(var, from, to, name, depth + 1);
      String map = ".stream().<" + to + ">map(" + var + " -> " + inner + ")";
      String collect = ".collect(java.util.stream.Collectors.toList())";
      return "(" + expr + " == null ? null : " + expr + map + collect + ")";
    }
    throw new MappingException(
        "cannot convert '" + src + "' to '" + tgt + "' for component '" + name + "'");
  }

  private String primitive(String expr, TypeMirror src, TypeMirror tgt, String name) {
    TypeKind from = primitiveKind(src);
    TypeKind to = primitiveKind(tgt);
    if (from == null || to == null || !widens(from, to)) {
      return null;
    }
    String cast = "(" + to.name().toLowerCase(Locale.ROOT) + ") ";
    if (src.getKind().isPrimitive()) {
      return cast + expr;
    }
    if (tgt.getKind().isPrimitive()) {
      String message = "\"component '" + name + "' is null\"";
      return cast + "java.util.Objects.requireNonNull(" + expr + ", " + message + ")";
    }
    return "(" + expr + " == null ? (" + tgt + ") null : (" + tgt + ") (" + cast + expr + "))";
  }

  private TypeKind primitiveKind(TypeMirror type) {
    if (type.getKind().isPrimitive()) {
      return type.getKind();
    }
    if (type.getKind() != TypeKind.DECLARED) {
      return null;
    }
    try {
      return types.unboxedType(type).getKind();
    } catch (IllegalArgumentException notBoxed) {
      return null;
    }
  }

  private static boolean widens(TypeKind from, TypeKind to) {
    if (from == to) {
      return true;
    }
    int target = NUMERIC.indexOf(to);
    if (from == CHAR) {
      return target >= NUMERIC.indexOf(INT);
    }
    int source = NUMERIC.indexOf(from);
    return source >= 0 && target > source;
  }

  private static boolean isString(TypeMirror type) {
    return type.toString().equals("java.lang.String");
  }

  private static boolean isEnum(TypeMirror type) {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    ElementKind kind = ((DeclaredType) type).asElement().getKind();
    return kind == ElementKind.ENUM;
  }

  private static boolean isList(TypeMirror type) {
    if (type.getKind() != TypeKind.DECLARED) {
      return false;
    }
    DeclaredType declared = (DeclaredType) type;
    TypeElement element = (TypeElement) declared.asElement();
    List<? extends TypeMirror> arguments = declared.getTypeArguments();
    if (!element.getQualifiedName().contentEquals(LIST) || arguments.size() != 1) {
      return false;
    }
    return arguments.get(0).getKind() == TypeKind.DECLARED;
  }
}
