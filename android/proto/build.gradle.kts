// Xiaomi protobuf definitions, compiled with protobuf-lite.
// The .proto files are ported from Gadgetbridge (AGPL-3.0), see src/main/proto/README.md.
plugins {
    `java-library`
    alias(libs.plugins.protobuf)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.protobuf.lite)
}

protobuf {
    protoc {
        artifact = libs.protoc.get().toString()
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                findByName("java")?.option("lite")
            }
        }
    }
}
