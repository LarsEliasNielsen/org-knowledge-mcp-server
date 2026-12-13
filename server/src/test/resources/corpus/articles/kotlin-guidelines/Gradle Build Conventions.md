# Gradle Build Conventions

Every service uses the Gradle Kotlin DSL and a version catalog. Once a service grows beyond one module, shared configuration moves into convention plugins, so a module's own build file says only what is special about it.

## When to split into modules

A single-module build is fine for a small service: up to a few hundred files, one team, one bounded context. Enforce the layers with package conventions and architecture tests instead.

Split into Gradle modules when:

- the service holds more than one bounded context;
- layer violations keep slipping past review and you want the compiler to stop them;
- build times suffer because every change recompiles everything.

The rest of this page describes the multi-module setup. The version catalog and the build performance settings apply from the first commit.

## Layout

```text
├── build-logic/                  # Included build with convention plugins
│   └── src/main/kotlin/
│       ├── kotlin-conventions.gradle.kts
│       └── spring-service-conventions.gradle.kts
├── gradle/
│   └── libs.versions.toml        # Version catalog
├── domain/
├── application/
├── infrastructure/
├── api/
└── settings.gradle.kts
```

The modules follow the layers in [Clean Architecture](../architecture/Clean%20Architecture.md). The build enforces the dependency rule: `domain` depends on nothing, `application` on `domain` only.

## Convention plugins

A convention plugin is a precompiled script plugin in `build-logic` that applies and configures plugins for one kind of module.

```kotlin
// build-logic/src/main/kotlin/kotlin-conventions.gradle.kts
plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
}

tasks.test {
    useJUnitPlatform()
}
```

A module applies it by id:

```kotlin
// domain/build.gradle.kts
plugins {
    id("kotlin-conventions")
}
```

### Why not allprojects or subprojects

Configuration in `allprojects {}` or `subprojects {}` couples every module to the root build, breaks configuration caching and hides where a setting comes from. Convention plugins are explicit: a module gets exactly the conventions it applies.

## Version catalog

All dependency and plugin versions live in `gradle/libs.versions.toml`. Modules reference them by alias:

```kotlin
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotest.runner.junit5)
}
```

- Prefer a BOM (`platform(libs.spring.boot.bom)`) for families of libraries released together.
- Comment any version that is pinned on purpose, with the reason and how to check whether the pin can go.

## Build performance

- Enable the configuration cache and the build cache in `gradle.properties`.
- Keep `build-logic` small; every change to it reconfigures all modules.
- Run `./gradlew build --scan` to find slow tasks before optimising by guesswork.
