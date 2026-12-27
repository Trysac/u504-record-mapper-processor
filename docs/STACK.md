# Stack

## Used

| Tool | Why |
|---|---|
| Java 21 | Target language level stated for the library; records, `List.of` and `InputStream.readAllBytes` are used. |
| JDK annotation processing (`javax.annotation.processing`, `javax.lang.model`) | The library itself; no third-party runtime dependency. |
| `javax.tools` (`JavaCompiler`, `Filer`, `Diagnostic`) | Used by the processor to write sources and report errors, and by the tests to compile fixtures in memory. |
| JUnit 5 | Example-based tests (`RecordMapperProcessorTest`). |
| jqwik | Property-based test (`MapperPropertiesTest`). |

## Discarded

No discarded tools are recorded for this project; the specification names none.
