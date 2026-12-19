#!/usr/bin/env bash
set -euo pipefail

mkdir -p src/main/java/com/example/daredevil/mixin
mkdir -p src/main/resources

cat << 'EOF' > settings.gradle
pluginManagement {
    repositories {
        maven { name = 'Fabric'; url = 'https://maven.fabricmc.net/' }
        mavenCentral()
        gradlePluginPortal()
    }
}
EOF

cat << 'EOF' > gradle.properties
org.gradle.jvmargs=-Xmx2G
minecraft_version=1.20.1
yarn_mappings=1.20.1+build.10
loader_version=0.14.24
mod_version=0.1.0
maven_group=com.example.daredevil
archives_base_name=daredevil-sense
fabric_version=0.92.2+1.20.1
EOF

cat << 'EOF' > build.gradle
plugins { id 'fabric-loom' version '1.4-SNAPSHOT' }
version = project.mod_version
group = project.maven_group
base { archivesName = project.archives_base_name }
dependencies {
    minecraft "com.mojang:minecraft:${project.minecraft_version}"
    mappings "net.fabricmc:yarn:${project.yarn_mappings}:v2"
    modImplementation "net.fabricmc:fabric-loader:${project.loader_version}"
    modImplementation "net.fabricmc.fabric-api:fabric-api:${project.fabric_version}"
}
processResources {
    inputs.property "version", project.version
    filesMatching("fabric.mod.json") { expand "version": project.version }
}
tasks.withType(JavaCompile).configureEach { it.options.release = 17 }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
EOF

cat << 'EOF' > src/main/resources/fabric.mod.json
{
  "schemaVersion": 1, "id": "daredevil_sense", "version": "${version}",
  "name": "Daredevil Sense", "environment": "client",
  "entrypoints": { "client": ["com.example.daredevil.DaredevilClient"] },
  "mixins": ["daredevil_sense.mixins.json"],
  "depends": { "fabricloader": ">=0.14.19", "minecraft": "1.20.1", "fabric-api": "*" }
}
EOF

cat << 'EOF' > src/main/resources/daredevil_sense.mixins.json
{
  "required": true, "package": "com.example.daredevil.mixin",
  "compatibilityLevel": "JAVA_17", "client": ["SoundManagerMixin"],
  "injectors": { "defaultRequire": 1 }
}
EOF
