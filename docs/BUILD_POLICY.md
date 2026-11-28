# Gradle and dependency policy

This file records decisions before the first Android build is added.

- Use Gradle Wrapper and JDK 17 initially.
- Pin Android Gradle Plugin, Kotlin, Compose, and Xray-core versions.
- Do not use dynamic dependency versions.
- Verify the Xray-core Android integration path and license obligations before vendoring binaries or source.
- Keep ABI packaging explicit (at minimum verify the target head unit's ABI; do not assume it is arm64).
- Make release builds reproducible and sign them with a project-owned release key outside the repository.
