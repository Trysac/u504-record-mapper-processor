# record-mapper-processor

Annotation processor that generates mappers between Java records and DTO classes at compile time, and reports every unmapped or incompatible component as a compile error.

## Problem

Mappers written by hand can forget a component, and reflection-based mappers fail only at run time. This processor writes plain Java for each `@RecordMapper` interface and turns every unmapped or incompatible component into a compile error on the mapper method. It uses only the JDK (`javax.annotation.processing`, `javax.tools`).

## Installation

The package is not published to a registry. Install it from the repository:

```
git clone https://github.com/Trysac/u504-record-mapper-processor.git
cd u504-record-mapper-processor
mvn install
```

Add `io.github.trysac:record-mapper-processor:0.1.0` to your build. The processor is not registered in `META-INF/services` in this version, so pass it to javac explicitly with `-processor io.github.trysac.record_mapper_processor.RecordMapperProcessor`.

## Usage

```java
import io.github.trysac.record_mapper_processor.Map;
import io.github.trysac.record_mapper_processor.RecordMapper;

record User(String name, String mail) {}
record UserDto(String name, String email) {}
@RecordMapper interface UserMapper { @Map(from = "mail", to = "email") UserDto toDto(User user); }
class Demo { public static void main(String[] a) { System.out.println(new UserMapperImpl().toDto(new User("Ana", "m1"))); } }
```

Compile with `javac -cp target/classes -processor io.github.trysac.record_mapper_processor.RecordMapperProcessor Demo.java` and run with `java -cp target/classes:. Demo`.

## Public API

- `@RecordMapper` (type annotation): marks an interface. The processor generates `<Name>Impl` in the same package. The generated class is public, implements the interface, and has a public no-argument constructor. For a nested interface the enclosing names are prepended, so `Outer.Mapper` gives `OuterMapperImpl`.
- `@Map(from, to)` (method annotation, repeatable through the `Maps` container): joins the source component `from` to the target component `to`.
- `Maps`: container annotation for repeated `@Map`.
- `RecordMapperProcessor`: the annotation processor, public, with a no-argument constructor.
- A mapper method has exactly one parameter and a non-void return type. Abstract methods that do not have this shape are errors. Static and non-abstract methods are not generated.

## Rules

- Components are matched by name. `@Map(from, to)` joins two different names.
- Source values are read from record components or from public instance getters (`getX`, and `isX` for boolean). Targets are records, or classes with a non-private no-argument constructor and public one-argument setters (`setX`).
- Built-in conversions: the same type is copied; primitive and wrapper types are converted, with widening such as `int` to `long`; any enum to `String` (`name()`); `String` to an enum (`valueOf`). A nested record uses another method of the same mapper that has exactly that parameter and return type. `java.util.List<A>` maps to `java.util.List<B>` element by element, keeping the order.
- A null source returns `null`, and a null list returns `null`.
- A null wrapper mapped to a primitive throws `NullPointerException` with message `component 'age' is null` at run time.
- A `String` that is not a constant name of the target enum throws `IllegalArgumentException` from `valueOf` at run time.
- The generated source has no timestamp. Its content depends only on the declaration order of the model.

## Errors

Every error is reported on the element that caused it, with its line number. When any error is found in a mapper interface, no `Impl` file is written for it.

- `@RecordMapper can only be applied to an interface`
- `a mapper interface cannot have type parameters`
- `a mapper interface cannot extend other interfaces`
- `mapper method must have one parameter and a non-void return type`
- `no source for target component 'email'`
- `cannot convert 'java.lang.String' to 'int' for component 'age'`
- `unknown target component 'missing'` (a `@Map` names a target that does not exist)
- `target 'demo.Fixed' needs a no-argument constructor`
- `cannot map to 'int'` and `cannot map from '...'`
- `only java.util.List with a class element type is supported`

## Limits

- Expressions inside maps are not supported; `@Map` only renames.
- Generic mapper interfaces and wildcard list element types are not supported.
- No reverse mapping by annotation.
- No integration with Lombok or with dependency-injection containers.
- Enum to enum conversion is not provided.

## How to verify

```
mvn test
```

The tests compile fixtures in memory with `javax.tools.JavaCompiler`, load the generated classes and check the generated code, the error messages and their line numbers. See [docs/TESTING.md](docs/TESTING.md). No conformance suite is included.

## Security

See [docs/SECURITY.md](docs/SECURITY.md) for the threat model and its limits.

## License

MIT.
