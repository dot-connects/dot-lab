plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}
subprojects { layout.buildDirectory.set(file("${System.getenv("LOCALAPPDATA")}/segbench-build/${project.name}")) }
