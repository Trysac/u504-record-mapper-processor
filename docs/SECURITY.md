# Security notes

## Threat model

`io.github.trysac:record-mapper-processor` is a compile-time annotation processor. It runs inside javac, reads the annotated source, and writes one generated Java source file per mapper interface through the `Filer`. It performs no network access and reads no files other than the compilation inputs. It has no runtime dependency. Its tests use no network.

### Defended

- Generated code is compiled by javac. A mapping that cannot be expressed is reported as a compile error, so no mapper is generated for an unmapped or incompatible component.
- Mapper interfaces with type parameters, with superinterfaces, or that are not interfaces are rejected with an error.
- A mapper is not written when any of its methods has an error.
- Null sources and null lists return `null`; null wrappers mapped to primitives fail with an explicit `NullPointerException`.
- Generated source contains no timestamp and no environment-dependent data, so builds are reproducible.

### Not defended

- The processor trusts the type and member names of the code being compiled. It copies type names into the generated source as they are, so it does not guard against hostile source code; compiling untrusted code is outside the threat model.
- `valueOf` on a `String` to enum conversion throws `IllegalArgumentException` for an unknown name at run time. The processor does not validate the string.
- Dependency and supply-chain controls (dependency pinning, vulnerability scanning, secret scanning, CI hardening) are not configured in the code provided for this review, so they are not claimed here.

## Reporting

To report a vulnerability, see [SECURITY.md](../SECURITY.md).
