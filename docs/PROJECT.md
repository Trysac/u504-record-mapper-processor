# Project record

## Objective

Generate, at compile time, mappers between Java records and DTO classes, and report every unmapped or incompatible component as a compile error. The library uses only the JDK.

## Scope

- In scope: the public API documented in [README.md](../README.md): the `@RecordMapper`, `@Map` and `Maps` annotations and the `RecordMapperProcessor` annotation processor; built-in conversions; errors reported on the mapper method; deterministic generated source.
- Out of scope: mapping expressions inside `@Map`, reverse mapping by annotation, Lombok integration, container integration, and any dependency beyond the JDK for the library itself.

## Timeline

| Date | Event                                                 |
| ---- | ----------------------------------------------------- |
| 2026 | Repository created from the factory utility template. |

## Effort metrics

Measured values only; a value that has not been measured stays "pending measurement".

| Metric                  | Value               |
| ----------------------- | ------------------- |
| Tokens (input / output) | 244825 / 232455     |
| Hours (human)           | pending measurement |
| Cost (USD)              | 1.2512              |
