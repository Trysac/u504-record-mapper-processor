# Architecture

`record-mapper-processor` is a JDK-only annotation processor. It has no runtime dependencies.

## Components

- `RecordMapper`, `Map`, `Maps`: the public annotations. `RecordMapper` is retained in class files and targets types; `Map` and `Maps` target methods, and `Map` is repeatable.
- `RecordMapperProcessor`: finds the elements annotated with `@RecordMapper`, checks that each is a non-generic interface without superinterfaces, collects the mapping methods as peers, asks `MethodMapper` for the body of each abstract method, and writes `<Name>Impl` through the `Filer`. Nothing is written for an interface that has any error.
- `MethodMapper`: reads the source components (record components, or public instance getters) and the target properties (record components, or public setters of a class with a no-argument constructor), applies the `@Map` renames, and builds the statements of the method body.

## Conversion rules, in order

1. Same type: the value is copied.
2. A peer method of the same mapper with exactly that parameter and return type is called. Peers are used only for nested values, not for the top-level method.
3. Primitive and wrapper conversions, including widening. A null wrapper converted to a primitive throws `NullPointerException` with the message `component 'x' is null`.
4. Enum to `String` through `name()`, and `String` to enum through `valueOf`, both null-safe.
5. `java.util.List<A>` to `java.util.List<B>` through a stream that applies these rules to each element and collects with `Collectors.toList()`.
6. Otherwise a compile error naming both types and the component.

## Generated code

The generated class is public, implements the mapper interface, and has a public no-argument constructor. Each mapper method is annotated with `@Override`. A top-level list mapping method is generated from the list parameter and return types.

## Determinism

The generated source contains no timestamp. Ordering depends only on the declaration order of the model, so equal input gives equal bytes.

## Tests

Tests compile fixtures from `src/test/resources/fixtures` in memory, load the generated classes and call them by reflection. Error tests check the message and the line number. See [TESTING.md](TESTING.md).

## Known limits

The processor is not registered in `META-INF/services`; pass it with `-processor`. Generic mapper interfaces and wildcard list element types are not supported.
