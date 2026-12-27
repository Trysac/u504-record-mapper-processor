# Testing

## Running

```sh
mvn test
```

## Test files

All tests are in `src/test/java/io/github/trysac/record_mapper_processor/`.

- `RecordMapperProcessorTest.java`: example-based tests of the processor. It checks that the generated class has a public no-argument constructor and works; that `null` maps to `null`; that renamed components are matched (`renamed components are matched`); that a missing source gives `no source for target component 'email'` on the method and writes no file; that an incompatible type gives `cannot convert 'java.lang.String' to 'int' for component 'age'`; the built-in conversions (widening, wrapper, enum to `String` and `String` to enum); a null wrapper mapped to a primitive throws `NullPointerException` with `component 'age' is null`; nested records and `List` mapping keep the order; targets may be records or classes with setters; two compilations give identical source without a timestamp; invalid mapper declarations are reported with their line numbers; the processor declares its supported annotation and source version.
- `MapperPropertiesTest.java`: one jqwik property test (50 tries) that maps random name and age values through the generated `toDto` and checks that both components are preserved.
- `Compilation.java`: test helper. It compiles a fixture with `javax.tools.JavaCompiler` in memory, passes the processor through `setProcessors`, captures generated sources and class files, and offers reflection helpers.

## Fixtures

`src/test/resources/fixtures/` contains one `.txt` file per compiled case: `basic`, `badtype`, `conversions`, `invalid`, `missing`, `nested`, `nullprim`, `renamed` and `targets`.

## Coverage

No coverage threshold is configured in the code provided for this review.
