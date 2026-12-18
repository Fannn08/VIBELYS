// The iPhone build of VIBELYS: Kotlin Multiplatform with Compose Multiplatform. It is a build of its own (it does not touch the
// Android build at the root of the repository), so the versions below can move without disturbing it. If a build says a
// Kotlin and a Compose Multiplatform version do not go together, change the two numbers here to a pair that does
// (https://github.com/JetBrains/compose-multiplatform/releases lists the Kotlin each Compose release was made for).
plugins {
    kotlin("multiplatform") version "2.2.20" apply false
    id("org.jetbrains.compose") version "1.9.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    kotlin("plugin.serialization") version "2.2.20" apply false
}
